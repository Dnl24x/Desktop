(() => {
  "use strict";
  const bridge = () => window.chrome?.webview?.hostObjects?.wippixSystem;
  const dock = document.querySelector(".dock-apps");
  if (!dock) return;
  const KEY = "desktop.windows-app-dock.v1";
  const escapeHtml = value => String(value).replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
  const fallbackIcon = name => '<span class="windows-app-monogram" aria-hidden="true">' + String(name || "A").trim().slice(0,1).toUpperCase().replace(/[&<>"]/g, "") + '</span>';
  let catalog = [];
  let pinned = [];
  let bridgeAttempts = 0;
  let catalogAttempts = 0;
  let running = new Set();
  try { pinned = JSON.parse(localStorage.getItem(KEY) || "null") || []; } catch { pinned = []; }
  function save() { try { localStorage.setItem(KEY, JSON.stringify(pinned)); } catch {} }
  function makeButton(app) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = "dock-app windows-installed-app" + (running.has(app.id) && !pinned.includes(app.id) ? " is-running" : "");
    button.dataset.windowsAppId = app.id;
    button.title = app.name + (pinned.includes(app.id) ? " · Right-click to remove from Wippix dock" : " · Currently running");
    button.setAttribute("aria-label", "Launch " + app.name);
    const art = document.createElement("span");
    art.className = "windows-app-art";
    if (app.icon) {
      const img = document.createElement("img");
      img.className = "dock-app-icon";
      img.src = app.icon;
      img.alt = "";
      img.draggable = false;
      img.onerror = () => { img.remove(); art.innerHTML = fallbackIcon(app.name); };
      art.append(img);
    } else art.innerHTML = fallbackIcon(app.name);
    button.append(art);
    button.addEventListener("click", async () => {
      try {
        const host = bridge();
        if (!host || typeof host.LaunchInstalledApp !== "function") throw new Error("Windows app launching is unavailable.");
        if (typeof host.ActivateInstalledApp === "function" && await host.ActivateInstalledApp(app.id)) {
          await refreshRunning();
          return;
        }
        await host.LaunchInstalledApp(app.id);
        window.setTimeout(refreshRunning, 900);
      } catch (error) {
        window.dispatchEvent(new CustomEvent("wippix:toast",{detail:{message:"Could not open "+app.name+": "+(error?.message || "Windows app unavailable")}}));
      }
    });
    button.addEventListener("contextmenu", event => {
      event.preventDefault();
      pinned = pinned.filter(id => id !== app.id);
      save(); render();
      window.dispatchEvent(new CustomEvent("wippix:toast",{detail:{message:app.name+" removed from the dock."}}));
    });
    return button;
  }
  function render() {
    const byId = new Map(catalog.map(app => [app.id, app]));
    pinned = pinned.filter(id => byId.has(id));
    const wanted = new Set([...pinned, ...running]);
    const existing = new Map([...dock.querySelectorAll(".windows-installed-app")]
      .map(button => [button.dataset.windowsAppId, button]));
    for (const [id, button] of existing) {
      if (!wanted.has(id) || !byId.has(id)) button.remove();
    }
    for (const id of wanted) {
      const app = byId.get(id);
      if (!app) continue;
      const button = existing.get(id);
      if (button) {
        button.classList.toggle("is-running", running.has(id));
        button.title = app.name + (pinned.includes(id) ? " · Right-click to remove from Wippix dock" : " · Currently running");
      } else {
        dock.append(makeButton(app));
      }
    }
    save();
  }
  async function refreshRunning() {
    const host = bridge();
    if (!host || typeof host.GetRunningAppsJson !== "function") return;
    try {
      const ids = JSON.parse(await host.GetRunningAppsJson()) || [];
      running = new Set(Array.isArray(ids) ? ids : []);
      render();
      window.dispatchEvent(new CustomEvent("wippix:apps-running", { detail: { ids: [...running] } }));
    } catch (error) { console.warn("Could not refresh running Windows apps.", error); }
  }
  async function init() {
    const host = bridge();
    if (!host) {
      // WebView2 can expose host objects a little after deferred scripts run.
      // Retry briefly instead of leaving the Windows-app dock permanently empty.
      if (++bridgeAttempts < 20) {
        window.setTimeout(init, 500);
      } else {
        window.dispatchEvent(new CustomEvent("wippix:toast",{detail:{message:"Windows app integration is unavailable. Restart Wippix to reconnect it."}}));
      }
      return;
    }
    bridgeAttempts = 0;
    try {
      if (typeof host.GetInstalledAppsStateJson === "function") {
        const state = JSON.parse(await host.GetInstalledAppsStateJson()) || {};
        if (!state.ready && catalogAttempts++ < 60) {
          window.setTimeout(init, 350);
          return;
        }
        catalog = Array.isArray(state.apps) ? state.apps : [];
      } else {
        catalog = JSON.parse(await host.GetInstalledAppsJson()) || [];
      }
      catalogAttempts = 0;
      if (!Array.isArray(catalog)) catalog = [];
      if (localStorage.getItem(KEY) === null) pinned = catalog.filter(app => app.taskbarPinned).map(app => app.id);
      render();
      window.WippixWindowsApps = {
        list: () => catalog.slice(),
        pin: id => { if (catalog.some(app => app.id === id) && !pinned.includes(id)) { pinned.push(id); render(); } },
        unpin: id => { pinned = pinned.filter(item => item !== id); render(); },
        pinned: () => pinned.slice(),
        running: () => [...running],
        launch: async id => {
          const app = catalog.find(item => item.id === id);
          if (!app) throw new Error("This app is no longer in the Windows catalogue.");
          const system = bridge();
          if (!system || typeof system.LaunchInstalledApp !== "function") throw new Error("Windows app launching is unavailable.");
          if (typeof system.ActivateInstalledApp === "function" && await system.ActivateInstalledApp(id)) {
            await refreshRunning();
            return true;
          }
          const result = await system.LaunchInstalledApp(id);
          window.setTimeout(refreshRunning, 900);
          return result;
        }
      };
      window.dispatchEvent(new CustomEvent("wippix:apps-ready",{detail:{count:catalog.length}}));
      await refreshRunning();
      // Native scans are now background-cached; a 10-second cadence keeps dock state fresh without needless polling.
      window.setInterval(refreshRunning, 10000);
    } catch (error) {
      console.warn("Windows app discovery unavailable.", error);
      window.dispatchEvent(new CustomEvent("wippix:toast",{detail:{message:"Windows apps could not be loaded into the dock."}}));
    }
  }
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", () => setTimeout(init, 400), {once:true});
  else setTimeout(init, 400);
})();
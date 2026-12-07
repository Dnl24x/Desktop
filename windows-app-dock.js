(() => {
  "use strict";
  const bridge = () => window.chrome?.webview?.hostObjects?.wippixSystem;
  const dock = document.querySelector(".dock-apps");
  if (!dock) return;
  const KEY = "desktop.windows-app-dock.v1";
  const escapeHtml = value => String(value).replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
  const fallbackIcon = '<svg viewBox="0 0 48 48" aria-hidden="true"><rect x="5" y="5" width="38" height="38" rx="10" fill="currentColor" opacity=".16"/><path d="M15 15h18v18H15z" fill="none" stroke="currentColor" stroke-width="2.5"/><path d="M19 21h10M19 26h10" stroke="currentColor" stroke-width="2"/></svg>';
  let catalog = [];
  let pinned = [];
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
      art.append(img);
    } else art.innerHTML = fallbackIcon;
    button.append(art);
    button.addEventListener("click", async () => {
      try { await bridge().LaunchInstalledApp(app.id); }
      catch (error) { window.dispatchEvent(new CustomEvent("wippix:toast",{detail:{message:"Could not launch "+app.name+": "+(error?.message || "Windows app unavailable")}})); }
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
    } catch (error) { console.warn("Could not refresh running Windows apps.", error); }
  }
  async function init() {
    const host = bridge();
    if (!host) return;
    try {
      catalog = JSON.parse(await host.GetInstalledAppsJson()) || [];
      if (!Array.isArray(catalog)) catalog = [];
      if (localStorage.getItem(KEY) === null) pinned = catalog.filter(app => app.taskbarPinned).map(app => app.id);
      render();
      window.WippixWindowsApps = {
        list: () => catalog.slice(),
        pin: id => { if (catalog.some(app => app.id === id) && !pinned.includes(id)) { pinned.push(id); render(); } },
        unpin: id => { pinned = pinned.filter(item => item !== id); render(); }
      };
      window.dispatchEvent(new CustomEvent("wippix:apps-ready",{detail:{count:catalog.length}}));
      await refreshRunning();
      window.setInterval(refreshRunning, 15000);
    } catch (error) {
      console.warn("Windows app discovery unavailable.", error);
      window.dispatchEvent(new CustomEvent("wippix:toast",{detail:{message:"Windows apps could not be loaded into the dock."}}));
    }
  }
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", () => setTimeout(init, 400), {once:true});
  else setTimeout(init, 400);
})();
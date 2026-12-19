(() => {
  "use strict";
  const bridge = () => window.chrome?.webview?.hostObjects?.wippixSystem;
  const dock = document.querySelector(".dock-apps");
  if (!dock) return;
  const KEY = "desktop.windows-app-dock.v1";
  const SYNCED_KEY = "desktop.windows-app-dock.synced.v4";
  const fallbackIcon = name => '<span class="windows-app-monogram" aria-hidden="true">' + String(name || "A").trim().slice(0, 1).toUpperCase().replace(/[&<>"]/g, "") + '</span>';
  let catalog = [];
  let pinned = [];
  let bridgeAttempts = 0;
  let catalogAttempts = 0;
  let running = new Set();
  try { pinned = JSON.parse(localStorage.getItem(KEY) || "null") || []; } catch { pinned = []; }
  let initialPinSyncPending = localStorage.getItem(SYNCED_KEY) !== "1" || !pinned.length;
  function save() { try { localStorage.setItem(KEY, JSON.stringify(pinned)); } catch {} }

  function mergeCatalog(baseApps, dynamicApps) {
    const byId = new Map();
    for (const app of (Array.isArray(baseApps) ? baseApps : [])) {
      if (app?.id) byId.set(app.id, app);
    }
    for (const app of (Array.isArray(dynamicApps) ? dynamicApps : [])) {
      if (app?.id && !byId.has(app.id)) byId.set(app.id, app);
    }
    catalog = [...byId.values()];
  }

  function makeButton(app) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = "dock-app windows-installed-app is-entering" + (running.has(app.id) ? " is-running" : "");
    button.dataset.windowsAppId = app.id;
    button.dataset.dockLabel = app.name;
    button.setAttribute("aria-label", "Launch " + app.name);
    const art = document.createElement("span");
    art.className = "windows-app-art";
    if (app.icon) {
      const img = document.createElement("img");
      img.className = "dock-app-icon";
      img.src = app.icon;
      img.alt = "";
      img.draggable = false;
      img.onload = () => {
        const w = img.naturalWidth || 48;
        const h = img.naturalHeight || 48;
        const ratio = w / Math.max(1, h);
        if (ratio < 0.72 || ratio > 1.38) {
          art.classList.add("has-squircle-plate");
        }
      };
      img.onerror = () => { img.remove(); art.innerHTML = fallbackIcon(app.name); };
      art.append(img);
    } else art.innerHTML = fallbackIcon(app.name);
    button.append(art);
    window.setTimeout(() => button.classList.remove("is-entering"), 320);
    button.addEventListener("click", async () => {
      button.classList.remove("is-bouncing");
      void button.offsetWidth;
      button.classList.add("is-bouncing");
      window.setTimeout(() => button.classList.remove("is-bouncing"), 580);
      try {
        const host = bridge();
        if (!host || typeof host.LaunchInstalledApp !== "function") throw new Error("Windows app launching is unavailable.");
        if (typeof host.ActivateInstalledApp === "function" && await host.ActivateInstalledApp(app.id)) {
          window.playWippixSound?.("pop");
          await refreshRunning();
          return;
        }
        window.playWippixSound?.("open");
        await host.LaunchInstalledApp(app.id);
        window.setTimeout(refreshRunning, 900);
      } catch (error) {
        window.dispatchEvent(new CustomEvent("wippix:toast", { detail: { message: "Could not open " + app.name + ": " + (error?.message || "Windows app unavailable") } }));
      }
    });
    button.addEventListener("contextmenu", event => {
      event.preventDefault();
      pinned = pinned.filter(id => id !== app.id);
      save(); render();
      window.dispatchEvent(new CustomEvent("wippix:toast", { detail: { message: app.name + " removed from the dock." } }));
    });
    // Drag-to-reorder pinned dock icons
    button.draggable = true;
    button.addEventListener("dragstart", event => {
      if (!pinned.includes(app.id)) { event.preventDefault(); return; }
      event.dataTransfer.effectAllowed = "move";
      event.dataTransfer.setData("text/wippix-dock-id", app.id);
      button.classList.add("is-dragging");
    });
    button.addEventListener("dragend", () => button.classList.remove("is-dragging"));
    button.addEventListener("dragover", event => {
      if (pinned.includes(app.id)) {
        event.preventDefault();
        event.dataTransfer.dropEffect = "move";
      }
    });
    button.addEventListener("drop", event => {
      const fromId = event.dataTransfer.getData("text/wippix-dock-id");
      if (!fromId || fromId === app.id) return;
      const fromIdx = pinned.indexOf(fromId);
      const toIdx = pinned.indexOf(app.id);
      if (fromIdx < 0 || toIdx < 0) return;
      event.preventDefault();
      pinned.splice(fromIdx, 1);
      pinned.splice(toIdx, 0, fromId);
      save();
      // Re-append in new order
      for (const id of pinned) {
        const el = dock.querySelector(`.windows-installed-app[data-windows-app-id="${CSS.escape(id)}"]`);
        if (el) dock.append(el);
      }
      render();
    });
    return button;
  }

  function fitDockToViewport() {
    const nav = dock.closest(".dock");
    if (!nav) return;
    const totalIcons = nav.querySelectorAll(".dock-app").length;
    const maxW = Math.max(320, window.innerWidth - 48);
    const idealPerIcon = 68;
    if (totalIcons * idealPerIcon > maxW) {
      const slot = Math.max(38, Math.floor((maxW - 44) / Math.max(1, totalIcons)) - 6);
      nav.style.setProperty("--dock-icon-slot", slot + "px");
    } else {
      nav.style.removeProperty("--dock-icon-slot");
    }
  }

  function render() {
    const byId = new Map(catalog.map(app => [app.id, app]));
    pinned = pinned.filter(id => byId.has(id));
    const pinnedSet = new Set(pinned);
    const unpinnedRunning = [...running].filter(id => !pinnedSet.has(id) && byId.has(id));
    const wanted = new Set([...pinned, ...unpinnedRunning]);
    const existing = new Map([...dock.querySelectorAll(".windows-installed-app")]
      .map(button => [button.dataset.windowsAppId, button]));
    dock.querySelectorAll(".dock-divider[data-win-running-sep]").forEach(el => el.remove());

    for (const [id, button] of existing) {
      if (!wanted.has(id) || !byId.has(id)) button.remove();
    }
    for (const id of pinned) {
      const app = byId.get(id);
      if (!app) continue;
      const button = existing.get(id);
      if (button) {
        button.classList.toggle("is-running", running.has(id));
        button.dataset.dockLabel = app.name;
        button.removeAttribute("title");
      } else {
        dock.append(makeButton(app));
      }
    }
    if (unpinnedRunning.length && pinned.length) {
      const sep = document.createElement("span");
      sep.className = "dock-divider";
      sep.dataset.winRunningSep = "1";
      sep.setAttribute("aria-hidden", "true");
      dock.append(sep);
    }
    for (const id of unpinnedRunning) {
      const app = byId.get(id);
      if (!app) continue;
      const button = existing.get(id);
      if (button) {
        button.classList.add("is-running");
        button.dataset.dockLabel = app.name;
        button.removeAttribute("title");
        dock.append(button);
      } else {
        dock.append(makeButton(app));
      }
    }
    save();
    fitDockToViewport();
  }

  function autoPinOpenAndTaskbarApps(replaceWithTaskbarOrder = true) {
    const taskbarApps = catalog
      .filter(app => app.taskbarPinned)
      .sort((a, b) => {
        const ao = Number.isFinite(Number(a.taskbarOrder)) ? Number(a.taskbarOrder) : 99999;
        const bo = Number.isFinite(Number(b.taskbarOrder)) ? Number(b.taskbarOrder) : 99999;
        return ao - bo || String(a.name || "").localeCompare(String(b.name || ""));
      });

    // Pin ONLY actual Windows 11 Taskbar pinned apps; running unpinned apps appear cleanly after the divider.
    const next = new Set(replaceWithTaskbarOrder ? [] : pinned);
    for (const app of taskbarApps) next.add(app.id);
    pinned = [...next];
    try { localStorage.setItem(SYNCED_KEY, "1"); } catch {}
    save();
    render();
  }

  async function refreshRunning() {
    const host = bridge();
    if (!host) return;
    try {
      if (typeof host.GetRunningAppsDeltaJson === "function") {
        const delta = JSON.parse(await host.GetRunningAppsDeltaJson()) || {};
        if (Array.isArray(delta.dynamicApps) && delta.dynamicApps.length) {
          mergeCatalog(catalog, delta.dynamicApps);
        }
        running = new Set(Array.isArray(delta.runningIds) ? delta.runningIds : []);
        if (initialPinSyncPending && catalog.length) {
          initialPinSyncPending = false;
          autoPinOpenAndTaskbarApps();
        } else {
          render();
        }
        window.dispatchEvent(new CustomEvent("wippix:apps-running", { detail: { ids: [...running] } }));
        return;
      }
      if (typeof host.GetRunningAppsJson !== "function") return;
      const ids = JSON.parse(await host.GetRunningAppsJson()) || [];
      running = new Set(Array.isArray(ids) ? ids : []);
      render();
      window.dispatchEvent(new CustomEvent("wippix:apps-running", { detail: { ids: [...running] } }));
    } catch (error) { console.warn("Could not refresh running Windows apps.", error); }
  }

  async function init() {
    const host = bridge();
    if (!host) {
      if (++bridgeAttempts < 20) {
        window.setTimeout(init, 500);
      } else {
        window.dispatchEvent(new CustomEvent("wippix:toast", { detail: { message: "Windows app integration is unavailable. Restart Wippix to reconnect it." } }));
      }
      return;
    }
    bridgeAttempts = 0;
    try {
      if (typeof host.GetDockSnapshotJson === "function") {
        const snap = JSON.parse(await host.GetDockSnapshotJson()) || {};
        if (!snap.ready && catalogAttempts++ < 60) {
          window.setTimeout(init, 350);
          return;
        }
        mergeCatalog(snap.apps, snap.dynamicApps);
        running = new Set(Array.isArray(snap.runningIds) ? snap.runningIds : []);
      } else if (typeof host.GetInstalledAppsStateJson === "function") {
        const state = JSON.parse(await host.GetInstalledAppsStateJson()) || {};
        if (!state.ready && catalogAttempts++ < 60) {
          window.setTimeout(init, 350);
          return;
        }
        mergeCatalog(state.apps, []);
      } else {
        mergeCatalog(JSON.parse(await host.GetInstalledAppsJson()) || [], []);
      }
      catalogAttempts = 0;

      if (initialPinSyncPending) {
        initialPinSyncPending = false;
        autoPinOpenAndTaskbarApps();
      } else {
        render();
      }

      window.WippixWindowsApps = {
        list: () => catalog.slice(),
        pin: id => { if (catalog.some(app => app.id === id) && !pinned.includes(id)) { pinned.push(id); render(); } },
        unpin: id => { pinned = pinned.filter(item => item !== id); render(); },
        pinned: () => pinned.slice(),
        running: () => [...running],
        syncOpenApps: autoPinOpenAndTaskbarApps,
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
      window.dispatchEvent(new CustomEvent("wippix:apps-ready", { detail: { count: catalog.length } }));
      await refreshRunning();
      window.setInterval(refreshRunning, 3000);
    } catch (error) {
      console.warn("Windows app discovery unavailable.", error);
      window.dispatchEvent(new CustomEvent("wippix:toast", { detail: { message: "Windows apps could not be loaded into the dock." } }));
    }
  }

  window.addEventListener("wippix:sync-open-apps", () => {
    autoPinOpenAndTaskbarApps(false);
    refreshRunning();
  });

  window.addEventListener("wippix:pin-desktop-app", event => {
    const app = event?.detail;
    if (!app?.id) return;
    mergeCatalog(catalog, [app]);
    if (!pinned.includes(app.id)) {
      pinned.push(app.id);
      save();
      render();
    }
  });

  window.addEventListener("wippix:resync-taskbar-dock", async () => {
    const host = bridge();
    if (host && typeof host.GetDockSnapshotJson === "function") {
      try {
        await new Promise(r => setTimeout(r, 500));
        const snap = JSON.parse(await host.GetDockSnapshotJson()) || {};
        mergeCatalog(snap.apps, snap.dynamicApps);
        running = new Set(Array.isArray(snap.runningIds) ? snap.runningIds : []);
      } catch {}
    }
    autoPinOpenAndTaskbarApps(true);
    refreshRunning();
  });

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", () => setTimeout(init, 400), { once: true });
  else setTimeout(init, 400);
})();

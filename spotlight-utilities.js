/* Spotlight (Alt+Space), Mission Control, Hot Corners & Top Menu Bar Utilities */
(() => {
  "use strict";

  const bridge = () => window.chrome?.webview?.hostObjects?.wippixSystem || null;
  const $ = (s, r = document) => r.querySelector(s);
  const escapeHtml = value => String(value ?? "").replace(/[&<>"']/g, c => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
  }[c]));

  const CLIP_KEY = "desktop.clipboard-history.v1";
  const HOT_CORNER_KEY = "desktop.hot-corners.v1";
  const DEFAULT_CORNERS = {
    tl: "mission-control",
    tr: "control-centre",
    br: "show-desktop",
    bl: "none"
  };

  let spotlightEl = null;
  let missionControlEl = null;
  let activePopover = null;
  let desktopShownToggle = false;
  let clipHistory = [];
  try { clipHistory = JSON.parse(localStorage.getItem(CLIP_KEY) || "[]") || []; } catch { clipHistory = []; }

  function toast(message) {
    window.dispatchEvent(new CustomEvent("wippix:toast", { detail: { message } }));
  }

  function setHostOverlayOpen(open) {
    try {
      window.chrome?.webview?.postMessage({ type: "wippix-overlay-state", open: Boolean(open) });
    } catch {}
  }

  function loadCorners() {
    try {
      const saved = JSON.parse(localStorage.getItem(HOT_CORNER_KEY) || "null");
      return { ...DEFAULT_CORNERS, ...(saved && typeof saved === "object" ? saved : {}) };
    } catch {
      return { ...DEFAULT_CORNERS };
    }
  }

  function saveCorners(next) {
    try { localStorage.setItem(HOT_CORNER_KEY, JSON.stringify(next)); } catch {}
  }

  /* =========================================================================
   * Safe Inline Math & Unit Evaluator for Spotlight
   * ========================================================================= */
  function evaluateQuickCalc(raw) {
    const q = String(raw || "").trim();
    if (!q) return null;

    // Temperature: 72f to c / 22c to f
    const tempMatch = q.match(/^(-?\d+(?:\.\d+)?)\s*([cf])\s*(?:to|in)\s*([cf])$/i);
    if (tempMatch) {
      const val = parseFloat(tempMatch[1]);
      const from = tempMatch[2].toLowerCase();
      const to = tempMatch[3].toLowerCase();
      if (from === "f" && to === "c") return `${((val - 32) * 5 / 9).toFixed(1)} °C`;
      if (from === "c" && to === "f") return `${(val * 9 / 5 + 32).toFixed(1)} °F`;
    }

    // Percentage: 20% of 450
    const pctMatch = q.match(/^(-?\d+(?:\.\d+)?)\s*%\s*of\s*(-?\d+(?:\.\d+)?)$/i);
    if (pctMatch) {
      const res = (parseFloat(pctMatch[1]) / 100) * parseFloat(pctMatch[2]);
      return Number.isFinite(res) ? String(Number(res.toFixed(6))) : null;
    }

    // Arithmetic expression (strictly digits, operators, parens, spaces)
    if (/^[0-9+\-*/().%\s]+$/.test(q) && /[+\-*/]/.test(q) && /\d/.test(q)) {
      try {
        const res = Function(`"use strict"; return (${q});`)();
        if (typeof res === "number" && Number.isFinite(res)) {
          return String(Number(res.toFixed(6)));
        }
      } catch {}
    }
    return null;
  }

  /* =========================================================================
   * Clipboard History Helpers
   * ========================================================================= */
  function recordClip(text) {
    const clean = String(text || "").trim();
    if (!clean) return;
    clipHistory = [clean, ...clipHistory.filter(item => item !== clean)].slice(0, 15);
    try { localStorage.setItem(CLIP_KEY, JSON.stringify(clipHistory)); } catch {}
  }

  async function pollClipboard() {
    const host = bridge();
    if (!host || typeof host.GetClipboardText !== "function") return;
    try {
      const txt = await host.GetClipboardText();
      if (txt) recordClip(txt);
    } catch {}
  }

  async function copyToClipboard(text) {
    const host = bridge();
    if (host && typeof host.SetClipboardText === "function") {
      try {
        await host.SetClipboardText(text);
        recordClip(text);
        toast("Copied to clipboard.");
        return;
      } catch {}
    }
    try {
      await navigator.clipboard?.writeText(text);
      recordClip(text);
      toast("Copied to clipboard.");
    } catch {}
  }

  /* =========================================================================
   * Show Desktop Toggle
   * ========================================================================= */
  async function toggleShowDesktop() {
    const host = bridge();
    if (!host) return;
    try {
      if (!desktopShownToggle && typeof host.MinimizeOpenWindows === "function") {
        const count = await host.MinimizeOpenWindows();
        desktopShownToggle = count > 0;
        if (count > 0) toast(`Showing desktop (${count} window${count === 1 ? "" : "s"} minimized).`);
      } else if (typeof host.RestoreMinimizedWindows === "function") {
        await host.RestoreMinimizedWindows();
        desktopShownToggle = false;
      }
    } catch {}
  }

  /* =========================================================================
   * Spotlight Search (Alt+Space)
   * ========================================================================= */
  function closeSpotlight() {
    if (!spotlightEl) return;
    spotlightEl.remove();
    spotlightEl = null;
    if (!missionControlEl) setHostOverlayOpen(false);
  }

  function buildSpotlightActions() {
    return [
      { kind: "Action", title: "Mission Control", subtitle: "View and tile open Windows apps", icon: "⊞", run: () => openMissionControl() },
      { kind: "Action", title: "Show Desktop", subtitle: "Minimize or restore open windows", icon: "▭", run: () => toggleShowDesktop() },
      { kind: "Action", title: "Re-sync from Windows 11", subtitle: "Import desktop shortcuts, taskbar apps & preferences", icon: "↻", run: () => window.WippixWindowsSync?.resyncAll?.() },
      { kind: "Action", title: "Screenshot — Area Snip", subtitle: "Open Windows Snipping Tool", icon: "✂", run: () => triggerScreenshot("snip") },
      { kind: "Action", title: "Screenshot — Full Screen", subtitle: "Save full screen capture to Pictures\\Screenshots", icon: "📷", run: () => triggerScreenshot("fullscreen") },
      { kind: "Action", title: "Clipboard History", subtitle: "View and paste recent copied items", icon: "📋", run: () => openClipboardPopover() },
      { kind: "Settings", title: "Customize Lock Screen", subtitle: "Liquid Glass clock style, font & size", icon: "🔒", run: () => window.WippixWindowsSync?.openLockCustomizer?.() },
      { kind: "Settings", title: "Desktop & Dock Settings", subtitle: "Open Wippix Settings", icon: "⚙", run: () => $("#openSettings")?.click() },
      { kind: "Settings", title: "Toggle Dark / Light Appearance", subtitle: "Switch Wippix theme", icon: "◐", run: () => { document.body.classList.toggle("theme-light"); } },
      { kind: "System", title: "Lock Screen", subtitle: "Lock Wippix Desktop", icon: "🔒", run: () => window.openCometLockScreen?.() },
      { kind: "System", title: "Empty Recycle Bin", subtitle: "Clear Windows Recycle Bin", icon: "🗑", run: async () => { try { await bridge()?.EmptyWindowsRecycleBin?.(); toast("Recycle Bin emptied."); } catch {} } }
    ];
  }

  function openSpotlight() {
    if (spotlightEl) {
      closeSpotlight();
      return;
    }
    closeMissionControl();
    closePopover();
    setHostOverlayOpen(true);

    const backdrop = document.createElement("div");
    backdrop.className = "wippix-spotlight-backdrop";
    backdrop.setAttribute("role", "dialog");
    backdrop.setAttribute("aria-label", "Spotlight Search");
    backdrop.innerHTML = `
      <div class="wippix-spotlight-panel">
        <div class="wippix-spotlight-input-row">
          <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/></svg>
          <input type="text" class="wippix-spotlight-input" placeholder="Spotlight Search — apps, desktop files, math, settings…" autocomplete="off" spellcheck="false">
          <span class="wippix-spotlight-kbd">Esc</span>
        </div>
        <div class="wippix-spotlight-results"></div>
      </div>
    `;

    const input = backdrop.querySelector(".wippix-spotlight-input");
    const listEl = backdrop.querySelector(".wippix-spotlight-results");
    let items = [];
    let activeIdx = 0;

    function scoreMatch(text, query) {
      const t = String(text || "").toLowerCase();
      const q = query.toLowerCase();
      if (t === q) return 100;
      if (t.startsWith(q)) return 85;
      if (t.includes(q)) return 60;
      return 0;
    }

    function updateResults() {
      const query = input.value.trim();
      const results = [];

      const calc = evaluateQuickCalc(query);
      if (calc !== null) {
        results.push({
          score: 120,
          kind: "Calculator",
          title: `= ${calc}`,
          subtitle: `Press Enter to copy "${calc}"`,
          icon: "＝",
          run: () => copyToClipboard(calc)
        });
      }

      const apps = window.WippixWindowsApps?.list?.() || [];
      for (const app of apps) {
        const s = query ? scoreMatch(app.name, query) : (app.taskbarPinned ? 55 : 0);
        if (s > 0) {
          results.push({
            score: s + (app.taskbarPinned ? 10 : 0),
            kind: "App",
            title: app.name,
            subtitle: app.taskbarPinned ? "Pinned in Dock" : "Windows Application",
            iconImg: app.icon || "",
            run: () => window.WippixWindowsApps?.launch?.(app.id)
          });
        }
      }

      const deskItems = window.WippixWindowsSync?.getDesktopItems?.() || [];
      for (const item of deskItems) {
        const s = query ? scoreMatch(item.name, query) : 0;
        if (s > 0) {
          results.push({
            score: s + 4,
            kind: item.kind === "folder" ? "Folder" : "Desktop",
            title: item.name,
            subtitle: item.targetPath || item.path,
            iconImg: item.icon || "",
            run: () => window.WippixWindowsSync?.launchDesktopItem?.(item)
          });
        }
      }

      for (const act of buildSpotlightActions()) {
        const s = query ? Math.max(scoreMatch(act.title, query), scoreMatch(act.subtitle, query) - 10) : 30;
        if (s > 0) results.push({ score: s, ...act });
      }

      if (query) {
        results.push({
          score: 10,
          kind: "Web",
          title: `Search Web for "${query}"`,
          subtitle: "Open in your default browser",
          icon: "🌐",
          run: () => {
            const url = "https://www.google.com/search?q=" + encodeURIComponent(query);
            const host = bridge();
            if (host?.OpenWebUrl) host.OpenWebUrl(url);
            else window.open(url, "_blank", "noopener");
          }
        });
      }

      results.sort((a, b) => b.score - a.score);
      items = results.slice(0, 12);
      activeIdx = 0;

      listEl.innerHTML = items.map((item, idx) => `
        <button type="button" class="wippix-spotlight-row${idx === 0 ? " is-active" : ""}" data-idx="${idx}">
          <span class="wippix-spotlight-icon">${item.iconImg ? `<img src="${item.iconImg}" alt="">` : escapeHtml(item.icon || "✦")}</span>
          <span class="wippix-spotlight-text">
            <strong>${escapeHtml(item.title)}</strong>
            <small>${escapeHtml(item.subtitle || "")}</small>
          </span>
          <span class="wippix-spotlight-badge">${escapeHtml(item.kind)}</span>
        </button>
      `).join("");
    }

    function setActive(next) {
      if (!items.length) return;
      activeIdx = (next + items.length) % items.length;
      listEl.querySelectorAll(".wippix-spotlight-row").forEach((el, i) => {
        el.classList.toggle("is-active", i === activeIdx);
      });
      listEl.querySelector(`.wippix-spotlight-row[data-idx="${activeIdx}"]`)?.scrollIntoView({ block: "nearest" });
    }

    async function runSelected(idx = activeIdx) {
      const target = items[idx];
      if (!target) return;
      closeSpotlight();
      try { await target.run(); } catch {}
    }

    input.addEventListener("input", updateResults);
    input.addEventListener("keydown", e => {
      if (e.key === "ArrowDown") { e.preventDefault(); setActive(activeIdx + 1); }
      else if (e.key === "ArrowUp") { e.preventDefault(); setActive(activeIdx - 1); }
      else if (e.key === "Enter") { e.preventDefault(); runSelected(); }
      else if (e.key === "Escape") { e.preventDefault(); closeSpotlight(); }
    });

    listEl.addEventListener("click", e => {
      const row = e.target.closest(".wippix-spotlight-row");
      if (!row) return;
      runSelected(Number(row.dataset.idx));
    });

    backdrop.addEventListener("click", e => {
      if (e.target === backdrop) closeSpotlight();
    });

    document.body.appendChild(backdrop);
    spotlightEl = backdrop;
    updateResults();
    window.setTimeout(() => input.focus(), 20);
  }

  /* =========================================================================
   * Mission Control / App Exposé
   * ========================================================================= */
  function closeMissionControl() {
    if (!missionControlEl) return;
    missionControlEl.remove();
    missionControlEl = null;
    if (!spotlightEl) setHostOverlayOpen(false);
  }

  async function openMissionControl() {
    if (missionControlEl) {
      closeMissionControl();
      return;
    }
    closeSpotlight();
    closePopover();
    setHostOverlayOpen(true);

    let windows = [];
    const host = bridge();
    if (host && typeof host.GetOpenWindowsJson === "function") {
      try { windows = JSON.parse(await host.GetOpenWindowsJson()) || []; } catch { windows = []; }
    }

    const backdrop = document.createElement("div");
    backdrop.className = "wippix-mc-backdrop";
    backdrop.setAttribute("role", "dialog");
    backdrop.setAttribute("aria-label", "Mission Control");

    const cardsHtml = windows.length
      ? windows.map(w => `
        <article class="wippix-mc-card" data-hwnd="${escapeHtml(w.handle)}">
          <div class="wippix-mc-card-top">
            ${w.icon ? `<img src="${w.icon}" alt="">` : `<span style="font-size:24px;">🪟</span>`}
            <div class="wippix-mc-card-title">
              <strong>${escapeHtml(w.title)}</strong>
              <small>${escapeHtml(w.processName)}${w.minimized ? " · Minimized" : ""}</small>
            </div>
          </div>
          <div class="wippix-mc-card-actions">
            <button type="button" class="wippix-mc-mini-btn" data-mc-tile="left">Tile Left</button>
            <button type="button" class="wippix-mc-mini-btn" data-mc-tile="right">Tile Right</button>
            <button type="button" class="wippix-mc-mini-btn" data-mc-tile="center">Center</button>
            <button type="button" class="wippix-mc-mini-btn danger" data-mc-close>Close</button>
          </div>
        </article>
      `).join("")
      : `<div style="grid-column:1/-1;text-align:center;padding:64px 20px;opacity:0.78;">No open Windows apps right now. Launch an app from the Dock or press Alt+Space for Spotlight.</div>`;

    backdrop.innerHTML = `
      <div class="wippix-mc-header">
        <h2>Mission Control</h2>
        <div style="display:flex;gap:8px;">
          <button type="button" class="wippix-quicklook-btn" data-mc-desktop>Show Desktop</button>
          <button type="button" class="wippix-quicklook-btn primary" data-mc-exit>Done</button>
        </div>
      </div>
      <div class="wippix-mc-grid">${cardsHtml}</div>
    `;

    backdrop.addEventListener("click", async e => {
      if (e.target === backdrop || e.target.closest("[data-mc-exit]")) {
        closeMissionControl();
        return;
      }
      if (e.target.closest("[data-mc-desktop]")) {
        closeMissionControl();
        await toggleShowDesktop();
        return;
      }
      const card = e.target.closest(".wippix-mc-card");
      if (!card) return;
      const hwnd = card.dataset.hwnd;
      const tile = e.target.closest("[data-mc-tile]")?.dataset.mcTile;
      if (tile && host?.TileWindowByHandle) {
        closeMissionControl();
        try { await host.TileWindowByHandle(hwnd, tile); } catch {}
        return;
      }
      if (e.target.closest("[data-mc-close]") && host?.CloseWindowByHandle) {
        try { await host.CloseWindowByHandle(hwnd); card.remove(); } catch {}
        return;
      }
      if (host?.FocusWindowByHandle) {
        closeMissionControl();
        try { await host.FocusWindowByHandle(hwnd); } catch {}
      }
    });

    document.body.appendChild(backdrop);
    missionControlEl = backdrop;
  }

  /* =========================================================================
   * Screenshot & Clipboard Popovers
   * ========================================================================= */
  function closePopover() {
    if (!activePopover) return;
    activePopover.remove();
    activePopover = null;
  }

  async function triggerScreenshot(mode) {
    closePopover();
    const host = bridge();
    if (!host || typeof host.TriggerWindowsScreenshot !== "function") {
      toast("Screenshot tools are available in the installed Wippix host.");
      return;
    }
    try {
      const res = await host.TriggerWindowsScreenshot(mode);
      if (mode === "fullscreen" && res) {
        toast("Saved screenshot to Pictures\\Screenshots.");
      }
    } catch {
      toast("Could not capture screenshot.");
    }
  }

  async function openClipboardPopover() {
    if (activePopover?.dataset.kind === "clipboard") {
      closePopover();
      return;
    }
    closePopover();
    await pollClipboard();

    const pop = document.createElement("section");
    pop.className = "wippix-bar-popover";
    pop.dataset.kind = "clipboard";
    const listHtml = clipHistory.length
      ? clipHistory.map((item, i) => `
          <button type="button" class="wippix-popover-item" data-clip-idx="${i}">
            <span class="wippix-popover-clip-text">${escapeHtml(item)}</span>
            <span style="opacity:0.6;font-size:11px;">Copy</span>
          </button>
        `).join("")
      : `<div style="font-size:12px;opacity:0.72;padding:8px 4px;">Copy any text in Windows to see it here.</div>`;

    pop.innerHTML = `
      <div class="wippix-bar-popover-head">
        <span>Clipboard</span>
        ${clipHistory.length ? `<button type="button" class="wippix-quicklook-btn" data-clip-clear>Clear</button>` : ""}
      </div>
      ${listHtml}
    `;

    pop.addEventListener("click", e => {
      if (e.target.closest("[data-clip-clear]")) {
        clipHistory = [];
        try { localStorage.removeItem(CLIP_KEY); } catch {}
        closePopover();
        toast("Clipboard history cleared.");
        return;
      }
      const btn = e.target.closest("[data-clip-idx]");
      if (!btn) return;
      const item = clipHistory[Number(btn.dataset.clipIdx)];
      if (item) copyToClipboard(item);
      closePopover();
    });

    document.body.appendChild(pop);
    activePopover = pop;
  }

  function openScreenshotPopover() {
    if (activePopover?.dataset.kind === "screenshot") {
      closePopover();
      return;
    }
    closePopover();

    const pop = document.createElement("section");
    pop.className = "wippix-bar-popover";
    pop.dataset.kind = "screenshot";
    pop.innerHTML = `
      <div class="wippix-bar-popover-head"><span>Screenshot</span></div>
      <button type="button" class="wippix-popover-item" data-shot="snip"><span>Area / Window Snip</span><span>Win+Shift+S</span></button>
      <button type="button" class="wippix-popover-item" data-shot="fullscreen"><span>Capture Full Screen</span><span>Pictures</span></button>
    `;

    pop.addEventListener("click", e => {
      const mode = e.target.closest("[data-shot]")?.dataset.shot;
      if (mode) triggerScreenshot(mode);
    });

    document.body.appendChild(pop);
    activePopover = pop;
  }

  async function openNetworkPopover() {
    if (activePopover?.dataset.kind === "network") {
      closePopover();
      return;
    }
    closePopover();

    let info = { connectionType: "Connected", ssid: "Wi-Fi", signalPercent: 100, hasBattery: false, batteryPercent: 100, isCharging: true, minutesLeft: -1 };
    const host = bridge();
    if (host && typeof host.GetNetworkAndBatteryDetailsJson === "function") {
      try { info = { ...info, ...(JSON.parse(await host.GetNetworkAndBatteryDetailsJson()) || {}) }; } catch {}
    }

    const batteryRow = info.hasBattery
      ? `<div class="wippix-popover-item" style="cursor:default;">
          <span><strong>Battery</strong> · ${info.batteryPercent}%${info.isCharging ? " (Charging)" : info.minutesLeft > 0 ? ` (~${Math.floor(info.minutesLeft / 60)}h ${info.minutesLeft % 60}m)` : ""}</span>
          <span>${info.isCharging ? "⚡" : "🔋"}</span>
        </div>`
      : "";

    const pop = document.createElement("section");
    pop.className = "wippix-bar-popover";
    pop.dataset.kind = "network";
    pop.innerHTML = `
      <div class="wippix-bar-popover-head">
        <span>${escapeHtml(info.connectionType)}</span>
        <span style="opacity:0.75;font-size:11.5px;">${info.signalPercent ? info.signalPercent + "%" : ""}</span>
      </div>
      <div class="wippix-popover-item" style="cursor:default;">
        <span><strong>${escapeHtml(info.ssid)}</strong></span>
        <span style="color:#30d158;font-size:11.5px;font-weight:600;">${info.connectionType === "Offline" ? "Offline" : "Connected"}</span>
      </div>
      ${batteryRow}
      <button type="button" class="wippix-popover-item" data-net-settings><span>Network Settings…</span><span>↗</span></button>
    `;

    pop.addEventListener("click", e => {
      if (e.target.closest("[data-net-settings]")) {
        closePopover();
        try { bridge()?.OpenWindowsSettings?.("network"); } catch {}
      }
    });

    document.body.appendChild(pop);
    activePopover = pop;
  }

  /* =========================================================================
   * Top Menu Bar Live Stats, Now Playing & Quick Utility Icons
   * ========================================================================= */
  function mountMenuBarUtilities() {
    const rightCluster = $(".top-right-cluster");
    if (!rightCluster || $("#wippixSpotlightBarBtn")) return;

    // 1. Now Playing Media Pill
    const mediaPill = document.createElement("div");
    mediaPill.className = "wippix-bar-media";
    mediaPill.id = "wippixMediaPill";
    mediaPill.hidden = true;
    mediaPill.innerHTML = `
      <span class="wippix-media-dot" aria-hidden="true"></span>
      <span class="wippix-media-title" id="wippixMediaTitle">Now Playing</span>
      <span class="wippix-media-controls">
        <button type="button" class="wippix-media-btn" data-media="prev" title="Previous track" aria-label="Previous track">⏮</button>
        <button type="button" class="wippix-media-btn" data-media="playpause" title="Play / Pause" aria-label="Play or pause">⏯</button>
        <button type="button" class="wippix-media-btn" data-media="next" title="Next track" aria-label="Next track">⏭</button>
      </span>
    `;
    mediaPill.addEventListener("click", async e => {
      const action = e.target.closest("[data-media]")?.dataset.media;
      if (!action) return;
      try { await bridge()?.SendMediaKey?.(action); } catch {}
    });

    // 2. Live CPU / RAM / Net Stats Pill
    const statsPill = document.createElement("button");
    statsPill.type = "button";
    statsPill.className = "wippix-bar-stats";
    statsPill.id = "wippixStatsPill";
    statsPill.title = "Live Windows CPU, RAM & Network — Click to open Task Manager";
    statsPill.innerHTML = `<span id="wippixCpuStat">CPU —</span><span class="wippix-stat-sep">·</span><span id="wippixRamStat">RAM —</span><span class="wippix-stat-sep">·</span><span id="wippixNetStat">0 KB/s</span>`;
    statsPill.addEventListener("click", () => {
      try { bridge()?.OpenTaskManager?.(); } catch {}
    });

    // 3. Clipboard Button
    const clipBtn = document.createElement("button");
    clipBtn.type = "button";
    clipBtn.className = "wippix-bar-util-btn";
    clipBtn.id = "wippixClipBarBtn";
    clipBtn.title = "Clipboard History";
    clipBtn.setAttribute("aria-label", "Clipboard History");
    clipBtn.innerHTML = `<svg viewBox="0 0 24 24"><rect x="8" y="2" width="8" height="4" rx="1"/><path d="M16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2"/></svg>`;
    clipBtn.addEventListener("click", e => { e.stopPropagation(); openClipboardPopover(); });

    // 4. Screenshot Button
    const shotBtn = document.createElement("button");
    shotBtn.type = "button";
    shotBtn.className = "wippix-bar-util-btn";
    shotBtn.id = "wippixShotBarBtn";
    shotBtn.title = "Screenshot";
    shotBtn.setAttribute("aria-label", "Screenshot");
    shotBtn.innerHTML = `<svg viewBox="0 0 24 24"><path d="M4 7h3l2-2h6l2 2h3a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2Z"/><circle cx="12" cy="13" r="3.5"/></svg>`;
    shotBtn.addEventListener("click", e => { e.stopPropagation(); openScreenshotPopover(); });

    // 5. Spotlight Search Button
    const spotBtn = document.createElement("button");
    spotBtn.type = "button";
    spotBtn.className = "wippix-bar-util-btn";
    spotBtn.id = "wippixSpotlightBarBtn";
    spotBtn.title = "Spotlight Search (Alt+Space)";
    spotBtn.setAttribute("aria-label", "Spotlight Search");
    spotBtn.innerHTML = `<svg viewBox="0 0 24 24"><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/></svg>`;
    spotBtn.addEventListener("click", e => { e.stopPropagation(); openSpotlight(); });

    rightCluster.prepend(mediaPill, statsPill, clipBtn, shotBtn, spotBtn);
    if (typeof window.installWippixOpticalGlass === "function") {
      [mediaPill, statsPill, clipBtn, shotBtn, spotBtn].forEach(el => {
        try { window.installWippixOpticalGlass(el); } catch {}
      });
    }

    async function refreshStatsAndMedia() {
      if (document.hidden) return;
      const host = bridge();
      if (!host) return;
      try {
        if (typeof host.GetLiveSystemStatsJson === "function") {
          const st = JSON.parse(await host.GetLiveSystemStatsJson()) || {};
          const cpuEl = $("#wippixCpuStat");
          const ramEl = $("#wippixRamStat");
          const netEl = $("#wippixNetStat");
          if (cpuEl && st.cpuPercent != null) cpuEl.textContent = `CPU ${st.cpuPercent}%`;
          if (ramEl && st.ramPercent != null) ramEl.textContent = `RAM ${st.ramPercent}%`;
          if (netEl && st.netKbps != null) {
            netEl.textContent = st.netKbps >= 1024
              ? `${(st.netKbps / 1024).toFixed(1)} MB/s`
              : `${Math.round(st.netKbps)} KB/s`;
          }
        }
      } catch {}

      try {
        if (typeof host.GetNowPlayingHintJson === "function") {
          const media = JSON.parse(await host.GetNowPlayingHintJson()) || {};
          mediaPill.hidden = !media.active;
          const titleEl = $("#wippixMediaTitle");
          if (titleEl && media.title) titleEl.textContent = media.title;
        }
      } catch {}
    }

    window.setTimeout(refreshStatsAndMedia, 1200);
    window.setInterval(refreshStatsAndMedia, 2500);
  }

  /* =========================================================================
   * Smart Hot Corners
   * ========================================================================= */
  function runCornerAction(action) {
    if (action === "mission-control") openMissionControl();
    else if (action === "spotlight") openSpotlight();
    else if (action === "show-desktop") toggleShowDesktop();
    else if (action === "control-centre") $("#controlCentreButton")?.click();
    else if (action === "lock-screen") window.openCometLockScreen?.();
  }

  function mountHotCorners() {
    if ($(".wippix-hot-corner")) return;
    for (const corner of ["tl", "tr", "bl", "br"]) {
      const zone = document.createElement("div");
      zone.className = "wippix-hot-corner";
      zone.dataset.corner = corner;
      let timer = 0;

      zone.addEventListener("pointerenter", () => {
        const cfg = loadCorners();
        const action = cfg[corner];
        if (!action || action === "none") return;
        zone.classList.add("is-primed");
        timer = window.setTimeout(() => {
          zone.classList.remove("is-primed");
          runCornerAction(action);
        }, 280);
      });

      zone.addEventListener("pointerleave", () => {
        if (timer) window.clearTimeout(timer);
        timer = 0;
        zone.classList.remove("is-primed");
      });

      document.body.appendChild(zone);
    }
  }

  /* =========================================================================
   * Global Hotkey Listener (from WebView2 host + local keyboard fallback)
   * ========================================================================= */
  window.chrome?.webview?.addEventListener?.("message", event => {
    const data = event?.data;
    if (!data || data.type !== "wippix-hotkey") return;
    if (data.action === "spotlight") openSpotlight();
    else if (data.action === "mission-control") openMissionControl();
  });

  document.addEventListener("keydown", e => {
    if (e.altKey && e.code === "Space" && !e.ctrlKey && !e.metaKey) {
      e.preventDefault();
      openSpotlight();
    } else if (e.ctrlKey && e.altKey && e.code === "ArrowUp") {
      e.preventDefault();
      openMissionControl();
    } else if (e.key === "Escape") {
      closeSpotlight();
      closeMissionControl();
      closePopover();
    }
  });

  document.addEventListener("click", e => {
    if (activePopover && !activePopover.contains(e.target)) closePopover();
  });

  window.WippixSpotlight = {
    open: openSpotlight,
    close: closeSpotlight,
    openMissionControl,
    closeMissionControl,
    toggleShowDesktop,
    openClipboard: openClipboardPopover,
    openNetworkPopover,
    triggerScreenshot,
    getHotCorners: loadCorners,
    setHotCorners: saveCorners
  };

  function init() {
    mountMenuBarUtilities();
    mountHotCorners();
    $("#windowsBattery")?.addEventListener("click", e => { e.stopPropagation(); openNetworkPopover(); });
    window.setInterval(pollClipboard, 6000);
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init, { once: true });
  } else {
    init();
  }
})();

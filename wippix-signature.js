/* =========================================================================
 * Wippix Signature Suite (v0.8.0)
 * Dynamic Island · Animated Live Wallpapers · Desktop Stacks ·
 * Liquid Glass Stage Manager · Quick-Drop Scratchpad
 * ========================================================================= */
(() => {
  "use strict";

  const $ = (s, r = document) => r.querySelector(s);
  const bridge = () => window.chrome?.webview?.hostObjects?.wippixSystem || null;
  const esc = v => String(v ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

  const KEYS = {
    island: "desktop.signature.island.v1",
    liveWp: "desktop.signature.live-wp.v1",
    stacks: "desktop.signature.stacks.v1",
    stage: "desktop.signature.stage.v1",
    scratch: "desktop.signature.scratchpad.v1"
  };

  /* -----------------------------------------------------------------------
   * 1. Live Dynamic Island
   * ----------------------------------------------------------------------- */
  const island = document.createElement("div");
  island.id = "wippixDynamicIsland";
  island.className = "wippix-dynamic-island";
  island.setAttribute("aria-live", "polite");
  island.innerHTML = "";
  document.body.appendChild(island);

  let hudTimer = 0;
  let toastTimer = 0;
  let activeTimerEnd = 0;
  let lastMedia = null;

  function buildHubHtml(subLabel, mainTitle) {
    const stacksOn = localStorage.getItem(KEYS.stacks) === "on";
    return (
      '<div class="wippix-di-hub">' +
        '<div class="wippix-di-hub-top">' +
          '<div class="wippix-di-hub-media">' +
            '<span class="wippix-di-art">♫</span>' +
            `<div class="wippix-di-meta"><strong>${esc(mainTitle)}</strong><small>${esc(subLabel)}</small></div>` +
          '</div>' +
          '<span class="wippix-di-controls">' +
            '<button type="button" data-di-media="prev" title="Previous">⏮</button>' +
            '<button type="button" data-di-media="toggle" title="Play/Pause">⏯</button>' +
            '<button type="button" data-di-media="next" title="Next">⏭</button>' +
          '</span>' +
        '</div>' +
        '<div class="wippix-di-hub-actions">' +
          '<button type="button" data-di-act="spotlight">⌕ Search</button>' +
          '<button type="button" data-di-act="ai">✦ Wippix AI</button>' +
          `<button type="button" data-di-act="stacks">${stacksOn ? "Unstack" : "Stacks"}</button>` +
          '<button type="button" data-di-act="notes">✎ Notes</button>' +
        '</div>' +
      '</div>'
    );
  }

  function renderIslandDefault() {
    if (activeTimerEnd > Date.now()) {
      const secs = Math.max(0, Math.ceil((activeTimerEnd - Date.now()) / 1000));
      const mm = String(Math.floor(secs / 60)).padStart(2, "0");
      const ss = String(secs % 60).padStart(2, "0");
      island.className = "wippix-dynamic-island is-timer";
      island.innerHTML =
        `<div class="wippix-di-compact"><span>⏱</span><span class="wippix-di-timer">${mm}:${ss}</span></div>` +
        buildHubHtml("Countdown active", `Timer · ${mm}:${ss}`);
      return;
    }
    if (lastMedia && lastMedia.title) {
      island.className = "wippix-dynamic-island is-media";
      island.innerHTML =
        '<div class="wippix-di-compact">' +
          '<span style="font-size:11px;color:#a855f7;">♫</span>' +
          '<span class="wippix-di-eq" aria-hidden="true"><i></i><i></i><i></i><i></i></span>' +
        '</div>' +
        buildHubHtml(lastMedia.artist || "Now Playing", lastMedia.title);
      return;
    }
    const nowStr = new Date().toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
    island.className = "wippix-dynamic-island";
    island.innerHTML = buildHubHtml("Dynamic Island · " + nowStr, "Nothing Playing");
  }
  renderIslandDefault();

  island.addEventListener("click", async e => {
    const mediaAct = e.target.closest("[data-di-media]")?.dataset.diMedia;
    if (mediaAct) {
      const host = bridge();
      if (host && typeof host.SendMediaKey === "function") {
        try { await host.SendMediaKey(mediaAct); } catch {}
      }
      return;
    }
    const hubAct = e.target.closest("[data-di-act]")?.dataset.diAct;
    if (hubAct === "spotlight") {
      window.dispatchEvent(new CustomEvent("wippix:open-spotlight"));
      document.querySelector("#wippixSpotlightTrigger, [data-spotlight-open]")?.click();
    } else if (hubAct === "ai") {
      window.openWippixAI?.();
    } else if (hubAct === "stacks") {
      toggleStacks();
      renderIslandDefault();
    } else if (hubAct === "notes") {
      toggleScratchpad(true);
    }
  });

  function showIslandHud(icon, label, percent) {
    window.clearTimeout(hudTimer);
    const pct = Math.max(0, Math.min(100, Math.round(Number(percent) || 0)));
    island.className = "wippix-dynamic-island is-hud";
    island.innerHTML = `<span>${icon}</span><span class="wippix-di-bar"><span style="width:${pct}%"></span></span><span class="wippix-di-text">${pct}%</span>`;
    hudTimer = window.setTimeout(renderIslandDefault, 1700);
  }

  function showIslandToast(message) {
    if (!message || document.body.classList.contains("wippix-hide-island")) return;
    window.clearTimeout(toastTimer);
    island.className = "wippix-dynamic-island is-toast";
    island.innerHTML = `<span class="wippix-di-dot" style="background:#30d158"></span><span class="wippix-di-text">${esc(message)}</span>`;
    toastTimer = window.setTimeout(renderIslandDefault, 2600);
  }

  window.addEventListener("wippix:toast", e => {
    if (e?.detail?.message) showIslandToast(e.detail.message);
  });

  window.addEventListener("wippix:timer-start", e => {
    const ms = Number(e?.detail?.ms) || 0;
    if (ms > 0) {
      activeTimerEnd = Date.now() + ms;
      renderIslandDefault();
    }
  });

  // Wire volume & brightness sliders to morph the Dynamic Island HUD live
  document.addEventListener("input", e => {
    if (e.target?.id === "volumeSlider" || e.target?.id === "soundSlider") showIslandHud("🔊", "Sound", e.target.value);
    else if (e.target?.id === "brightnessSlider") showIslandHud("☀", "Display", e.target.value);
  });

  // Poll media & update active timer cleanly (pauses when hidden)
  window.setInterval(async () => {
    if (document.hidden) return;
    if (activeTimerEnd > Date.now()) {
      renderIslandDefault();
      return;
    } else if (activeTimerEnd > 0) {
      activeTimerEnd = 0;
      renderIslandDefault();
    }
    const host = bridge();
    if (host && typeof host.GetMediaSessionJson === "function") {
      try {
        const m = JSON.parse(await host.GetMediaSessionJson()) || null;
        const playing = m && m.title && m.isPlaying !== false ? m : null;
        if (playing?.title !== lastMedia?.title) {
          lastMedia = playing;
          if (!island.classList.contains("is-hud") && !island.classList.contains("is-toast")) {
            renderIslandDefault();
          }
        }
      } catch {}
    }
  }, 4000);

  if (localStorage.getItem(KEYS.island) === "off") {
    document.body.classList.add("wippix-hide-island");
  }

  /* -----------------------------------------------------------------------
   * 2. Animated Live Wallpapers
   * ----------------------------------------------------------------------- */
  const liveLayer = document.createElement("div");
  liveLayer.id = "wippixLiveWallpaperLayer";
  liveLayer.className = "wippix-live-wallpaper";
  liveLayer.setAttribute("aria-hidden", "true");
  const wpCanvas = $("#wallpaperCanvas");
  if (wpCanvas) wpCanvas.after(liveLayer);
  else document.body.prepend(liveLayer);

  let liveVideoUrl = "";
  function applyLiveWallpaper(mode) {
    const clean = ["aurora", "ocean", "nebula", "video"].includes(mode) ? mode : "off";
    try { localStorage.setItem(KEYS.liveWp, clean); } catch {}
    liveLayer.innerHTML = "";
    liveLayer.dataset.live = clean;
    liveLayer.classList.toggle("is-active", clean !== "off");
    if (clean === "video" && liveVideoUrl) {
      const vid = document.createElement("video");
      vid.src = liveVideoUrl;
      vid.autoplay = true;
      vid.loop = true;
      vid.muted = true;
      vid.playsInline = true;
      liveLayer.appendChild(vid);
    }
  }
  applyLiveWallpaper(localStorage.getItem(KEYS.liveWp) || "off");

  document.addEventListener("visibilitychange", () => {
    const vid = liveLayer.querySelector("video");
    if (!vid) return;
    if (document.hidden) vid.pause();
    else vid.play().catch(() => {});
  });

  /* -----------------------------------------------------------------------
   * 3. Desktop Stacks (1-Click Messy Desktop Cleanup)
   * ----------------------------------------------------------------------- */
  const stacksRail = document.createElement("div");
  stacksRail.id = "wippixStacksRail";
  stacksRail.className = "wippix-stacks-rail";
  stacksRail.hidden = true;
  document.body.appendChild(stacksRail);

  let activeStackPopover = null;
  function closeStackPopover() {
    if (activeStackPopover) { activeStackPopover.remove(); activeStackPopover = null; }
  }

  function classifyDesktopIcon(el) {
    const label = (el.querySelector("span:last-child, .desktop-icon-label")?.textContent || el.title || "").trim();
    const ext = (el.dataset.path || label).toLowerCase();
    if (el.classList.contains("is-folder") || el.dataset.kind === "folder") return "Folders";
    if (/\.(png|jpe?g|webp|gif|svg|bmp)$/.test(ext)) return "Images";
    if (/\.(pdf|docx?|xlsx?|pptx?|txt|md|zip|rar|7z)$/.test(ext)) return "Documents";
    return "Apps";
  }

  const STACK_STYLES = {
    Apps: { icon: "✦", bg: "linear-gradient(135deg,#3b82f6,#1d4ed8)" },
    Folders: { icon: "📁", bg: "linear-gradient(135deg,#38bdf8,#0284c7)" },
    Images: { icon: "🖼", bg: "linear-gradient(135deg,#ec4899,#be185d)" },
    Documents: { icon: "📄", bg: "linear-gradient(135deg,#fb923c,#ea580c)" }
  };

  function renderStacks() {
    closeStackPopover();
    const enabled = localStorage.getItem(KEYS.stacks) === "on";
    document.body.classList.toggle("wippix-stacks-active", enabled);
    stacksRail.hidden = !enabled;
    if (!enabled) return;

    const icons = [...document.querySelectorAll(".desktop-icons > .desktop-icon")];
    const groups = { Apps: [], Folders: [], Images: [], Documents: [] };
    icons.forEach(el => {
      const cat = classifyDesktopIcon(el);
      (groups[cat] || groups.Apps).push(el);
    });

    stacksRail.innerHTML = "";
    Object.entries(groups).forEach(([cat, items]) => {
      if (!items.length) return;
      const meta = STACK_STYLES[cat] || STACK_STYLES.Apps;
      const tile = document.createElement("button");
      tile.type = "button";
      tile.className = "wippix-stack-tile";
      tile.innerHTML =
        `<span class="wippix-stack-count">${items.length}</span>` +
        `<span class="wippix-stack-icon" style="background:${meta.bg}">${meta.icon}</span>` +
        `<span class="wippix-stack-label">${cat}</span>`;
      tile.addEventListener("click", () => openStackPopover(cat, items));
      tile.addEventListener("contextmenu", e => {
        e.preventDefault();
        e.stopPropagation();
        toggleStacks(false);
      });
      stacksRail.appendChild(tile);
    });
  }

  function openStackPopover(cat, items) {
    closeStackPopover();
    const pop = document.createElement("div");
    pop.className = "wippix-stack-popover";
    pop.innerHTML = `<div class="wippix-stack-popover-head"><strong>${esc(cat)} (${items.length})</strong><div class="wippix-stack-popover-actions"><button type="button" class="wippix-unstack-pill" data-unstack-now>Unstack Icons</button><button type="button" data-close-pop aria-label="Close">×</button></div></div><div class="wippix-stack-popover-grid"></div>`;
    pop.querySelector("[data-close-pop]").addEventListener("click", closeStackPopover);
    pop.querySelector("[data-unstack-now]").addEventListener("click", () => toggleStacks(false));
    const grid = pop.querySelector(".wippix-stack-popover-grid");
    items.forEach(orig => {
      const label = (orig.querySelector("span:last-child, .desktop-icon-label")?.textContent || orig.title || "Item").trim();
      const imgSrc = orig.querySelector("img")?.src || "";
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "wippix-stack-item-btn";
      btn.title = label;
      btn.innerHTML = (imgSrc ? `<img src="${imgSrc}" alt="">` : `<span style="font-size:24px;">📄</span>`) + `<span>${esc(label)}</span>`;
      btn.addEventListener("click", () => {
        closeStackPopover();
        orig.dispatchEvent(new MouseEvent("dblclick", { bubbles: true }));
      });
      grid.appendChild(btn);
    });
    document.body.appendChild(pop);
    activeStackPopover = pop;
  }

  function toggleStacks(force) {
    const next = typeof force === "boolean" ? force : localStorage.getItem(KEYS.stacks) !== "on";
    try { localStorage.setItem(KEYS.stacks, next ? "on" : "off"); } catch {}
    renderStacks();
    showIslandToast(next ? "Desktop Stacks enabled" : "Desktop Stacks off");
  }

  /* -----------------------------------------------------------------------
   * 4. Liquid Glass Stage Manager Strip
   * ----------------------------------------------------------------------- */
  const stageStrip = document.createElement("aside");
  stageStrip.id = "wippixStageManager";
  stageStrip.className = "wippix-stage-manager";
  stageStrip.hidden = true;
  stageStrip.setAttribute("aria-label", "Stage Manager");
  document.body.appendChild(stageStrip);

  function renderStageManager() {
    const enabled = localStorage.getItem(KEYS.stage) === "on";
    if (!enabled) { stageStrip.hidden = true; return; }
    const apps = window.WippixWindowsApps?.list?.() || [];
    const runningIds = new Set(window.WippixWindowsApps?.running?.() || []);
    const activeApps = apps.filter(a => runningIds.has(a.id)).slice(0, 6);
    if (!activeApps.length) {
      stageStrip.hidden = true;
      return;
    }
    stageStrip.hidden = false;
    stageStrip.innerHTML = "";
    activeApps.forEach(app => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "wippix-stage-card";
      btn.title = "Switch to " + app.name;
      btn.innerHTML = (app.icon ? `<img src="${app.icon}" alt="">` : `<span style="font-size:22px;">◈</span>`) + `<span>${esc(app.name)}</span>`;
      btn.addEventListener("click", () => window.WippixWindowsApps?.launch?.(app.id));
      stageStrip.appendChild(btn);
    });
  }

  function toggleStageManager(force) {
    const next = typeof force === "boolean" ? force : localStorage.getItem(KEYS.stage) !== "on";
    try { localStorage.setItem(KEYS.stage, next ? "on" : "off"); } catch {}
    renderStageManager();
    showIslandToast(next ? "Stage Manager enabled" : "Stage Manager off");
  }

  window.addEventListener("wippix:apps-running", renderStageManager);
  window.addEventListener("wippix:apps-ready", () => {
    renderStageManager();
    window.setTimeout(renderStacks, 700);
  });

  /* -----------------------------------------------------------------------
   * 5. Quick-Drop Scratchpad & Edge Drawer
   * ----------------------------------------------------------------------- */
  const scratchTab = document.createElement("button");
  scratchTab.type = "button";
  scratchTab.className = "wippix-scratch-tab";
  scratchTab.title = "Quick Scratchpad (Ctrl + Alt + N)";
  scratchTab.setAttribute("aria-label", "Open Quick Scratchpad");
  document.body.appendChild(scratchTab);

  const scratchDrawer = document.createElement("aside");
  scratchDrawer.id = "wippixScratchpad";
  scratchDrawer.className = "wippix-scratch-drawer";
  scratchDrawer.innerHTML =
    '<div class="wippix-scratch-head"><strong>Quick Scratchpad</strong><button type="button" id="wippixScratchClose" aria-label="Close">×</button></div>' +
    '<textarea class="wippix-scratch-area" id="wippixScratchArea" placeholder="Jot down quick notes, links, or ideas… (saved automatically)"></textarea>' +
    '<div class="wippix-scratch-quick">' +
      '<button type="button" id="wippixQuickStacks">Desktop Stacks</button>' +
      '<button type="button" id="wippixQuickStage">Stage Manager</button>' +
      '<button type="button" id="wippixQuickIsland">Dynamic Island</button>' +
      '<button type="button" id="wippixQuickCopy">Copy Note</button>' +
    '</div>';
  document.body.appendChild(scratchDrawer);

  const scratchArea = $("#wippixScratchArea", scratchDrawer);
  if (scratchArea) {
    scratchArea.value = localStorage.getItem(KEYS.scratch) || "";
    scratchArea.addEventListener("input", () => {
      try { localStorage.setItem(KEYS.scratch, scratchArea.value); } catch {}
    });
  }

  function syncScratchButtons() {
    $("#wippixQuickStacks", scratchDrawer)?.classList.toggle("is-active", localStorage.getItem(KEYS.stacks) === "on");
    $("#wippixQuickStage", scratchDrawer)?.classList.toggle("is-active", localStorage.getItem(KEYS.stage) === "on");
    $("#wippixQuickIsland", scratchDrawer)?.classList.toggle("is-active", localStorage.getItem(KEYS.island) !== "off");
  }

  let scratchFocusTimer = 0;
  function toggleScratchpad(open) {
    const next = typeof open === "boolean" ? open : !scratchDrawer.classList.contains("is-open");
    scratchDrawer.classList.toggle("is-open", next);
    scratchTab.classList.toggle("is-open", next);
    window.clearTimeout(scratchFocusTimer);
    if (next) {
      syncScratchButtons();
      scratchFocusTimer = window.setTimeout(() => {
        try { scratchArea?.focus({ preventScroll: true }); } catch {}
      }, 360);
    }
  }

  scratchTab.addEventListener("pointerdown", e => {
    e.stopPropagation();
  });
  scratchTab.addEventListener("click", e => {
    e.stopPropagation();
    toggleScratchpad();
  });
  $("#wippixScratchClose", scratchDrawer)?.addEventListener("click", () => toggleScratchpad(false));
  $("#wippixQuickStacks", scratchDrawer)?.addEventListener("click", () => { toggleStacks(); syncScratchButtons(); });
  $("#wippixQuickStage", scratchDrawer)?.addEventListener("click", () => { toggleStageManager(); syncScratchButtons(); });
  $("#wippixQuickIsland", scratchDrawer)?.addEventListener("click", () => {
    const off = document.body.classList.toggle("wippix-hide-island");
    try { localStorage.setItem(KEYS.island, off ? "off" : "on"); } catch {}
    syncScratchButtons();
  });
  $("#wippixQuickCopy", scratchDrawer)?.addEventListener("click", async () => {
    try {
      await navigator.clipboard.writeText(scratchArea?.value || "");
      showIslandToast("Scratchpad copied to clipboard");
    } catch {}
  });

  document.addEventListener("pointerdown", e => {
    if (scratchDrawer.classList.contains("is-open") && !scratchDrawer.contains(e.target) && e.target !== scratchTab) {
      toggleScratchpad(false);
    }
    if (activeStackPopover && !activeStackPopover.contains(e.target) && !stacksRail.contains(e.target)) {
      closeStackPopover();
    }
  });

  document.addEventListener("keydown", e => {
    if (e.key === "Escape") {
      toggleScratchpad(false);
      closeStackPopover();
    }
    if (e.ctrlKey && e.altKey && e.key.toLowerCase() === "n") {
      e.preventDefault();
      toggleScratchpad();
    }
    if (e.ctrlKey && e.altKey && e.key.toLowerCase() === "s") {
      e.preventDefault();
      toggleStacks();
    }
  });

  /* -----------------------------------------------------------------------
   * Inject Signature Controls into Settings -> Desktop & Dock
   * ----------------------------------------------------------------------- */
  function injectSignatureSettings() {
    const desktopPanel = $('[data-settings-panel="desktop"]');
    if (!desktopPanel || $("#wippixSignatureCard")) return;
    const curLive = localStorage.getItem(KEYS.liveWp) || "off";
    const card = document.createElement("section");
    card.id = "wippixSignatureCard";
    card.className = "wippix-settings-visual-card";
    card.innerHTML =
      '<div class="wippix-sv-head"><strong>Live Wallpapers &amp; Workspace</strong><small>Animated backdrops, Dynamic Island, Desktop Stacks, and Stage Manager</small></div>' +
      '<div class="wippix-lock-studio-row"><span>Live Wallpaper</span>' +
        '<div class="wippix-lock-studio-chips">' +
          `<button type="button" class="${curLive === "off" ? "is-active" : ""}" data-live-wp="off">Static</button>` +
          `<button type="button" class="${curLive === "aurora" ? "is-active" : ""}" data-live-wp="aurora">Aurora</button>` +
          `<button type="button" class="${curLive === "ocean" ? "is-active" : ""}" data-live-wp="ocean">Ocean</button>` +
          `<button type="button" class="${curLive === "nebula" ? "is-active" : ""}" data-live-wp="nebula">Nebula</button>` +
          '<label class="wippix-win11-sync-btn secondary" style="padding:6px 10px;font-size:11.5px;cursor:pointer;">Video (.mp4)<input type="file" id="wippixLiveVideoInput" accept="video/mp4,video/webm" hidden></label>' +
        '</div>' +
      '</div>' +
      `<label class="wippix-sv-toggle-row"><span><strong>Live Dynamic Island</strong><small>Morphing top-center pill for media, volume/brightness HUD, timers &amp; alerts</small></span><input type="checkbox" id="wippixIslandToggle" ${localStorage.getItem(KEYS.island) !== "off" ? "checked" : ""}></label>` +
      `<label class="wippix-sv-toggle-row"><span><strong>Desktop Stacks</strong><small>Group messy desktop icons into neat Apps, Folders, Images &amp; Documents stacks</small></span><input type="checkbox" id="wippixStacksToggle" ${localStorage.getItem(KEYS.stacks) === "on" ? "checked" : ""}></label>` +
      `<label class="wippix-sv-toggle-row"><span><strong>Stage Manager</strong><small>Floating Liquid Glass app switcher strip along the left edge</small></span><input type="checkbox" id="wippixStageToggle" ${localStorage.getItem(KEYS.stage) === "on" ? "checked" : ""}></label>`;

    card.addEventListener("click", e => {
      const mode = e.target.closest("[data-live-wp]")?.dataset.liveWp;
      if (!mode) return;
      applyLiveWallpaper(mode);
      card.querySelectorAll("[data-live-wp]").forEach(b => b.classList.toggle("is-active", b.dataset.liveWp === mode));
      showIslandToast(mode === "off" ? "Static wallpaper active" : `Live Wallpaper: ${mode}`);
    });
    card.querySelector("#wippixLiveVideoInput")?.addEventListener("change", e => {
      const file = e.target.files?.[0];
      if (!file) return;
      if (liveVideoUrl) URL.revokeObjectURL(liveVideoUrl);
      liveVideoUrl = URL.createObjectURL(file);
      applyLiveWallpaper("video");
      card.querySelectorAll("[data-live-wp]").forEach(b => b.classList.remove("is-active"));
      showIslandToast("Custom Video Wallpaper active");
    });
    card.querySelector("#wippixIslandToggle")?.addEventListener("change", e => {
      const on = e.target.checked;
      document.body.classList.toggle("wippix-hide-island", !on);
      try { localStorage.setItem(KEYS.island, on ? "on" : "off"); } catch {}
    });
    card.querySelector("#wippixStacksToggle")?.addEventListener("change", e => toggleStacks(e.target.checked));
    card.querySelector("#wippixStageToggle")?.addEventListener("change", e => toggleStageManager(e.target.checked));

    const migCard = $("#wippixWin11MigrationCard");
    if (migCard) migCard.after(card);
    else desktopPanel.prepend(card);
  }

  window.WippixSignature = {
    toggleStacks,
    toggleStageManager,
    toggleScratchpad,
    applyLiveWallpaper,
    showIslandHud,
    showIslandToast
  };

  /* Inject real SVG feDisplacementMap optical Liquid Glass refraction filter */
  function ensureRealLiquidGlassSvg() {
    if ($("#wippixLiquidGlassSvg")) return;
    const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    svg.id = "wippixLiquidGlassSvg";
    svg.setAttribute("aria-hidden", "true");
    svg.style.cssText = "position:fixed;width:0;height:0;pointer-events:none;overflow:hidden;";
    svg.innerHTML =
      '<defs>' +
        '<filter id="wippixLiquidGlassFilter" x="-10%" y="-10%" width="120%" height="120%" color-interpolation-filters="sRGB">' +
          '<feTurbulence type="fractalNoise" baseFrequency="0.012 0.012" numOctaves="2" seed="7" result="noise"/>' +
          '<feGaussianBlur in="noise" stdDeviation="2.5" result="softNoise"/>' +
          '<feDisplacementMap in="SourceGraphic" in2="softNoise" scale="12" xChannelSelector="R" yChannelSelector="G"/>' +
        '</filter>' +
      '</defs>';
    document.body.appendChild(svg);
  }
  ensureRealLiquidGlassSvg();

  /* Deduplicate Control Centre tiles & align macOS Tahoe Top Bar (exact macOS left/right split) */
  function alignMacOsTahoeChrome() {
    const cc = $("#controlCentre .control-tiles");
    if (cc) {
      const seen = new Set();
      cc.querySelectorAll(".control-tile").forEach(tile => {
        const title = (tile.querySelector("strong")?.textContent || "").trim().toLowerCase();
        const key = title === "night light" ? "night shift" : title === "do not disturb" ? "focus" : title;
        if (!key || seen.has(key)) {
          tile.hidden = true;
          tile.style.display = "none";
        } else {
          seen.add(key);
        }
      });
    }
    const rightCluster = document.querySelector(".topbar .top-cluster:last-of-type");
    if (rightCluster) {
      // Move Wi-Fi/Bluetooth & Background Apps from left cluster to right cluster (exact macOS layout)
      const netIsland = document.querySelector(".topbar .network-status-island");
      const bgBtn = document.querySelector("#backgroundAppsTrigger");
      const dateIsland = document.querySelector(".topbar .date-island");
      if (netIsland && netIsland.parentElement !== rightCluster) {
        rightCluster.insertBefore(netIsland, rightCluster.firstChild);
      }
      if (bgBtn && bgBtn.parentElement !== rightCluster) {
        rightCluster.insertBefore(bgBtn, rightCluster.firstChild);
      }
      if (dateIsland && dateIsland.parentElement !== rightCluster) {
        rightCluster.appendChild(dateIsland);
      }
    }
  }

  window.setTimeout(() => {
    injectSignatureSettings();
    renderStacks();
    renderStageManager();
    alignMacOsTahoeChrome();
  }, 1600);
  window.setTimeout(alignMacOsTahoeChrome, 3200);
})();

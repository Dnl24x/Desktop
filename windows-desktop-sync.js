/* Instant Windows 11 Migration: Desktop Shortcuts, Preferences, Accent, Avatar, Quick Look & Time-of-Day Tint */
(() => {
  "use strict";

  const bridge = () => window.chrome?.webview?.hostObjects?.wippixSystem || null;
  const $ = (s, r = document) => r.querySelector(s);
  const escapeHtml = value => String(value ?? "").replace(/[&<>"']/g, c => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
  }[c]));

  const PREFS_SYNCED_KEY = "desktop.win11-migrated.v1";
  const POSITIONS_KEY = "desktop.win11-desktop-positions.v1";
  const PLACEMENT_KEY = "desktop.icon-placement.v1";
  const ECO_KEY = "desktop.eco-mode.v1";
  const HERO_TEXT_KEY = "desktop.show-hero-text.v1";
  const HERO_TITLE_KEY = "desktop.hero-headline.v1";
  const LOCK_CLOCK_KEY = "desktop.lock-clock-custom.v1";
  const TOD_KEY = "desktop.tod-tint.v1";

  function applyHeroTextPref() {
    const show = localStorage.getItem(HERO_TEXT_KEY) === "on";
    document.body.classList.toggle("wippix-show-hero-text", show);
    const customTitle = localStorage.getItem(HERO_TITLE_KEY);
    const h1 = $(".welcome-block h1");
    if (h1 && customTitle) h1.textContent = customTitle;
  }
  applyHeroTextPref();

  function loadLockClockPrefs() {
    try {
      const saved = JSON.parse(localStorage.getItem(LOCK_CLOCK_KEY) || "null");
      let look = saved?.look || "liquid-glass";
      if (look === "golden-gate") look = "liquid-glass";
      return {
        look,
        font: saved?.font || "outfit",
        size: saved?.size || "medium",
        tint: saved?.tint || "#ffffff",
        dim: Number.isFinite(Number(saved?.dim)) ? Number(saved.dim) : 18
      };
    } catch {
      return { look: "liquid-glass", font: "outfit", size: "medium", tint: "#ffffff", dim: 18 };
    }
  }

  const LOCK_FONT_MAP = {
    outfit: '"Outfit", -apple-system, BlinkMacSystemFont, "SF Pro Display", sans-serif',
    serif: '"Playfair Display", Georgia, serif',
    condensed: '"Barlow Condensed", "Outfit", sans-serif',
    mono: '"JetBrains Mono", monospace'
  };
  const LOCK_SIZE_MAP = {
    small: { lock: "clamp(80px, 10.5vw, 122px)", preview: "50px" },
    medium: { lock: "clamp(96px, 13vw, 150px)", preview: "64px" },
    large: { lock: "clamp(112px, 15.5vw, 182px)", preview: "80px" }
  };

  function applyLockClockPrefs(prefs, target) {
    const el = target || $("#lockScreen");
    if (!el) return;
    const size = LOCK_SIZE_MAP[prefs.size] || LOCK_SIZE_MAP.medium;
    el.dataset.clockLook = prefs.look || "liquid-glass";
    el.style.setProperty("--wippix-lock-font", LOCK_FONT_MAP[prefs.font] || LOCK_FONT_MAP.outfit);
    el.style.setProperty("--wippix-lock-size", size.lock);
    el.style.setProperty("--wippix-lock-preview-size", size.preview);
    if (prefs.tint) {
      el.style.setProperty("--wippix-clock-color", prefs.tint);
      const timeEl = el.querySelector("#lockTime, .wippix-lock-studio-time");
      if (timeEl) timeEl.style.color = prefs.tint;
    }
    if (Number.isFinite(Number(prefs.dim))) {
      el.style.setProperty("--lock-wallpaper-dim", String(Math.max(0, Math.min(65, Number(prefs.dim))) / 100));
    }
  }

  /* The exact iOS/macOS 27 Liquid Glass material from Figma (node 2:2), expressed as an SVG filter so it
     can be applied to the clock numerals: crystal body, hairline dark rim, top/bottom specular inner
     light, dark inner side depth and an outer-only soft drop shadow. */
  function ensureLiquidGlassTextFilters() {
    if ($("#wippixLg27Defs")) return;
    const holder = document.createElement("div");
    holder.id = "wippixLg27Defs";
    holder.setAttribute("aria-hidden", "true");
    holder.style.cssText = "position:absolute;width:0;height:0;overflow:hidden;pointer-events:none;";
    const innerLight = (id, dx, dy, blur, alpha, result) => `
      <feOffset in="inv" dx="${dx}" dy="${dy}" result="${id}o"/>
      <feGaussianBlur in="${id}o" stdDeviation="${blur}" result="${id}b"/>
      <feComposite in="${id}b" in2="SourceAlpha" operator="in" result="${id}a"/>
      <feColorMatrix in="${id}a" type="matrix" values="0 0 0 0 1  0 0 0 0 1  0 0 0 0 1  0 0 0 ${alpha} 0" result="${result}"/>`;
    const innerDark = (id, dx, dy, blur, alpha, result) => `
      <feOffset in="inv" dx="${dx}" dy="${dy}" result="${id}o"/>
      <feGaussianBlur in="${id}o" stdDeviation="${blur}" result="${id}b"/>
      <feComposite in="${id}b" in2="SourceAlpha" operator="in" result="${id}a"/>
      <feColorMatrix in="${id}a" type="matrix" values="0 0 0 0 0  0 0 0 0 0  0 0 0 0 0  0 0 0 ${alpha} 0" result="${result}"/>`;
    const makeFilter = (id, o) => `
      <filter id="${id}" x="-14%" y="-34%" width="128%" height="180%" color-interpolation-filters="sRGB">
        <feColorMatrix in="SourceGraphic" type="matrix" values="1 0 0 0 0  0 1 0 0 0  0 0 1 0 0  0 0 0 ${o.body} 0" result="body"/>
        <feGaussianBlur in="SourceAlpha" stdDeviation="${o.shadowBlur}" result="sb"/>
        <feOffset in="sb" dy="${o.shadowY}" result="so"/>
        <feComposite in="so" in2="SourceAlpha" operator="out" result="soOut"/>
        <feColorMatrix in="soOut" type="matrix" values="0 0 0 0 0  0 0 0 0 0  0 0 0 0 0  0 0 0 ${o.shadow} 0" result="dropShadow"/>
        <feMorphology in="SourceAlpha" operator="dilate" radius="${o.rimRadius}" result="dil"/>
        <feComposite in="dil" in2="SourceAlpha" operator="out" result="ring"/>
        <feColorMatrix in="ring" type="matrix" values="0 0 0 0 0  0 0 0 0 0  0 0 0 0 0  0 0 0 ${o.rim} 0" result="rim"/>
        <feComponentTransfer in="SourceAlpha" result="inv"><feFuncA type="table" tableValues="1 0"/></feComponentTransfer>
        ${innerLight("t", 0, o.edge, o.edgeBlur, o.edgeAlpha, "innerTop")}
        ${innerLight("bt", 0, -o.edge, o.edgeBlur, o.edgeAlpha * 0.88, "innerBottom")}
        ${innerDark("l", o.side, 0, o.sideBlur, o.sideAlpha, "innerLeft")}
        ${innerDark("r", -o.side, 0, o.sideBlur, o.sideAlpha, "innerRight")}
        <feMerge>
          <feMergeNode in="dropShadow"/>
          <feMergeNode in="body"/>
          <feMergeNode in="rim"/>
          <feMergeNode in="innerLeft"/>
          <feMergeNode in="innerRight"/>
          <feMergeNode in="innerTop"/>
          <feMergeNode in="innerBottom"/>
        </feMerge>
      </filter>`;
    holder.innerHTML = `<svg width="0" height="0" focusable="false"><defs>
      ${makeFilter("wippixLg27Text", { body: 0.20, shadowBlur: 16, shadowY: 10, shadow: 0.26, rimRadius: 1.1, rim: 0.34, edge: 5, edgeBlur: 2.4, edgeAlpha: 0.95, side: 6, sideBlur: 8, sideAlpha: 0.30 })}
      ${makeFilter("wippixLg27TextFrost", { body: 0.42, shadowBlur: 14, shadowY: 8, shadow: 0.20, rimRadius: 0.6, rim: 0.12, edge: 4, edgeBlur: 3, edgeAlpha: 0.65, side: 5, sideBlur: 7, sideAlpha: 0.16 })}
    </defs></svg>`;
    document.body.appendChild(holder);
  }

  /* Lock Screen studio: customization lives in Settings / desktop right-click / Spotlight (like macOS),
     not as a button on the lock screen itself. */
  function closeLockStudio() {
    $("#wippixLockStudio")?.remove();
  }

  function openLockCustomizer() {
    if ($("#wippixLockStudio")) { closeLockStudio(); return; }
    ensureLiquidGlassTextFilters();
    const prefs = loadLockClockPrefs();
    const backdrop = document.createElement("div");
    backdrop.id = "wippixLockStudio";
    backdrop.className = "wippix-lock-studio-backdrop";
    backdrop.innerHTML = `
      <section class="wippix-lock-studio" role="dialog" aria-label="Lock Screen">
        <header><strong>Lock Screen</strong><button type="button" data-ls-close>Done</button></header>
        <div class="wippix-lock-studio-preview" id="wippixLockPreview">
          <div class="wippix-lock-studio-date"></div>
          <div class="wippix-lock-studio-time"></div>
        </div>
        <div class="wippix-lock-studio-row"><span>Clock style</span>
          <div class="wippix-lock-studio-chips">
            <button type="button" data-cl-look="liquid-glass">Liquid Glass</button>
            <button type="button" data-cl-look="frosted">Frosted</button>
            <button type="button" data-cl-look="serif">Serif Glass</button>
            <button type="button" data-cl-look="solid">Solid</button>
          </div>
        </div>
        <div class="wippix-lock-studio-row"><span>Font</span>
          <div class="wippix-lock-studio-chips">
            <button type="button" data-cl-font="outfit">Display</button>
            <button type="button" data-cl-font="serif">Serif</button>
            <button type="button" data-cl-font="condensed">Condensed</button>
            <button type="button" data-cl-font="mono">Mono</button>
          </div>
        </div>
        <div class="wippix-lock-studio-row"><span>Size</span>
          <div class="wippix-lock-studio-chips is-three">
            <button type="button" data-cl-size="small">Small</button>
            <button type="button" data-cl-size="medium">Medium</button>
            <button type="button" data-cl-size="large">Large</button>
          </div>
        </div>
      </section>`;

    const preview = backdrop.querySelector("#wippixLockPreview");
    const dateEl = backdrop.querySelector(".wippix-lock-studio-date");
    const timeEl = backdrop.querySelector(".wippix-lock-studio-time");
    const wallpaper = localStorage.getItem(PHOTO_KEY)
      || getComputedStyle($("#lockScreen .lock-screen-wallpaper") || document.body).backgroundImage;
    if (wallpaper && wallpaper !== "none") {
      preview.style.backgroundImage = wallpaper.startsWith("url(") || wallpaper.startsWith("linear") ? wallpaper : `url('${wallpaper}')`;
    }

    const tick = () => {
      const now = new Date();
      dateEl.textContent = now.toLocaleDateString(undefined, { weekday: "long", day: "numeric", month: "long" });
      timeEl.textContent = now.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", hour12: false });
    };
    tick();
    const timer = window.setInterval(() => {
      if (!document.body.contains(backdrop)) { window.clearInterval(timer); return; }
      tick();
    }, 15000);

    const sync = () => {
      applyLockClockPrefs(prefs, preview);
      backdrop.querySelectorAll("[data-cl-look]").forEach(b => b.classList.toggle("is-active", b.dataset.clLook === prefs.look));
      backdrop.querySelectorAll("[data-cl-font]").forEach(b => b.classList.toggle("is-active", b.dataset.clFont === prefs.font));
      backdrop.querySelectorAll("[data-cl-size]").forEach(b => b.classList.toggle("is-active", b.dataset.clSize === prefs.size));
    };
    sync();

    backdrop.addEventListener("click", e => {
      if (e.target === backdrop || e.target.closest("[data-ls-close]")) { closeLockStudio(); return; }
      const look = e.target.closest("[data-cl-look]")?.dataset.clLook;
      const font = e.target.closest("[data-cl-font]")?.dataset.clFont;
      const size = e.target.closest("[data-cl-size]")?.dataset.clSize;
      if (!look && !font && !size) return;
      if (look) prefs.look = look;
      if (font) prefs.font = font;
      if (size) prefs.size = size;
      try { localStorage.setItem(LOCK_CLOCK_KEY, JSON.stringify(prefs)); } catch {}
      applyLockClockPrefs(prefs);
      sync();
    });
    document.body.appendChild(backdrop);
  }

  function arrangeLockStatusRow() {
    const bar = $("#lockStatusBar");
    const power = $("#lockPowerButton");
    if (bar) {
      bar.classList.remove("lock-status-bar", "liquid-surface", "comet-lock-glass", "glass-panel");
      bar.classList.add("wippix-lock-top-controls");
      bar.querySelectorAll("canvas.comet-optical-glass").forEach(c => c.remove());
      bar.style.cssText = "position:fixed;top:12px;right:16px;left:auto;bottom:auto;z-index:30;display:inline-flex;flex-direction:row;align-items:center;gap:8px;background:none!important;background-color:transparent!important;background-image:none!important;border:0!important;box-shadow:none!important;backdrop-filter:none!important;-webkit-backdrop-filter:none!important;border-radius:0!important;padding:0!important;min-height:0!important;overflow:visible!important;";
      if (power && power.parentElement !== bar) bar.appendChild(power);
      bar.querySelectorAll("button").forEach(btn => {
        btn.classList.remove("liquid-surface", "comet-lock-glass", "glass-panel");
        btn.classList.add("wippix-lock-top-btn");
        btn.querySelectorAll("canvas.comet-optical-glass").forEach(c => c.remove());
      });
    }
  }

  function initLockScreenLook() {
    ensureLiquidGlassTextFilters();
    applyLockClockPrefs(loadLockClockPrefs());
    arrangeLockStatusRow();
    window.setTimeout(arrangeLockStatusRow, 1200);
  }
  const PHOTO_KEY = "desktop.wallpaper-photo.v1";
  const SETUP_KEY = "desktop.setup.v1";

  function applyEcoMode() {
    const saved = localStorage.getItem(ECO_KEY);
    const isLowEndHardware = (navigator.hardwareConcurrency && navigator.hardwareConcurrency <= 4) ||
                             (navigator.deviceMemory && navigator.deviceMemory <= 4);
    const eco = saved === "on" || (saved !== "off" && isLowEndHardware);
    document.body.classList.toggle("wippix-eco-mode", eco);
    return eco;
  }
  applyEcoMode();

  function getIconPlacement() {
    const val = localStorage.getItem(PLACEMENT_KEY);
    return val === "right" || val === "hidden" || val === "left" ? val : "left";
  }

  function setIconPlacement(placement, resetPositions = true) {
    const clean = placement === "right" || placement === "hidden" ? placement : "left";
    try { localStorage.setItem(PLACEMENT_KEY, clean); } catch {}
    if (resetPositions) {
      try { localStorage.removeItem(POSITIONS_KEY); } catch {}
    }
    const layer = $(".desktop-icons");
    if (layer) {
      const hide = clean === "hidden";
      layer.classList.toggle("desktop-icons-hidden", hide);
      try { localStorage.setItem("desktop.icons-hidden", String(hide)); } catch {}
    }
    renderDesktopItems();
  }

  let desktopItems = [];
  let selectedItemId = null;
  let lastProfile = null;
  let activeMenu = null;
  let activeQuickLook = null;

  function toast(message) {
    window.dispatchEvent(new CustomEvent("wippix:toast", { detail: { message } }));
  }

  function hexToRgbTuple(hex) {
    const clean = String(hex || "").replace("#", "").trim();
    if (!/^[0-9a-fA-F]{6}$/.test(clean)) return "10, 132, 255";
    const r = parseInt(clean.slice(0, 2), 16);
    const g = parseInt(clean.slice(2, 4), 16);
    const b = parseInt(clean.slice(4, 6), 16);
    return `${r}, ${g}, ${b}`;
  }

  function applyWindowsAccent(hex) {
    if (!hex || !/^#[0-9a-fA-F]{6}$/.test(hex)) return;
    const rgb = hexToRgbTuple(hex);
    const root = document.documentElement;
    root.style.setProperty("--wippix-accent", hex);
    root.style.setProperty("--wippix-accent-rgb", rgb);
    root.style.setProperty("--wippix-accent-soft", `rgba(${rgb}, 0.22)`);
    root.style.setProperty("--accent", hex);
  }

  function applyUserAvatar(dataUri, name) {
    if (!dataUri) return;
    const targets = [$("#lockAvatar"), $("#lockPinAvatar")].filter(Boolean);
    for (const el of targets) {
      el.innerHTML = `<img class="wippix-avatar-photo" src="${dataUri}" alt="${escapeHtml(name || "User")}">`;
    }
    const sysHeading = $("#cometSystemMenu .system-menu-heading strong");
    if (sysHeading && name) {
      sysHeading.textContent = name;
    }
  }

  function loadPositions() {
    try {
      const saved = JSON.parse(localStorage.getItem(POSITIONS_KEY) || "{}");
      return saved && typeof saved === "object" ? saved : {};
    } catch {
      return {};
    }
  }

  function savePositions(map) {
    try { localStorage.setItem(POSITIONS_KEY, JSON.stringify(map)); } catch {}
  }

  /* =========================================================================
   * Dynamic Time-of-Day Wallpaper Tinting
   * ========================================================================= */
  const todEl = document.createElement("div");
  todEl.className = "wippix-tod-tint";
  todEl.id = "wippixTimeOfDayTint";
  todEl.setAttribute("aria-hidden", "true");
  document.body.prepend(todEl);

  function computeTimeOfDayPhase() {
    const h = new Date().getHours();
    if (h >= 5 && h < 9) return "dawn";
    if (h >= 9 && h < 17) return "day";
    if (h >= 17 && h < 21) return "sunset";
    return "night";
  }

  function applyTimeOfDayTint() {
    const enabled = localStorage.getItem(TOD_KEY) !== "off";
    document.body.classList.toggle("wippix-tod-enabled", enabled);
    todEl.dataset.phase = computeTimeOfDayPhase();
  }
  applyTimeOfDayTint();
  window.setInterval(applyTimeOfDayTint, 5 * 60 * 1000);

  /* =========================================================================
   * Quick Look (Spacebar on any real Windows Desktop item)
   * ========================================================================= */
  function closeQuickLook() {
    if (!activeQuickLook) return;
    activeQuickLook.remove();
    activeQuickLook = null;
  }

  function formatBytes(bytes) {
    if (bytes === null || bytes === undefined || Number.isNaN(Number(bytes))) return "";
    const n = Number(bytes);
    if (n < 1024) return n + " B";
    if (n < 1024 * 1024) return (n / 1024).toFixed(1) + " KB";
    if (n < 1024 * 1024 * 1024) return (n / (1024 * 1024)).toFixed(1) + " MB";
    return (n / (1024 * 1024 * 1024)).toFixed(2) + " GB";
  }

  async function openQuickLook(item) {
    if (!item) return;
    closeQuickLook();
    const host = bridge();
    let preview = null;
    if (host && typeof host.GetQuickLookPreviewJson === "function") {
      try {
        preview = JSON.parse(await host.GetQuickLookPreviewJson(item.path));
      } catch {
        preview = null;
      }
    }

    const backdrop = document.createElement("div");
    backdrop.className = "wippix-quicklook-backdrop";
    backdrop.setAttribute("role", "dialog");
    backdrop.setAttribute("aria-label", "Quick Look: " + item.name);

    let bodyHtml = "";
    if (preview?.kind === "image" && preview.imageDataUri) {
      bodyHtml = `<img class="ql-image" src="${preview.imageDataUri}" alt="${escapeHtml(item.name)}">`;
    } else if (preview?.kind === "text") {
      bodyHtml = `<pre class="ql-text">${escapeHtml(preview.text || "(Empty file)")}</pre>`;
    } else if (preview?.kind === "folder") {
      const list = (preview.entries || []).map(e =>
        `<div style="padding:4px 8px;border-radius:8px;background:rgba(255,255,255,0.06);font-size:12.5px;">${e.isDir ? "📁" : "📄"} ${escapeHtml(e.name)}</div>`
      ).join("") || `<div style="opacity:0.7;font-size:12.5px;">Empty folder</div>`;
      bodyHtml = `<div style="display:grid;grid-template-columns:repeat(auto-fill,minmax(170px,1fr));gap:6px;">${list}</div>`;
    } else {
      const iconUrl = preview?.icon || item.icon || "";
      bodyHtml = `<div style="display:flex;align-items:center;gap:16px;padding:8px 0;">
        ${iconUrl ? `<img src="${iconUrl}" alt="" style="width:64px;height:64px;object-fit:contain;">` : ""}
        <div>
          <div style="font-size:15px;font-weight:600;">${escapeHtml(item.name)}</div>
          <div style="font-size:12px;opacity:0.74;margin-top:4px;word-break:break-all;">${escapeHtml(item.targetPath || item.path)}</div>
        </div>
      </div>`;
    }

    const metaParts = [
      preview?.modified ? `Modified: ${escapeHtml(preview.modified)}` : "",
      preview?.size != null ? `Size: ${formatBytes(preview.size)}` : "",
      item.isPublic ? "Public Desktop" : "Your Desktop"
    ].filter(Boolean).map(p => `<span>${p}</span>`).join("");

    backdrop.innerHTML = `
      <div class="wippix-quicklook-card">
        <div class="wippix-quicklook-header">
          <strong>${escapeHtml(item.name)}</strong>
          <div class="wippix-quicklook-actions">
            <button type="button" class="wippix-quicklook-btn primary" data-ql-open>Open</button>
            <button type="button" class="wippix-quicklook-btn" data-ql-close>Close</button>
          </div>
        </div>
        <div class="wippix-quicklook-body">
          ${bodyHtml}
          <div class="wippix-quicklook-meta">${metaParts}</div>
        </div>
      </div>
    `;

    backdrop.addEventListener("click", e => {
      if (e.target === backdrop || e.target.closest("[data-ql-close]")) {
        closeQuickLook();
      } else if (e.target.closest("[data-ql-open]")) {
        closeQuickLook();
        launchDesktopItem(item);
      }
    });

    document.body.appendChild(backdrop);
    activeQuickLook = backdrop;
  }

  /* =========================================================================
   * Real Windows 11 Desktop Shortcuts Rendering & Interaction
   * ========================================================================= */
  function closeContextMenu() {
    if (!activeMenu) return;
    activeMenu.remove();
    activeMenu = null;
  }

  async function launchDesktopItem(item, buttonEl) {
    const host = bridge();
    if (!host || typeof host.OpenFileSystemItem !== "function") {
      toast("Windows desktop launching is available in the installed Wippix host.");
      return;
    }
    if (buttonEl) {
      buttonEl.classList.remove("is-launching");
      void buttonEl.offsetWidth;
      buttonEl.classList.add("is-launching");
      window.setTimeout(() => buttonEl.classList.remove("is-launching"), 450);
    }
    try {
      window.playWippixSound?.("open");
      await host.OpenFileSystemItem(item.path);
    } catch (err) {
      toast("Could not open " + item.name + ": " + (err?.message || "Unavailable"));
    }
  }

  function showItemContextMenu(event, item, buttonEl) {
    event.preventDefault();
    event.stopPropagation();
    closeContextMenu();

    const menu = document.createElement("div");
    menu.className = "wippix-item-menu";
    menu.setAttribute("role", "menu");
    menu.innerHTML = `
      <button type="button" data-action="open"><span>Open</span><span>↵</span></button>
      <button type="button" data-action="quicklook"><span>Quick Look</span><span>Space</span></button>
      ${item.kind !== "folder" ? `<button type="button" data-action="pin-dock"><span>Pin to Dock</span><span>＋</span></button>` : ""}
      <button type="button" data-action="reveal"><span>Open file location</span><span>↗</span></button>
      <hr>
      <button type="button" data-action="refresh"><span>Refresh Windows Desktop</span><span>↻</span></button>
      <button type="button" class="danger" data-action="trash"><span>Move to Bin</span><span>⌫</span></button>
    `;

    menu.style.left = Math.min(event.clientX, window.innerWidth - 220) + "px";
    menu.style.top = Math.min(event.clientY, window.innerHeight - 210) + "px";

    menu.addEventListener("click", async e => {
      const action = e.target.closest("[data-action]")?.dataset.action;
      if (!action) return;
      closeContextMenu();
      const host = bridge();
      if (action === "open") {
        await launchDesktopItem(item, buttonEl);
      } else if (action === "quicklook") {
        await openQuickLook(item);
      } else if (action === "pin-dock" && host?.PinDesktopShortcutToCatalog) {
        try {
          const raw = await host.PinDesktopShortcutToCatalog(item.path);
          const appObj = raw ? JSON.parse(raw) : null;
          if (appObj?.id) {
            window.dispatchEvent(new CustomEvent("wippix:pin-desktop-app", { detail: appObj }));
            toast(`Pinned "${item.name}" to Dock.`);
          }
        } catch {
          toast("Could not pin item to Dock.");
        }
      } else if (action === "reveal" && host?.OpenDesktopItemLocation) {
        try { await host.OpenDesktopItemLocation(item.path); } catch {}
      } else if (action === "refresh") {
        await refreshDesktopItems(true);
        toast("Windows Desktop shortcuts refreshed.");
      } else if (action === "trash" && host?.DeleteDesktopItemToRecycleBin) {
        try {
          const ok = await host.DeleteDesktopItemToRecycleBin(item.path);
          if (ok) {
            toast(`Moved "${item.name}" to Recycle Bin.`);
            window.setTimeout(() => refreshDesktopItems(true), 400);
          }
        } catch {
          toast("Could not move item to Recycle Bin.");
        }
      }
    });

    document.body.appendChild(menu);
    activeMenu = menu;
  }

  function attachDrag(button, item, layer, positions) {
    let dragging = false;
    let moved = false;
    let startX = 0;
    let startY = 0;
    let origX = 0;
    let origY = 0;

    button.addEventListener("pointerdown", e => {
      if (e.button !== 0) return;
      dragging = true;
      moved = false;
      startX = e.clientX;
      startY = e.clientY;
      origX = parseFloat(button.style.left) || 0;
      origY = parseFloat(button.style.top) || 0;
      button.setPointerCapture(e.pointerId);
    });

    button.addEventListener("pointermove", e => {
      if (!dragging) return;
      const dx = e.clientX - startX;
      const dy = e.clientY - startY;
      if (!moved && Math.hypot(dx, dy) < 6) return;
      moved = true;
      button.classList.add("desktop-icon-dragging");
      const maxX = Math.max(24, (layer.clientWidth || window.innerWidth) - 96);
      const maxY = Math.max(24, (layer.clientHeight || window.innerHeight - 160) - 102);
      const nx = Math.max(12, Math.min(maxX, origX + dx));
      const ny = Math.max(12, Math.min(maxY, origY + dy));
      button.style.left = nx + "px";
      button.style.top = ny + "px";
    });

    button.addEventListener("pointerup", e => {
      if (!dragging) return;
      dragging = false;
      try { button.releasePointerCapture(e.pointerId); } catch {}
      if (moved) {
        button.classList.remove("desktop-icon-dragging");
        const grid = 24;
        const snappedX = Math.round((parseFloat(button.style.left) || 0) / grid) * grid;
        const snappedY = Math.round((parseFloat(button.style.top) || 0) / grid) * grid;
        button.style.left = Math.max(12, snappedX) + "px";
        button.style.top = Math.max(12, snappedY) + "px";
        positions[item.id] = { x: parseFloat(button.style.left), y: parseFloat(button.style.top) };
        savePositions(positions);
      }
    });
  }

  function computeGridCoords(index, layer, placement) {
    const width = Math.max(420, layer.clientWidth || (window.innerWidth - 280));
    // Leave generous bottom clearance for the floating Dock
    const usableHeight = Math.max(320, (layer.clientHeight || (window.innerHeight - 104)) - 116);
    const cellW = 102;
    const cellH = 104;
    const rowsPerCol = Math.max(3, Math.floor(usableHeight / cellH));
    const col = Math.floor(index / rowsPerCol);
    const row = index % rowsPerCol;
    const top = 16 + row * cellH;
    const left = placement === "right"
      ? Math.max(14, width - 18 - (col + 1) * cellW + 10)
      : Math.min(Math.max(14, width - 96), 16 + col * cellW);
    return { left, top };
  }

  function arrangeDesktopIcons(sideOverride) {
    const placement = sideOverride || (getIconPlacement() === "hidden" ? "left" : getIconPlacement());
    if (sideOverride) {
      try { localStorage.setItem(PLACEMENT_KEY, placement); } catch {}
    }
    try { localStorage.removeItem(POSITIONS_KEY); } catch {}
    const layer = $(".desktop-icons");
    if (layer) {
      layer.classList.remove("desktop-icons-hidden");
      try { localStorage.setItem("desktop.icons-hidden", "false"); } catch {}
    }
    renderDesktopItems();
    toast(`Desktop icons arranged on the ${placement} in a clean grid.`);
  }

  function renderDesktopItems() {
    const layer = $(".desktop-icons");
    if (!layer) return;

    const placement = getIconPlacement();
    layer.classList.toggle("desktop-icons-hidden", placement === "hidden");

    layer.querySelectorAll(".win-desktop-item").forEach(el => el.remove());

    if (!desktopItems.length) {
      layer.classList.remove("has-windows-desktop");
      return;
    }

    layer.classList.add("has-windows-desktop");
    const positions = loadPositions();

    desktopItems.forEach((item, index) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "desktop-icon win-desktop-item" + (selectedItemId === item.id ? " is-selected" : "");
      btn.dataset.desktopIcon = item.id;
      btn.dataset.winDesktopPath = item.path;
      btn.title = item.name + (item.targetPath && item.targetPath !== item.path ? `\n${item.targetPath}` : "");

      const fallback = computeGridCoords(index, layer, placement);
      const saved = positions[item.id];
      const maxX = Math.max(16, (layer.clientWidth || window.innerWidth) - 96);
      const maxY = Math.max(16, (layer.clientHeight || window.innerHeight - 104) - 116);
      const left = Number.isFinite(saved?.x) ? Math.max(12, Math.min(maxX, saved.x)) : fallback.left;
      const top = Number.isFinite(saved?.y) ? Math.max(12, Math.min(maxY, saved.y)) : fallback.top;
      btn.style.position = "absolute";
      btn.style.left = left + "px";
      btn.style.top = top + "px";
      btn.style.right = "auto";
      btn.style.bottom = "auto";
      btn.style.transform = "";

      const art = document.createElement("span");
      art.className = "win-desktop-icon-art";
      if (item.icon) {
        const img = document.createElement("img");
        img.src = item.icon;
        img.alt = "";
        img.draggable = false;
        img.onerror = () => {
          img.remove();
          art.innerHTML = `<span class="win-desktop-icon-fallback">${item.kind === "folder" ? "📁" : escapeHtml(item.name.slice(0, 1).toUpperCase())}</span>`;
        };
        art.appendChild(img);
      } else {
        art.innerHTML = `<span class="win-desktop-icon-fallback">${item.kind === "folder" ? "📁" : escapeHtml(item.name.slice(0, 1).toUpperCase())}</span>`;
      }

      if (item.kind === "shortcut" || item.kind === "url") {
        const badge = document.createElement("span");
        badge.className = "win-desktop-shortcut-badge";
        badge.setAttribute("aria-hidden", "true");
        badge.textContent = "↗";
        art.appendChild(badge);
      }

      const label = document.createElement("span");
      label.className = "win-desktop-label";
      label.textContent = item.name;

      btn.append(art, label);

      btn.addEventListener("click", e => {
        e.stopPropagation();
        selectedItemId = item.id;
        layer.querySelectorAll(".win-desktop-item.is-selected").forEach(el => el.classList.remove("is-selected"));
        btn.classList.add("is-selected");
      });

      btn.addEventListener("dblclick", e => {
        e.stopPropagation();
        launchDesktopItem(item, btn);
      });

      btn.addEventListener("contextmenu", e => showItemContextMenu(e, item, btn));
      attachDrag(btn, item, layer, positions);
      layer.appendChild(btn);
    });
  }

  async function refreshDesktopItems(force = false) {
    const host = bridge();
    if (!host) return [];
    try {
      if (force && typeof host.RefreshWindowsDesktopItems === "function") {
        await host.RefreshWindowsDesktopItems();
        await new Promise(r => setTimeout(r, 450));
      }
      if (typeof host.GetWindowsDesktopItemsStateJson === "function") {
        for (let attempt = 0; attempt < 25; attempt++) {
          const state = JSON.parse(await host.GetWindowsDesktopItemsStateJson()) || {};
          if (state.ready) {
            desktopItems = Array.isArray(state.items) ? state.items : [];
            renderDesktopItems();
            window.dispatchEvent(new CustomEvent("wippix:desktop-items-ready", { detail: { items: desktopItems } }));
            return desktopItems;
          }
          await new Promise(r => setTimeout(r, 250));
        }
      }
    } catch (err) {
      console.warn("Could not load Windows desktop shortcuts.", err);
    }
    return desktopItems;
  }

  /* =========================================================================
   * Instant Windows 11 Preferences Auto-Migration
   * ========================================================================= */
  async function syncWindowsPreferences({ force = false } = {}) {
    const host = bridge();
    if (!host || typeof host.GetWindowsEnvironmentProfileJson !== "function") return null;

    try {
      const profile = JSON.parse(await host.GetWindowsEnvironmentProfileJson()) || null;
      if (!profile) return null;
      lastProfile = profile;

      const alreadyMigrated = localStorage.getItem(PREFS_SYNCED_KEY) === "1";

      // Always apply accent color & user avatar on first migration or forced resync
      if (force || !alreadyMigrated) {
        if (profile.accentHex) {
          applyWindowsAccent(profile.accentHex);
          try { localStorage.setItem("desktop.win11-accent.v1", profile.accentHex); } catch {}
        }
        if (profile.theme === "light" || profile.theme === "dark") {
          document.body.classList.toggle("theme-light", profile.theme === "light");
        }
        if (typeof profile.clock24h === "boolean") {
          try { localStorage.setItem("desktop.clock-24h.v1", profile.clock24h ? "1" : "0"); } catch {}
        }
        if (profile.transparencyEnabled === false) {
          document.body.classList.add("reduced-transparency");
        }
        if (profile.animationsEnabled === false) {
          document.body.classList.add("reduced-motion");
        }
        if (profile.userAvatarDataUri) {
          try { localStorage.setItem("desktop.win11-avatar.v1", profile.userAvatarDataUri); } catch {}
          applyUserAvatar(profile.userAvatarDataUri, profile.userName);
        }

        // Import current Windows wallpaper if user hasn't picked a custom Wippix wallpaper yet
        const hasSavedWallpaper = Boolean(localStorage.getItem(PHOTO_KEY));
        if ((force || !hasSavedWallpaper) && profile.hasWindowsWallpaper && typeof host.GetCurrentWindowsWallpaperDataUri === "function") {
          const uri = String(await host.GetCurrentWindowsWallpaperDataUri() || "");
          if (uri) {
            try { localStorage.setItem(PHOTO_KEY, uri); } catch {}
            window.setDesktopWallpaperImage?.(uri);
            try {
              const existingSetup = JSON.parse(localStorage.getItem(SETUP_KEY) || "{}");
              existingSetup.wallpaper = "windows";
              existingSetup.theme = profile.theme || existingSetup.theme || "dark";
              if (profile.userName) existingSetup.name = profile.userName;
              localStorage.setItem(SETUP_KEY, JSON.stringify(existingSetup));
            } catch {}
          }
        }

        try { localStorage.setItem(PREFS_SYNCED_KEY, "1"); } catch {}
      } else {
        // Re-apply saved Windows 11 accent & avatar on subsequent boots
        const savedAccent = localStorage.getItem("desktop.win11-accent.v1") || profile.accentHex;
        if (savedAccent) applyWindowsAccent(savedAccent);
        const savedAvatar = localStorage.getItem("desktop.win11-avatar.v1") || profile.userAvatarDataUri;
        if (savedAvatar) applyUserAvatar(savedAvatar, profile.userName);
      }

      window.dispatchEvent(new CustomEvent("wippix:windows-profile", { detail: profile }));
      return profile;
    } catch (err) {
      console.warn("Windows preferences sync unavailable.", err);
      return null;
    }
  }

  async function resyncAll() {
    toast("Syncing desktop shortcuts, taskbar apps & Windows 11 preferences…");
    const host = bridge();
    if (host && typeof host.QueueInstalledAppsRefresh === "function") {
      try { await host.QueueInstalledAppsRefresh(true); } catch {}
    }
    await Promise.all([
      syncWindowsPreferences({ force: true }),
      refreshDesktopItems(true)
    ]);
    window.dispatchEvent(new CustomEvent("wippix:resync-taskbar-dock"));
    toast("Synced from Windows 11.");
  }

  /* =========================================================================
   * Settings -> Desktop & Dock: 1-Click "Re-sync from Windows 11" + Time-of-Day
   * ========================================================================= */
  function injectMigrationSettingsCard() {
    // 1. Appearance tab: visual Dark Glass / Light Glass mini-desktop preview cards + Accent Swatches
    const appearancePanel = $('[data-settings-panel="appearance"]');
    if (appearancePanel && !$("#wippixThemePreviewCard")) {
      const themeCard = document.createElement("section");
      themeCard.id = "wippixThemePreviewCard";
      themeCard.className = "wippix-settings-visual-card";
      const isLight = document.body.classList.contains("theme-light");
      const curAccent = (localStorage.getItem("desktop.win11-accent.v1") || "#0A84FF").toLowerCase();
      const swatches = [
        ["#0A84FF", "Blue"], ["#5E5CE6", "Indigo"], ["#BF5AF2", "Purple"],
        ["#FF375F", "Pink"], ["#FF9F0A", "Orange"], ["#30D158", "Green"]
      ];
      themeCard.innerHTML = `
        <div class="wippix-sv-head"><strong>Appearance &amp; Accent</strong><small>Choose how Wippix Liquid Glass looks across your desktop</small></div>
        <div class="wippix-sv-grid is-two">
          <button type="button" class="wippix-sv-option${!isLight ? " is-active" : ""}" data-sv-theme="dark">
            <span class="wippix-sv-thumb is-dark"><i></i><b></b><em></em></span>
            <strong>Dark Glass</strong>
            <small>Deep obsidian refraction</small>
          </button>
          <button type="button" class="wippix-sv-option${isLight ? " is-active" : ""}" data-sv-theme="light">
            <span class="wippix-sv-thumb is-light"><i></i><b></b><em></em></span>
            <strong>Light Glass</strong>
            <small>Bright frosted clarity</small>
          </button>
        </div>
        <div class="wippix-sv-swatch-bar">
          <span>Accent Colour</span>
          <div class="setup-v2-swatches">
            ${swatches.map(([hex, label]) => `<button type="button" class="setup-swatch${curAccent === hex.toLowerCase() ? " selected" : ""}" data-sv-accent="${hex}" style="--sw:${hex}" title="${label}"></button>`).join("")}
          </div>
        </div>
      `;
      themeCard.addEventListener("click", e => {
        const next = e.target.closest("[data-sv-theme]")?.dataset.svTheme;
        if (next) {
          document.body.classList.toggle("theme-light", next === "light");
          try {
            const s = JSON.parse(localStorage.getItem(SETUP_KEY) || "{}");
            s.theme = next;
            localStorage.setItem(SETUP_KEY, JSON.stringify(s));
          } catch {}
          themeCard.querySelectorAll("[data-sv-theme]").forEach(b => b.classList.toggle("is-active", b.dataset.svTheme === next));
          return;
        }
        const acc = e.target.closest("[data-sv-accent]")?.dataset.svAccent;
        if (acc) {
          applyWindowsAccent(acc);
          try { localStorage.setItem("desktop.win11-accent.v1", acc); } catch {}
          themeCard.querySelectorAll("[data-sv-accent]").forEach(b => b.classList.toggle("selected", b.dataset.svAccent === acc));
          toast("Accent colour updated.");
        }
      });
      appearancePanel.prepend(themeCard);
    }

    // 2. Lock Screen tab: embedded live Lock Screen preview + Clock Style / Font / Size / Tint / Dim controls
    const lockPanel = $('[data-settings-panel="lock"]');
    if (lockPanel && !$("#wippixInlineLockStudio")) {
      ensureLiquidGlassTextFilters();
      const prefs = loadLockClockPrefs();
      const lockTints = [
        ["#ffffff", "Crystal"], ["#bfe6ff", "Sky"], ["#b7f5de", "Mint"],
        ["#d7c7ff", "Lavender"], ["#ffd1b8", "Peach"], ["#ffe7a8", "Gold"]
      ];
      const lockCard = document.createElement("section");
      lockCard.id = "wippixInlineLockStudio";
      lockCard.className = "wippix-settings-visual-card";
      lockCard.innerHTML = `
        <div class="wippix-sv-head"><strong>Lock Screen Customisation</strong><small>Live macOS 27 Liquid Glass clock preview — changes apply instantly</small></div>
        <div class="wippix-lock-studio-preview" id="wippixSettingsLockPreview">
          <div class="wippix-lock-studio-date"></div>
          <div class="wippix-lock-studio-time"></div>
        </div>
        <div class="wippix-lock-studio-row"><span>Clock Style</span>
          <div class="wippix-lock-studio-chips">
            <button type="button" data-cl-look="liquid-glass">Liquid Glass</button>
            <button type="button" data-cl-look="frosted">Frosted</button>
            <button type="button" data-cl-look="serif">Serif Glass</button>
            <button type="button" data-cl-look="solid">Solid</button>
          </div>
        </div>
        <div class="wippix-lock-studio-row"><span>Font</span>
          <div class="wippix-lock-studio-chips">
            <button type="button" data-cl-font="outfit">Display</button>
            <button type="button" data-cl-font="serif">Serif</button>
            <button type="button" data-cl-font="condensed">Condensed</button>
            <button type="button" data-cl-font="mono">Mono</button>
          </div>
        </div>
        <div class="wippix-lock-studio-row"><span>Size</span>
          <div class="wippix-lock-studio-chips is-three">
            <button type="button" data-cl-size="small">Small</button>
            <button type="button" data-cl-size="medium">Medium</button>
            <button type="button" data-cl-size="large">Large</button>
          </div>
        </div>
        <div class="wippix-sv-swatch-bar">
          <span>Clock Tint</span>
          <div class="setup-v2-swatches">
            ${lockTints.map(([hex, label]) => `<button type="button" class="setup-swatch${(prefs.tint || "#ffffff").toLowerCase() === hex.toLowerCase() ? " selected" : ""}" data-cl-tint="${hex}" style="--sw:${hex}" title="${label}"></button>`).join("")}
          </div>
        </div>
        <label class="wippix-sv-toggle-row">
          <span><strong>Wallpaper Dimming</strong><small>Darken the lock screen backdrop for higher clock contrast</small></span>
          <input type="range" id="wippixLockDimRange" min="0" max="60" value="${prefs.dim}" style="width:130px;accent-color:#0a84ff;">
        </label>
        <div class="wippix-win11-sync-actions">
          <button type="button" class="wippix-win11-sync-btn" id="wippixPreviewLockNowBtn">Preview Lock Screen Now</button>
        </div>
      `;
      const prev = lockCard.querySelector("#wippixSettingsLockPreview");
      const wp = localStorage.getItem(PHOTO_KEY);
      if (wp && prev) prev.style.backgroundImage = `url('${wp}')`;
      const now = new Date();
      lockCard.querySelector(".wippix-lock-studio-date").textContent = now.toLocaleDateString(undefined, { weekday: "long", day: "numeric", month: "long" });
      lockCard.querySelector(".wippix-lock-studio-time").textContent = now.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", hour12: false });

      const syncInline = () => {
        applyLockClockPrefs(prefs, prev);
        lockCard.querySelectorAll("[data-cl-look]").forEach(b => b.classList.toggle("is-active", b.dataset.clLook === prefs.look));
        lockCard.querySelectorAll("[data-cl-font]").forEach(b => b.classList.toggle("is-active", b.dataset.clFont === prefs.font));
        lockCard.querySelectorAll("[data-cl-size]").forEach(b => b.classList.toggle("is-active", b.dataset.clSize === prefs.size));
        lockCard.querySelectorAll("[data-cl-tint]").forEach(b => b.classList.toggle("selected", b.dataset.clTint.toLowerCase() === (prefs.tint || "#ffffff").toLowerCase()));
      };
      syncInline();

      lockCard.addEventListener("click", e => {
        if (e.target.closest("#wippixPreviewLockNowBtn")) {
          const settingsBackdrop = $("#settingsBackdrop");
          if (settingsBackdrop) settingsBackdrop.hidden = true;
          window.openCometLockScreen?.();
          return;
        }
        const look = e.target.closest("[data-cl-look]")?.dataset.clLook;
        const font = e.target.closest("[data-cl-font]")?.dataset.clFont;
        const size = e.target.closest("[data-cl-size]")?.dataset.clSize;
        const tint = e.target.closest("[data-cl-tint]")?.dataset.clTint;
        if (!look && !font && !size && !tint) return;
        if (look) prefs.look = look;
        if (font) prefs.font = font;
        if (size) prefs.size = size;
        if (tint) prefs.tint = tint;
        try { localStorage.setItem(LOCK_CLOCK_KEY, JSON.stringify(prefs)); } catch {}
        applyLockClockPrefs(prefs);
        syncInline();
      });
      lockCard.querySelector("#wippixLockDimRange")?.addEventListener("input", e => {
        prefs.dim = Number(e.target.value);
        try { localStorage.setItem(LOCK_CLOCK_KEY, JSON.stringify(prefs)); } catch {}
        applyLockClockPrefs(prefs);
        applyLockClockPrefs(prefs, prev);
      });
      lockPanel.prepend(lockCard);
    }

    // 3. Desktop & Dock tab: visual Desktop Icon Placement + Dock Size + Home Customisation + Windows 11 Sync
    const container = $('[data-settings-panel="desktop"]') || $("#settingsPersonalisation, #settingsDesktopPanel, .settings-panel, #systemPreferencesBody");
    if (!container || $("#wippixWin11MigrationCard")) return;

    const card = document.createElement("section");
    card.id = "wippixWin11MigrationCard";
    card.className = "wippix-settings-visual-card";
    const todChecked = localStorage.getItem(TOD_KEY) !== "off" ? "checked" : "";
    const curPlacement = getIconPlacement();
    const curDockSize = localStorage.getItem("desktop.dock-size.v1") || "standard";
    const showLiveStats = localStorage.getItem("desktop.show-live-stats.v1") !== "off";
    card.innerHTML = `
      <div class="wippix-sv-head"><strong>Home, Dock &amp; Windows 11 Sync</strong><small>Customise your desktop layout, dock size, and Windows 11 taskbar sync</small></div>
      <div class="wippix-sv-grid is-three" role="group" aria-label="Desktop icon placement">
        <button type="button" class="wippix-sv-option${curPlacement === "left" ? " is-active" : ""}" data-icon-place="left">
          <span class="wippix-sv-thumb is-icons-left"><i></i><b></b><em></em></span>
          <strong>Left Side</strong>
          <small>Windows style</small>
        </button>
        <button type="button" class="wippix-sv-option${curPlacement === "right" ? " is-active" : ""}" data-icon-place="right">
          <span class="wippix-sv-thumb is-icons-right"><i></i><b></b><em></em></span>
          <strong>Right Side</strong>
          <small>macOS style</small>
        </button>
        <button type="button" class="wippix-sv-option${curPlacement === "hidden" ? " is-active" : ""}" data-icon-place="hidden">
          <span class="wippix-sv-thumb is-icons-hidden"><i></i><em></em></span>
          <strong>Hidden</strong>
          <small>Clean wallpaper</small>
        </button>
      </div>
      <div class="wippix-lock-studio-row" style="margin-top:4px;"><span>Dock Size</span>
        <div class="wippix-lock-studio-chips is-three">
          <button type="button" class="${curDockSize === "compact" ? "is-active" : ""}" data-sv-dock-size="compact">Compact</button>
          <button type="button" class="${curDockSize === "standard" ? "is-active" : ""}" data-sv-dock-size="standard">Standard</button>
          <button type="button" class="${curDockSize === "large" ? "is-active" : ""}" data-sv-dock-size="large">Large</button>
        </div>
      </div>
      <div class="wippix-win11-sync-actions">
        <button type="button" class="wippix-win11-sync-btn" id="wippixResyncWin11Btn">Re-sync Windows 11 &amp; Dock</button>
        <button type="button" class="wippix-win11-sync-btn secondary" id="wippixResetIconPosBtn">Auto-arrange icons</button>
        <button type="button" class="wippix-win11-sync-btn secondary" id="wippixLockCustomizeOpen">Lock Screen Studio…</button>
      </div>
      <label class="wippix-sv-toggle-row">
        <span><strong>Show live CPU / RAM / Net in Menu Bar</strong><small>Real-time system telemetry right in the top bar</small></span>
        <input type="checkbox" id="wippixLiveStatsToggle" ${showLiveStats ? "checked" : ""}>
      </label>
      <label class="wippix-sv-toggle-row">
        <span><strong>Dynamic Time-of-Day tinting</strong><small>Subtle atmospheric wallpaper lighting from dawn to night</small></span>
        <input type="checkbox" id="wippixTodToggle" ${todChecked}>
      </label>
      <label class="wippix-sv-toggle-row">
        <span><strong>Show home screen text</strong><small>Display custom headline text over your wallpaper (off by default)</small></span>
        <input type="checkbox" id="wippixHeroTextToggle" ${localStorage.getItem(HERO_TEXT_KEY) === "on" ? "checked" : ""}>
      </label>
      <input type="text" id="wippixHeroTextInput" maxlength="32" placeholder="Home screen text (e.g. Welcome)" value="${escapeHtml(localStorage.getItem(HERO_TITLE_KEY) || "Welcome")}" style="padding:8px 12px;border-radius:10px;border:1px solid rgba(255,255,255,0.2);background:rgba(0,0,0,0.25);color:inherit;font:inherit;font-size:12.5px;" ${localStorage.getItem(HERO_TEXT_KEY) === "on" ? "" : "hidden"}>
      <label class="wippix-sv-toggle-row">
        <span><strong>Low-End / Eco performance mode</strong><small>Lighter blur and lower GPU usage for laptops and older PCs</small></span>
        <input type="checkbox" id="wippixEcoToggle" ${document.body.classList.contains("wippix-eco-mode") ? "checked" : ""}>
      </label>
    `;

    card.querySelectorAll("[data-icon-place]").forEach(btn => {
      btn.addEventListener("click", () => {
        const next = btn.dataset.iconPlace;
        setIconPlacement(next, true);
        card.querySelectorAll("[data-icon-place]").forEach(b => {
          b.classList.toggle("is-active", b.dataset.iconPlace === next);
        });
        toast(next === "hidden" ? "Desktop icons hidden." : `Desktop icons placed on the ${next}.`);
      });
    });
    card.querySelectorAll("[data-sv-dock-size]").forEach(btn => {
      btn.addEventListener("click", () => {
        const next = btn.dataset.svDockSize;
        document.body.dataset.dockSize = next;
        try { localStorage.setItem("desktop.dock-size.v1", next); } catch {}
        card.querySelectorAll("[data-sv-dock-size]").forEach(b => b.classList.toggle("is-active", b.dataset.svDockSize === next));
        toast("Dock size set to " + next + ".");
      });
    });
    card.querySelector("#wippixLiveStatsToggle")?.addEventListener("change", e => {
      const on = e.target.checked;
      try { localStorage.setItem("desktop.show-live-stats.v1", on ? "on" : "off"); } catch {}
      document.body.classList.toggle("wippix-hide-live-stats", !on);
    });
    card.querySelector("#wippixResyncWin11Btn")?.addEventListener("click", () => resyncAll());
    card.querySelector("#wippixLockCustomizeOpen")?.addEventListener("click", () => openLockCustomizer());
    card.querySelector("#wippixResetIconPosBtn")?.addEventListener("click", () => arrangeDesktopIcons());
    card.querySelector("#wippixTodToggle")?.addEventListener("change", e => {
      try { localStorage.setItem(TOD_KEY, e.target.checked ? "on" : "off"); } catch {}
      applyTimeOfDayTint();
    });
    const heroInput = card.querySelector("#wippixHeroTextInput");
    card.querySelector("#wippixHeroTextToggle")?.addEventListener("change", e => {
      const on = e.target.checked;
      try { localStorage.setItem(HERO_TEXT_KEY, on ? "on" : "off"); } catch {}
      if (heroInput) heroInput.hidden = !on;
      applyHeroTextPref();
    });
    heroInput?.addEventListener("input", e => {
      try { localStorage.setItem(HERO_TITLE_KEY, e.target.value); } catch {}
      applyHeroTextPref();
    });
    card.querySelector("#wippixEcoToggle")?.addEventListener("change", e => {
      try { localStorage.setItem(ECO_KEY, e.target.checked ? "on" : "off"); } catch {}
      applyEcoMode();
      toast(e.target.checked ? "Eco performance mode enabled." : "Full Liquid Glass effects enabled.");
    });

    container.prepend(card);
  }

  // Global keyboard & click handlers for Quick Look & deselect
  document.addEventListener("click", () => {
    closeContextMenu();
    if (selectedItemId) {
      selectedItemId = null;
      document.querySelectorAll(".win-desktop-item.is-selected").forEach(el => el.classList.remove("is-selected"));
    }
  });

  document.addEventListener("keydown", e => {
    if (e.key === "Escape") {
      closeContextMenu();
      closeQuickLook();
      return;
    }
    if (e.code === "Space" && selectedItemId && !e.altKey && !e.ctrlKey && !e.metaKey) {
      const activeTag = document.activeElement?.tagName;
      if (activeTag === "INPUT" || activeTag === "TEXTAREA" || document.activeElement?.isContentEditable) return;
      e.preventDefault();
      if (activeQuickLook) {
        closeQuickLook();
      } else {
        const item = desktopItems.find(i => i.id === selectedItemId);
        if (item) openQuickLook(item);
      }
    }
  });

  window.WippixWindowsSync = {
    resyncAll,
    openLockCustomizer,
    refreshDesktopItems,
    syncWindowsPreferences,
    arrangeDesktopIcons,
    getIconPlacement,
    setIconPlacement,
    getDesktopItems: () => desktopItems.slice(),
    getProfile: () => lastProfile,
    openQuickLook,
    launchDesktopItem,
    setTimeOfDayTint: enabled => {
      try { localStorage.setItem(TOD_KEY, enabled ? "on" : "off"); } catch {}
      applyTimeOfDayTint();
    }
  };

  async function boot() {
    initLockScreenLook();
    const savedDockSize = localStorage.getItem("desktop.dock-size.v1");
    if (savedDockSize) document.body.dataset.dockSize = savedDockSize;
    if (localStorage.getItem("desktop.show-live-stats.v1") === "off") {
      document.body.classList.add("wippix-hide-live-stats");
    }
    const savedAccent = localStorage.getItem("desktop.win11-accent.v1");
    if (savedAccent) applyWindowsAccent(savedAccent);
    const savedAvatar = localStorage.getItem("desktop.win11-avatar.v1");
    if (savedAvatar) applyUserAvatar(savedAvatar);

    // Always restore the user's previous saved wallpaper immediately so updates never wipe it
    const savedPhoto = localStorage.getItem(PHOTO_KEY);
    if (savedPhoto) {
      window.setDesktopWallpaperImage?.(savedPhoto);
    }

    // Wait briefly for WebView2 bridge to be ready
    for (let i = 0; i < 20; i++) {
      if (bridge()) break;
      await new Promise(r => setTimeout(r, 250));
    }

    await Promise.all([
      syncWindowsPreferences({ force: false }),
      refreshDesktopItems(false)
    ]);

    injectMigrationSettingsCard();
    initLockScreenLook();
    window.setTimeout(injectMigrationSettingsCard, 1500);
    window.addEventListener("resize", () => renderDesktopItems());

    // Real-time Desktop sync via FileSystemWatcher revision counter (zero idle overhead)
    let lastRevision = -1;
    window.setInterval(async () => {
      if (document.hidden) return;
      const host = bridge();
      if (!host || typeof host.GetDesktopItemsRevision !== "function") return;
      try {
        const rev = Number(await host.GetDesktopItemsRevision());
        if (lastRevision === -1) {
          lastRevision = rev;
        } else if (rev !== lastRevision) {
          lastRevision = rev;
          await refreshDesktopItems(false);
        }
      } catch {}
    }, 2500);
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", boot, { once: true });
  } else {
    boot();
  }
})();

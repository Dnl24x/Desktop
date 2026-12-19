/* =========================================================================
 * macOS 26.5 Tahoe Dock Physics & Preferences Controller (v0.8.8)
 * - True horizontal Dock capsule extension (slot width expands with cosine wave)
 * - Bottom-baseline upward icon emergence (icons rise above the glass top rim)
 * - Cursor-down vertical bloom (moving cursor down swells & extends the Dock)
 * - 60fps spring-interpolated enter/sweep/exit with zero idle CPU usage
 * - Two-way live sync with Settings -> Desktop & Dock controls
 * ========================================================================= */
(() => {
  "use strict";

  const dock = document.querySelector(".desktop-shell .dock");
  const dockArea = dock?.closest(".dock-area");
  if (!dock || !dockArea) return;

  const STORAGE_KEY = "desktop.dock.preferences.v1";
  const DEFAULTS = { enabled: true, strength: 68, range: 168, iconPx: 54 };
  const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)");
  const coarsePointer = window.matchMedia("(hover: none), (pointer: coarse)");

  let preferences = { ...DEFAULTS };
  try {
    const saved = JSON.parse(localStorage.getItem(STORAGE_KEY) || "null");
    if (saved && typeof saved === "object") {
      preferences.enabled = saved.enabled !== false;
      preferences.strength = Number.isFinite(Number(saved.strength))
        ? Math.min(100, Math.max(15, Number(saved.strength)))
        : DEFAULTS.strength;
      preferences.range = Number.isFinite(Number(saved.range))
        ? Math.min(240, Math.max(90, Number(saved.range)))
        : DEFAULTS.range;
      if (Number.isFinite(Number(saved.iconPx))) {
        preferences.iconPx = Math.min(76, Math.max(36, Math.round(Number(saved.iconPx))));
      }
    }
  } catch {
    preferences = { ...DEFAULTS };
  }

  const getIcons = () => Array.from(dock.querySelectorAll(".dock-app")).filter(el => !el.hidden && el.offsetParent !== null);

  /* Right-click Dock Liquid Glass Preferences Popover */
  const panel = document.createElement("section");
  panel.className = "dock-settings-panel";
  panel.id = "dockSettingsPanel";
  panel.hidden = true;
  panel.setAttribute("role", "dialog");
  panel.setAttribute("aria-label", "Dock settings");
  panel.innerHTML = `
    <div class="dock-settings-heading">
      <strong>Dock Options</strong>
      <button class="dock-settings-close" type="button" aria-label="Close dock settings">×</button>
    </div>
    <label class="dock-settings-control">
      <span class="dock-settings-label">
        <span>Icon size</span>
        <output id="dockPanelIconPxValue">54 px</output>
      </span>
      <input id="dockPanelIconPx" type="range" min="36" max="76" step="2">
    </label>
    <label class="dock-settings-toggle-row">
      <span>Magnification</span>
      <input id="dockMagnificationEnabled" type="checkbox">
    </label>
    <label class="dock-settings-control" id="dockMagnificationSizeControl">
      <span class="dock-settings-label">
        <span>Magnification zoom</span>
        <output id="dockMagnificationSizeValue">1.68×</output>
      </span>
      <input id="dockMagnificationSize" type="range" min="20" max="100" step="5">
    </label>
    <label class="dock-settings-control" id="dockMagnificationRangeControl">
      <span class="dock-settings-label">
        <span>Wave spread</span>
        <output id="dockMagnificationRangeValue">168 px</output>
      </span>
      <input id="dockMagnificationRange" type="range" min="100" max="240" step="10">
    </label>
    <button type="button" id="dockResyncTaskbarBtn" class="wippix-win11-sync-btn" style="width:100%;margin-top:6px;">Re-sync Windows 11 Taskbar</button>
    <p class="dock-settings-hint">Right-click the Dock or open Settings → Desktop &amp; Dock</p>
  `;
  dockArea.appendChild(panel);

  const iconPxInput = panel.querySelector("#dockPanelIconPx");
  const iconPxOutput = panel.querySelector("#dockPanelIconPxValue");
  const enabledInput = panel.querySelector("#dockMagnificationEnabled");
  const sizeInput = panel.querySelector("#dockMagnificationSize");
  const rangeInput = panel.querySelector("#dockMagnificationRange");
  const sizeOutput = panel.querySelector("#dockMagnificationSizeValue");
  const rangeOutput = panel.querySelector("#dockMagnificationRangeValue");
  const sizeControl = panel.querySelector("#dockMagnificationSizeControl");
  const rangeControl = panel.querySelector("#dockMagnificationRangeControl");

  /* Settings modal counterparts */
  const settingsScaleInput = document.querySelector("#dockScale");
  const settingsScaleOutput = document.querySelector("#dockScaleOutput");
  const settingsMagToggle = document.querySelector("#dockMagnificationToggle");
  const settingsMagStrength = document.querySelector("#dockMagnificationStrength");
  const settingsMagStrengthOut = document.querySelector("#dockMagStrengthOutput");
  const settingsMagRow = document.querySelector("#dockMagnificationStrengthRow");

  dock.setAttribute("aria-haspopup", "dialog");
  dock.setAttribute("aria-controls", panel.id);
  dock.setAttribute("aria-expanded", "false");

  const savePreferences = () => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(preferences));
    } catch {}
  };

  const applyIconSizeCss = px => {
    const clamped = Math.min(76, Math.max(36, Math.round(px)));
    preferences.iconPx = clamped;
    document.documentElement.style.setProperty("--tahoe-dock-icon-size", `${clamped}px`);
    const pct = Math.round((clamped / 54) * 100);
    document.documentElement.style.setProperty("--dock-scale", String(pct / 100));
    if (settingsScaleInput && document.activeElement !== settingsScaleInput) {
      settingsScaleInput.value = String(Math.min(140, Math.max(68, pct)));
    }
    if (settingsScaleOutput) settingsScaleOutput.textContent = `${clamped} px`;
    const evoDock = document.querySelector("#evolutionDockScale");
    if (evoDock && document.activeElement !== evoDock) {
      evoDock.value = String(Math.min(125, Math.max(80, pct)));
    }
  };

  const syncAllUi = () => {
    const zoomLabel = (1 + preferences.strength / 100).toFixed(2).replace(/0$/, "") + "×";
    iconPxInput.value = String(preferences.iconPx);
    iconPxOutput.textContent = `${preferences.iconPx} px`;
    enabledInput.checked = preferences.enabled;
    sizeInput.value = String(preferences.strength);
    rangeInput.value = String(preferences.range);
    sizeOutput.textContent = zoomLabel;
    rangeOutput.textContent = `${preferences.range} px`;

    sizeControl.setAttribute("aria-disabled", String(!preferences.enabled));
    rangeControl.setAttribute("aria-disabled", String(!preferences.enabled));
    sizeInput.disabled = !preferences.enabled;
    rangeInput.disabled = !preferences.enabled;

    if (settingsMagToggle) settingsMagToggle.checked = preferences.enabled;
    document.body.classList.toggle("dock-magnification-off", !preferences.enabled);
    if (settingsMagStrength && document.activeElement !== settingsMagStrength) {
      settingsMagStrength.value = String(preferences.strength);
    }
    if (settingsMagStrengthOut) settingsMagStrengthOut.textContent = zoomLabel;
    if (settingsMagRow) settingsMagRow.style.opacity = preferences.enabled ? "1" : "0.5";
  };

  /* Initialize base icon size from Settings #dockScale if present, otherwise saved iconPx */
  if (settingsScaleInput && settingsScaleInput.value) {
    const initPx = Math.round(54 * (Number(settingsScaleInput.value) / 100));
    if (Number.isFinite(initPx) && initPx >= 36 && initPx <= 76) preferences.iconPx = initPx;
  }
  if (settingsMagToggle) {
    preferences.enabled = settingsMagToggle.checked;
  }
  applyIconSizeCss(preferences.iconPx);
  syncAllUi();

  /* -----------------------------------------------------------------------
   * 60fps Cosine-Wave Magnification + Horizontal Capsule Extension Engine
   * ----------------------------------------------------------------------- */
  const weights = new WeakMap();
  let pointerX = null;
  let pointerY = null;
  let isInsideSensor = false;
  let frameId = 0;

  const getBaseSize = () => preferences.iconPx || 54;

  /* Compute invariant unmagnified rest center X of every icon around dockArea midpoint */
  const computeRestCenters = (iconList, baseSize) => {
    const areaRect = dockArea.getBoundingClientRect();
    const dockCenterX = (areaRect.left + areaRect.right) / 2;
    const gap = 7;
    const divider = dock.querySelector(".dock-divider");
    const hasDivider = divider && divider.offsetParent !== null;
    const dividerExtra = hasDivider ? (7 + gap) : 0; // 1px line + 6px margin + extra flex gap

    const count = iconList.length;
    if (!count) return [];

    const totalRestWidth = count * baseSize + Math.max(0, count - 1) * gap + dividerExtra;
    let cursor = dockCenterX - totalRestWidth / 2;
    const binBtn = dock.querySelector("#dockBinButton");

    return iconList.map((icon, idx) => {
      if (hasDivider && icon === binBtn && idx > 0) {
        cursor += dividerExtra;
      }
      const center = cursor + baseSize / 2;
      cursor += baseSize + gap;
      return center;
    });
  };

  const applyIconScale = (icon, scale, weight) => {
    const s = scale.toFixed(4);
    icon.style.setProperty("--dock-item-scale", s);
    icon.style.setProperty("--dock-scale", s);
    icon.style.setProperty("--dock-lift", "0px");
    icon.style.zIndex = weight > 0.01 ? String(20 + Math.round(weight * 30)) : "";
  };

  const hardReset = () => {
    if (frameId) {
      window.cancelAnimationFrame(frameId);
      frameId = 0;
    }
    isInsideSensor = false;
    pointerX = null;
    pointerY = null;
    for (const icon of getIcons()) {
      weights.set(icon, 0);
      applyIconScale(icon, 1, 0);
    }
    dock.classList.remove("is-magnifying");
    window.dispatchEvent(new CustomEvent("wippix:dock-frame"));
  };

  const canMagnify = () =>
    preferences.enabled &&
    !document.body.classList.contains("dock-magnification-off") &&
    !reducedMotion.matches &&
    !coarsePointer.matches &&
    !document.body.classList.contains("reduce-motion") &&
    panel.hidden;

  const stepAnimation = () => {
    frameId = 0;
    const iconList = getIcons();
    if (!iconList.length) return;

    if (!canMagnify()) {
      hardReset();
      return;
    }

    const baseSize = getBaseSize();
    const maxScale = 1 + preferences.strength / 100;
    const dockRect = dock.getBoundingClientRect();
    const dockBottom = dockRect.bottom;
    const restBarHeight = baseSize + 16;
    const restTop = dockBottom - restBarHeight;

    let yFactor = 0;
    if (isInsideSensor && pointerX !== null && pointerY !== null) {
      /* Vertical cursor-down bloom: enters smoothly 30px above restTop and blooms fully as cursor moves down into the Dock */
      const approachTop = restTop - 30;
      const fullDepthY = restTop + baseSize * 0.62;
      const tY = Math.max(0, Math.min(1, (pointerY - approachTop) / Math.max(1, fullDepthY - approachTop)));
      yFactor = tY * tY * (3 - 2 * tY);
    }

    const restCenters = computeRestCenters(iconList, baseSize);
    /* Pushing cursor down into the Dock gently widens the wave spread (+18%) so the capsule extends smoothly */
    const effectiveRadius = preferences.range * (baseSize / 54) * (0.86 + 0.18 * yFactor);

    let stillMoving = false;
    let anyActive = false;

    iconList.forEach((icon, i) => {
      let targetW = 0;
      if (isInsideSensor && pointerX !== null && yFactor > 0.001) {
        const dist = Math.abs(pointerX - restCenters[i]);
        if (dist < effectiveRadius) {
          const u = dist / effectiveRadius;
          /* Authentic Apple cosine bell wave: C1-smooth at center and edges */
          targetW = yFactor * 0.5 * (1 + Math.cos(Math.PI * u));
        }
      }

      const prevW = weights.get(icon) || 0;
      const lerpSpeed = targetW >= prevW ? 0.30 : 0.24;
      let nextW = prevW + (targetW - prevW) * lerpSpeed;

      if (Math.abs(targetW - nextW) > 0.0015) {
        stillMoving = true;
      } else {
        nextW = targetW;
      }

      weights.set(icon, nextW);
      if (nextW > 0.002) anyActive = true;

      const scale = 1 + (maxScale - 1) * nextW;
      applyIconScale(icon, scale, nextW);
    });

    dock.classList.toggle("is-magnifying", anyActive);
    window.dispatchEvent(new CustomEvent("wippix:dock-frame"));

    if (stillMoving || (isInsideSensor && anyActive)) {
      if (stillMoving) {
        frameId = window.requestAnimationFrame(stepAnimation);
      }
    }
  };

  const scheduleStep = () => {
    if (!frameId) frameId = window.requestAnimationFrame(stepAnimation);
  };

  window.addEventListener("pointermove", event => {
    if (event.pointerType && event.pointerType !== "mouse" && event.pointerType !== "pen") return;
    if (!canMagnify()) {
      if (dock.classList.contains("is-magnifying")) hardReset();
      return;
    }

    const baseSize = getBaseSize();
    const dockRect = dock.getBoundingClientRect();
    if (!dockRect.width) return;

    const restTop = dockRect.bottom - (baseSize + 16);
    const sensorTop = Math.min(dockRect.top - 16, restTop - 30);
    const sensorLeft = dockRect.left - 34;
    const sensorRight = dockRect.right + 34;
    const sensorBottom = window.innerHeight + 12;

    const inside =
      event.clientX >= sensorLeft &&
      event.clientX <= sensorRight &&
      event.clientY >= sensorTop &&
      event.clientY <= sensorBottom;

    if (inside) {
      pointerX = event.clientX;
      pointerY = event.clientY;
      isInsideSensor = true;
      scheduleStep();
    } else if (isInsideSensor) {
      isInsideSensor = false;
      scheduleStep();
    }
  }, { passive: true });

  document.addEventListener("pointerleave", () => {
    if (isInsideSensor) {
      isInsideSensor = false;
      scheduleStep();
    }
  }, { passive: true });

  /* Right-click Dock popover open/close */
  const closePanel = () => {
    panel.classList.remove("is-open");
    dock.setAttribute("aria-expanded", "false");
    panel.hidden = true;
  };

  const openPanel = () => {
    hardReset();
    panel.hidden = false;
    syncAllUi();
    requestAnimationFrame(() => panel.classList.add("is-open"));
    dock.setAttribute("aria-expanded", "true");
  };

  dock.addEventListener("contextmenu", event => {
    /* Allow individual Windows app icons to show their own pin/quit menu if right-clicked directly on a Windows app, otherwise show Dock options */
    if (event.target.closest(".dock-apps .dock-app[data-win-app-id]")) return;
    event.preventDefault();
    event.stopPropagation();
    if (!panel.hidden && panel.classList.contains("is-open")) closePanel();
    else openPanel();
  });

  /* Live bindings for Dock right-click panel */
  iconPxInput.addEventListener("input", () => {
    applyIconSizeCss(Number(iconPxInput.value));
    syncAllUi();
    savePreferences();
    settingsScaleInput?.dispatchEvent(new Event("change", { bubbles: true }));
  });

  enabledInput.addEventListener("change", () => {
    preferences.enabled = enabledInput.checked;
    syncAllUi();
    savePreferences();
    if (!preferences.enabled) hardReset();
  });

  sizeInput.addEventListener("input", () => {
    preferences.strength = Number(sizeInput.value);
    syncAllUi();
    savePreferences();
  });

  rangeInput.addEventListener("input", () => {
    preferences.range = Number(rangeInput.value);
    syncAllUi();
    savePreferences();
  });

  /* Live bindings from Settings -> Desktop & Dock */
  window.addEventListener("wippix:dock-prefs-sync", e => {
    const detail = e.detail || {};
    if (Number.isFinite(detail.iconPx)) {
      preferences.iconPx = Math.min(76, Math.max(36, Math.round(detail.iconPx)));
    }
    if (typeof detail.magnification === "boolean") {
      preferences.enabled = detail.magnification;
      if (!preferences.enabled) hardReset();
    }
    syncAllUi();
    savePreferences();
  });

  settingsMagStrength?.addEventListener("input", () => {
    preferences.strength = Math.min(100, Math.max(20, Number(settingsMagStrength.value)));
    syncAllUi();
    savePreferences();
  });

  /* Also sync if legacy #evolutionDockScale is dragged */
  document.addEventListener("input", e => {
    if (e.target && e.target.id === "evolutionDockScale") {
      const px = Math.round(54 * (Number(e.target.value || 100) / 100));
      applyIconSizeCss(px);
      syncAllUi();
      savePreferences();
    }
  });

  panel.querySelector(".dock-settings-close")?.addEventListener("click", closePanel);
  panel.querySelector("#dockResyncTaskbarBtn")?.addEventListener("click", () => {
    closePanel();
    window.WippixWindowsSync?.resyncAll?.();
  });

  document.addEventListener("pointerdown", event => {
    if (panel.hidden) return;
    if (!panel.contains(event.target) && !dock.contains(event.target)) closePanel();
  });

  document.addEventListener("keydown", event => {
    if (event.key === "Escape" && !panel.hidden) closePanel();
  });

  window.addEventListener("blur", hardReset);
  document.addEventListener("visibilitychange", () => {
    if (document.hidden) hardReset();
  });
})();

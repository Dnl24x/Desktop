/* Dock cursor magnification and right-click customisation panel. */
(() => {
  const dock = document.querySelector(".desktop-shell .dock");
  const dockArea = dock?.closest(".dock-area");
  if (!dock || !dockArea) return;

  const icons = () => Array.from(dock.querySelectorAll(".dock-app"));
  if (!icons().length) return;

  const STORAGE_KEY = "desktop.dock.preferences.v1";
  const DEFAULTS = { enabled: true, strength: 60, range: 150 };
  const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)");
  const coarsePointer = window.matchMedia("(hover: none), (pointer: coarse)");
  let preferences = { ...DEFAULTS };
  let pointerX = null;
  let frameId = 0;

  try {
    const saved = JSON.parse(localStorage.getItem(STORAGE_KEY) || "null");
    if (saved && typeof saved === "object") {
      preferences.enabled = saved.enabled !== false;
      preferences.strength = Number.isFinite(Number(saved.strength))
        ? Math.min(90, Math.max(10, Number(saved.strength)))
        : DEFAULTS.strength;
      preferences.range = Number.isFinite(Number(saved.range))
        ? Math.min(220, Math.max(80, Number(saved.range)))
        : DEFAULTS.range;
    }
  } catch {
    preferences = { ...DEFAULTS };
  }

  const panel = document.createElement("section");
  panel.className = "dock-settings-panel";
  panel.id = "dockSettingsPanel";
  panel.hidden = true;
  panel.setAttribute("role", "dialog");
  panel.setAttribute("aria-label", "Dock settings");
  panel.innerHTML = `
    <div class="dock-settings-heading">
      <strong>Dock magnification</strong>
      <button class="dock-settings-close" type="button" aria-label="Close dock settings">×</button>
    </div>
    <label class="dock-settings-toggle-row">
      <span>Enable magnification</span>
      <input id="dockMagnificationEnabled" type="checkbox">
    </label>
    <label class="dock-settings-control" id="dockMagnificationSizeControl">
      <span class="dock-settings-label">
        <span>Magnification size</span>
        <output id="dockMagnificationSizeValue">1.6×</output>
      </span>
      <input id="dockMagnificationSize" type="range" min="10" max="90" step="5">
    </label>
    <label class="dock-settings-control" id="dockMagnificationRangeControl">
      <span class="dock-settings-label">
        <span>Effect range</span>
        <output id="dockMagnificationRangeValue">152 px</output>
      </span>
      <input id="dockMagnificationRange" type="range" min="80" max="220" step="10">
    </label>
    <button type="button" id="dockResyncTaskbarBtn" class="wippix-win11-sync-btn" style="width:100%;margin-top:6px;">Re-sync Windows 11 Taskbar</button>
    <p class="dock-settings-hint">Right-click the dock again or press Escape to close</p>
  `;
  dockArea.appendChild(panel);

  const enabledInput = panel.querySelector("#dockMagnificationEnabled");
  const sizeInput = panel.querySelector("#dockMagnificationSize");
  const rangeInput = panel.querySelector("#dockMagnificationRange");
  const sizeOutput = panel.querySelector("#dockMagnificationSizeValue");
  const rangeOutput = panel.querySelector("#dockMagnificationRangeValue");
  const sizeControl = panel.querySelector("#dockMagnificationSizeControl");
  const rangeControl = panel.querySelector("#dockMagnificationRangeControl");

  dock.setAttribute("aria-haspopup", "dialog");
  dock.setAttribute("aria-controls", panel.id);
  dock.setAttribute("aria-expanded", "false");
  dock.setAttribute("title", "Right-click for dock settings");

  const savePreferences = () => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(preferences));
    } catch {
      // Preferences still work for this session if storage is unavailable.
    }
  };

  const updatePanel = () => {
    enabledInput.checked = preferences.enabled;
    sizeInput.value = String(preferences.strength);
    rangeInput.value = String(preferences.range);
    sizeOutput.value = (1 + preferences.strength / 100).toFixed(2).replace(/0$/, "") + "×";
    sizeOutput.textContent = sizeOutput.value;
    rangeOutput.value = preferences.range + " px";
    rangeOutput.textContent = rangeOutput.value;
    sizeControl.setAttribute("aria-disabled", String(!preferences.enabled));
    rangeControl.setAttribute("aria-disabled", String(!preferences.enabled));
    sizeInput.disabled = !preferences.enabled;
    rangeInput.disabled = !preferences.enabled;
  };

  const clearMagnification = () => {
    for (const icon of icons()) {
      icon.style.setProperty("--dock-scale", "1");
      icon.style.setProperty("--dock-lift", "0px");
      icon.style.zIndex = "";
    }
  };

  const reset = () => {
    if (frameId) {
      window.cancelAnimationFrame(frameId);
      frameId = 0;
    }
    pointerX = null;
    clearMagnification();
  };

  const closePanel = () => {
    panel.classList.remove("is-open");
    dock.setAttribute("aria-expanded", "false");
    panel.hidden = true;
  };

  const openPanel = () => {
    reset();
    panel.hidden = false;
    updatePanel();
    requestAnimationFrame(() => panel.classList.add("is-open"));
    dock.setAttribute("aria-expanded", "true");
  };

  const togglePanel = () => {
    if (!panel.hidden && panel.classList.contains("is-open")) closePanel();
    else openPanel();
  };

  const render = () => {
    frameId = 0;
    if (
      pointerX === null ||
      !preferences.enabled ||
      reducedMotion.matches ||
      coarsePointer.matches ||
      document.body.classList.contains("reduce-motion") ||
      !panel.hidden
    ) {
      reset();
      return;
    }

    const radius = preferences.range;
    const maximumScale = 1 + preferences.strength / 100;

    icons().forEach(icon => {
      // getBoundingClientRect's centre is unchanged by centre-origin scaling.
      const rect = icon.getBoundingClientRect();
      const centreX = rect.left + rect.width / 2;
      const distance = Math.abs(pointerX - centreX);
      const proximity = Math.max(0, 1 - distance / radius);
      const eased = proximity * proximity * (3 - 2 * proximity);
      const scale = 1 + (maximumScale - 1) * eased;
      const lift = 18 * eased;

      icon.style.setProperty("--dock-scale", scale.toFixed(3));
      icon.style.setProperty("--dock-lift", (-lift).toFixed(1) + "px");
      icon.style.zIndex = String(20 + Math.round(eased * 20));
    });
  };

  dock.addEventListener("pointermove", event => {
    if (
      event.pointerType !== "mouse" ||
      !preferences.enabled ||
      reducedMotion.matches ||
      coarsePointer.matches ||
      document.body.classList.contains("reduce-motion") ||
      !panel.hidden
    ) {
      reset();
      return;
    }

    pointerX = event.clientX;
    if (!frameId) frameId = window.requestAnimationFrame(render);
  }, { passive: true });

  dock.addEventListener("pointerleave", reset, { passive: true });
  dock.addEventListener("pointercancel", reset, { passive: true });
  dock.addEventListener("contextmenu", event => {
    event.preventDefault();
    event.stopPropagation();
    togglePanel();
  });

  enabledInput.addEventListener("change", () => {
    preferences.enabled = enabledInput.checked;
    updatePanel();
    savePreferences();
    reset();
  });

  sizeInput.addEventListener("input", () => {
    preferences.strength = Number(sizeInput.value);
    updatePanel();
    savePreferences();
  });

  rangeInput.addEventListener("input", () => {
    preferences.range = Number(rangeInput.value);
    updatePanel();
    savePreferences();
  });

  panel.querySelector(".dock-settings-close").addEventListener("click", closePanel);
  panel.querySelector("#dockResyncTaskbarBtn")?.addEventListener("click", () => {
    closePanel();
    window.WippixWindowsSync?.resyncAll?.();
  });

  document.addEventListener("pointerdown", event => {
    if (panel.hidden) return;
    if (!panel.contains(event.target) && !dock.contains(event.target)) closePanel();
  });

  document.addEventListener("contextmenu", event => {
    if (!dock.contains(event.target) && !panel.contains(event.target)) closePanel();
  });

  document.addEventListener("keydown", event => {
    if (event.key === "Escape" && !panel.hidden) closePanel();
  });

  window.addEventListener("blur", reset);
  document.addEventListener("visibilitychange", () => {
    if (document.hidden) reset();
  });

  updatePanel();
})();

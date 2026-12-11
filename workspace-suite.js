(() => {
  "use strict";
  const $ = (selector, root = document) => root.querySelector(selector);
  const KEY = "desktop.workspace-suite.v1";
  let prefs = {};
  try { prefs = JSON.parse(localStorage.getItem(KEY) || "{}") || {}; } catch {}
  const save = () => { try { localStorage.setItem(KEY, JSON.stringify(prefs)); } catch {} };
  const toast = message => window.dispatchEvent(new CustomEvent("wippix:toast", { detail: { message } }));

  function addControlTiles() {
    const grid = $(".control-tiles");
    if (!grid || $("#controlAppearanceToggle")) return;
    const appearance = document.createElement("button");
    appearance.className = "control-tile";
    appearance.id = "controlAppearanceToggle";
    appearance.type = "button";
    appearance.innerHTML = '<span>◐</span><strong>Appearance</strong><small>Light / dark</small>';
    const focus = document.createElement("button");
    focus.className = "control-tile";
    focus.id = "controlFocusToggle";
    focus.type = "button";
    focus.innerHTML = '<span>◉</span><strong>Focus</strong><small>Off</small>';
    grid.append(appearance, focus);
    const applyAppearance = () => {
      document.body.classList.toggle("wippix-dark-mode", prefs.darkMode === true);
      appearance.classList.toggle("active", prefs.darkMode === true);
      appearance.setAttribute("aria-pressed", String(prefs.darkMode === true));
      appearance.querySelector("small").textContent = prefs.darkMode ? "Dark mode" : "Light mode";
    };
    const applyFocus = () => {
      document.body.classList.toggle("wippix-focus-mode", prefs.focusMode === true);
      focus.classList.toggle("active", prefs.focusMode === true);
      focus.setAttribute("aria-pressed", String(prefs.focusMode === true));
      focus.querySelector("small").textContent = prefs.focusMode ? "On · quiet mode" : "Off";
    };
    appearance.addEventListener("click", () => { prefs.darkMode = !prefs.darkMode; save(); applyAppearance(); });
    focus.addEventListener("click", () => { prefs.focusMode = !prefs.focusMode; save(); applyFocus(); toast(prefs.focusMode ? "Focus mode enabled." : "Focus mode disabled."); });
    applyAppearance(); applyFocus();
  }

  function addNotificationCentre() {
    const cluster = $(".top-right-cluster");
    if (!cluster || $("#notificationCentreButton")) return;
    const button = document.createElement("button");
    button.id = "notificationCentreButton";
    button.type = "button";
    button.className = "top-island notification-centre-trigger glass-panel liquid-surface";
    button.setAttribute("aria-label", "Open notification centre");
    button.setAttribute("aria-expanded", "false");
    button.innerHTML = '<span aria-hidden="true"><svg viewBox="0 0 24 24"><path d="M18 9a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4"/></svg></span><i></i>';
    cluster.insertBefore(button, $("#controlCentreButton"));
    const panel = document.createElement("section");
    panel.id = "notificationCentrePanel";
    panel.className = "notification-centre-panel glass-panel";
    panel.hidden = true;
    panel.innerHTML = '<header><div><span class="eyebrow">WIPPIX DESKTOP</span><h2>Notifications</h2></div><button type="button" data-notification-clear>Clear all</button></header><div class="notification-centre-list"><p class="notification-centre-empty">You’re all caught up.</p></div>';
    document.body.appendChild(panel);
    const list = $(".notification-centre-list", panel);
    let history = [];
    try { history = JSON.parse(localStorage.getItem("desktop.notifications.v1") || "[]"); } catch {}
    function renderCard(item, isNew = false) {
      const empty = $(".notification-centre-empty", list); empty?.remove();
      const card = document.createElement("article"); card.className = "notification-centre-item";
      const icon = document.createElement("span"); icon.textContent = "✦";
      const body = document.createElement("div");
      const strong = document.createElement("strong"); strong.textContent = item.title || "Wippix";
      const text = document.createElement("p"); text.textContent = item.message || "";
      const time = document.createElement("small"); time.textContent = isNew ? "Just now" : new Date(item.time).toLocaleString();
      body.append(strong, text, time); card.append(icon, body); list.prepend(card);
    }
    history.slice(0, 30).reverse().forEach(item => renderCard(item));
    if (history.length) button.classList.add("has-notifications");
    function add(message, title = "Wippix") {
      const item = { message: String(message), title, time: new Date() };
      history.unshift({ message: item.message, title, time: item.time.toISOString() });
      history.splice(30);
      try { localStorage.setItem("desktop.notifications.v1", JSON.stringify(history)); } catch {}
      renderCard(item, true);
      button.classList.add("has-notifications");
    }
    button.addEventListener("click", event => {
      event.stopPropagation();
      panel.hidden = !panel.hidden;
      button.setAttribute("aria-expanded", String(!panel.hidden));
      if (!panel.hidden) button.classList.remove("has-notifications");
    });
    panel.addEventListener("click", event => {
      if (event.target.closest("[data-notification-clear]")) {
        list.innerHTML = '<p class="notification-centre-empty">You’re all caught up.</p>';
        history = [];
        localStorage.removeItem("desktop.notifications.v1");
        button.classList.remove("has-notifications");
      }
    });
    document.addEventListener("pointerdown", event => {
      if (!panel.hidden && !panel.contains(event.target) && !button.contains(event.target)) {
        panel.hidden = true; button.setAttribute("aria-expanded", "false");
      }
    });
    window.addEventListener("wippix:toast", event => {
      if (event.detail?.message) add(event.detail.message);
    });
    window.WippixNotifications = { add };
  }

  function addWindowManagement() {
    const backdrop = $("#appWindowBackdrop"), win = $(".app-window"), header = $(".app-window-header");
    if (!backdrop || !win || !header) return;
    let switcher = null;
    const switcherApps = ["Files", "Browser", "Gallery", "Music", "Notes", "Settings"];
    let switcherIndex = 0;
    function visible() { return !backdrop.hidden && !win.classList.contains("is-minimized"); }
    let snapDrag = null;
    header.addEventListener("pointerdown", event => {
      if (event.button !== 0 || event.target.closest("button") || win.classList.contains("is-maximized")) return;
      snapDrag = { x: event.clientX, y: event.clientY, moved: false };
    });
    function snap(side) {
      if (!visible()) return;
      window.WippixSetWindowMaximized?.(false, { silent: true });
      win.classList.add("is-snapped");
      win.dataset.snap = side;
      win.style.removeProperty("--window-drag-x");
      win.style.removeProperty("--window-drag-y");
      win.style.setProperty("--window-snap", side);
    }
    header.addEventListener("pointermove", event => {
      if (!snapDrag || event.buttons !== 1) return;
      if (Math.hypot(event.clientX - snapDrag.x, event.clientY - snapDrag.y) > 5) snapDrag.moved = true;
      if (!snapDrag.moved) return;
      const edge = 18;
      if (event.clientX <= edge) win.dataset.snapPreview = "left";
      else if (event.clientX >= innerWidth - edge) win.dataset.snapPreview = "right";
      else if (event.clientY <= edge) win.dataset.snapPreview = "max";
      else delete win.dataset.snapPreview;
    });
    header.addEventListener("pointerup", event => {
      if (!snapDrag) return;
      const moved = snapDrag.moved;
      snapDrag = null;
      if (!moved) { delete win.dataset.snapPreview; return; }
      const edge = 18;
      if (event.clientX <= edge) snap("left");
      else if (event.clientX >= innerWidth - edge) snap("right");
      else if (event.clientY <= edge) {
        delete win.dataset.snapPreview;
        if (window.WippixSetWindowMaximized) window.WippixSetWindowMaximized(true);
        else { win.classList.remove("is-snapped"); delete win.dataset.snap; win.classList.add("is-maximized"); backdrop.classList.add("is-maximized"); }
      } else { delete win.dataset.snapPreview; }
    });
    header.addEventListener("pointercancel", () => { snapDrag = null; delete win.dataset.snapPreview; });
    header.addEventListener("dblclick", event => {
      if (event.target.closest("button")) return;
      const next = !win.classList.contains("is-maximized");
      if (window.WippixSetWindowMaximized) window.WippixSetWindowMaximized(next);
      else {
        const maximized = win.classList.toggle("is-maximized");
        backdrop.classList.toggle("is-maximized", maximized);
        win.classList.remove("is-snapped"); delete win.dataset.snap;
        if (!maximized) { win.style.removeProperty("--window-snap"); win.style.setProperty("--window-drag-x","0px"); win.style.setProperty("--window-drag-y","0px"); }
      }
    });
    function cycleWindow(reverse = false) {
      if (!switcher) {
        switcher = document.createElement("div");
        switcher.className = "wippix-window-switcher";
        switcher.innerHTML = '<span>OPEN APPS</span><strong></strong><small>Release Ctrl + Alt to open · Esc to cancel</small>';
        document.body.appendChild(switcher);
        const activeName = $("#appWindowTitle")?.textContent;
        const activeIndex = switcherApps.indexOf(activeName);
        switcherIndex = activeIndex >= 0 ? activeIndex : 0;
      }
      switcherIndex = (switcherIndex + (reverse ? -1 : 1) + switcherApps.length) % switcherApps.length;
      $("strong", switcher).textContent = switcherApps[switcherIndex];
      switcher.hidden = false;
      requestAnimationFrame(() => switcher.classList.add("is-visible"));
    }
    function launchSelectedApp() {
      if (!switcher || switcher.hidden) return;
      const selected = switcherApps[switcherIndex];
      switcher.classList.remove("is-visible");
      window.setTimeout(() => { if (switcher) switcher.hidden = true; }, 180);
      if (selected === "Settings") { $("#openSettings")?.click(); return; }
      const launcher = document.querySelector('[data-open="' + selected + '"]');
      if (launcher) launcher.click();
      else {
        $("#startMenuButton")?.click();
        window.setTimeout(() => document.querySelector('.start-menu [data-start-app="' + selected + '"]')?.click(), 100);
      }
    }
    document.addEventListener("keyup", event => {
      if (!event.altKey && !event.ctrlKey) launchSelectedApp();
    });
    document.addEventListener("keydown", event => {
      const typing = event.target.closest("input, textarea, select, [contenteditable=\"true\"]");
      if (!typing && document.hasFocus() && document.visibilityState === "visible" &&
          event.ctrlKey && event.altKey && !event.shiftKey && event.key.toLowerCase() === "w") {
        event.preventDefault(); cycleWindow(false);
      }
      if (event.key === "Escape" && switcher) {
        switcher.classList.remove("is-visible");
        window.setTimeout(() => { if (switcher) switcher.hidden = true; }, 180);
      }
      if (event.metaKey || event.ctrlKey) return;
      if (event.altKey && event.key === "ArrowLeft") { event.preventDefault(); snap("left"); }
      if (event.altKey && event.key === "ArrowRight") { event.preventDefault(); snap("right"); }
      if (event.altKey && event.key === "ArrowUp") {
        event.preventDefault();
        if (window.WippixSetWindowMaximized) window.WippixSetWindowMaximized(true);
        else { win.classList.remove("is-snapped"); delete win.dataset.snap; win.classList.add("is-maximized"); backdrop.classList.add("is-maximized"); }
      }
    });
    const observer = new MutationObserver(() => {
      if (backdrop.hidden) { win.classList.remove("is-snapped"); delete win.dataset.snap; delete win.dataset.snapPreview; win.style.removeProperty("--window-snap"); }
    });
    observer.observe(backdrop, { attributes: true, attributeFilter: ["hidden"] });
  }

  function enhanceSettings() {
    const modal = $(".settings-modal");
    if (!modal || $("#settingsQuickSearch")) return;
    const header = $(".settings-header", modal);
    const search = document.createElement("input");
    search.id = "settingsQuickSearch";
    search.type = "search";
    search.placeholder = "Search settings…";
    search.setAttribute("aria-label", "Search settings");
    header.insertAdjacentElement("afterend", search);
    const rows = [...modal.querySelectorAll(".setting-row, .settings-subheading, .lock-settings-group, .settings-credits, .settings-note")];
    search.addEventListener("input", () => {
      const query = search.value.trim().toLowerCase();
      rows.forEach(row => {
        const text = row.textContent.toLowerCase();
        row.hidden = Boolean(query) && !text.includes(query);
      });
    });
    const sections = [...modal.querySelectorAll(".settings-subheading, .lock-settings-group")];
    sections.forEach(section => section.classList.add("settings-section-card"));
    const widgetRow = document.createElement("label");
    widgetRow.className = "setting-row";
    const widgetCopy = document.createElement("span");
    const widgetTitle = document.createElement("strong"); widgetTitle.textContent = "Widget glass opacity";
    const widgetDescription = document.createElement("small"); widgetDescription.textContent = "Adjust the clarity of desktop widget cards";
    widgetCopy.append(widgetTitle, widgetDescription);
    const widgetRange = document.createElement("input"); widgetRange.type = "range"; widgetRange.min = "35"; widgetRange.max = "100"; widgetRange.value = String(Math.round(Number(prefs.widgetOpacity ?? 0.78) * 100));
    widgetRange.setAttribute("aria-label", "Widget glass opacity");
    widgetRow.append(widgetCopy, widgetRange);
    $(".settings-credits", modal)?.insertAdjacentElement("beforebegin", widgetRow);
    const applyOpacity = () => document.documentElement.style.setProperty("--widget-opacity", String(Number(widgetRange.value) / 100));
    applyOpacity();
    widgetRange.addEventListener("input", () => { prefs.widgetOpacity = Number(widgetRange.value) / 100; save(); applyOpacity(); });
    const updateHeading = document.createElement("div");
    updateHeading.className = "settings-subheading";
    updateHeading.innerHTML = '<span class="eyebrow">SYSTEM & UPDATES</span>';
    const updateCard = document.createElement("div");
    updateCard.className = "wippix-update-settings-card";
    const updateInfo = document.createElement("div");
    const updateName = document.createElement("strong"); updateName.textContent = "Wippix Desktop · " + (window.WippixUpdates?.installedVersion || "0.1.0");
    const updateMeta = document.createElement("small"); updateMeta.textContent = "Stable channel · Release feed ready for the future Windows skin";
    updateInfo.append(updateName, updateMeta);
    const updateActions = document.createElement("div");
    updateActions.className = "wippix-update-settings-actions";
    const checkButton = document.createElement("button"); checkButton.type = "button"; checkButton.textContent = "Check for updates"; checkButton.id = "settingsCheckUpdates";
    const catalogButton = document.createElement("button"); catalogButton.type = "button"; catalogButton.textContent = "What’s new"; catalogButton.id = "settingsOpenCatalogue";
    updateActions.append(checkButton, catalogButton);
    updateCard.append(updateInfo, updateActions);
    const autoRow = document.createElement("label"); autoRow.className = "setting-row";
    const autoCopy = document.createElement("span");
    const autoTitle = document.createElement("strong"); autoTitle.textContent = "Automatically check for updates";
    const autoDescription = document.createElement("small"); autoDescription.textContent = "Checks the Wippix release feed when the desktop starts";
    autoCopy.append(autoTitle, autoDescription);
    const autoToggle = document.createElement("input"); autoToggle.type = "checkbox"; autoToggle.checked = localStorage.getItem("desktop.updates.auto-check") !== "off"; autoToggle.id = "settingsAutoUpdateCheck";
    autoRow.append(autoCopy, autoToggle);
    const credits = $(".settings-credits", modal);
    credits?.insertAdjacentElement("beforebegin", autoRow);
    autoRow.insertAdjacentElement("beforebegin", updateCard);
    updateCard.insertAdjacentElement("beforebegin", updateHeading);
    checkButton.addEventListener("click", async () => { await window.WippixUpdates?.check(); toast("Update check complete."); });
    catalogButton.addEventListener("click", () => window.WippixUpdates?.openCatalogue());
    autoToggle.addEventListener("change", () => { localStorage.setItem("desktop.updates.auto-check", autoToggle.checked ? "on" : "off"); toast(autoToggle.checked ? "Automatic update checks enabled." : "Automatic update checks paused."); });
  }

  function init() {
    addControlTiles();
    addNotificationCentre();
    addWindowManagement();
    enhanceSettings();
  }
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", init, { once: true });
  else init();
})();
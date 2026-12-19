/* Wippix 0.4.0 — Experience Overhaul */
(() => {
  "use strict";
  const $ = (s, r=document) => r.querySelector(s);
  const KEY_TEXT = "wippix.desktop-text.v1";
  const KEY_LOCK = "desktop.lock-screen.v1";
  const safe = value => String(value ?? "").replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
  const read = key => { try { return JSON.parse(localStorage.getItem(key) || "{}") || {}; } catch { return {}; } };
  const write = (key, value) => { try { localStorage.setItem(key, JSON.stringify(value)); } catch { window.dispatchEvent(new CustomEvent("wippix:toast",{detail:{message:"Could not save these settings in this browser."}})); } };
  const toast = message => window.dispatchEvent(new CustomEvent("wippix:toast",{detail:{message}}));

  function settingRow(title, help, control) {
    return '<label class="setting-row"><span><strong>'+title+'</strong><small>'+help+'</small></span>'+control+'</label>';
  }
  function addDesktopTextSettings(panel) {
    const section = document.createElement("section");
    section.className = "experience-settings-card desktop-text-settings";
    section.innerHTML = '<div class="experience-card-heading"><div><span class="eyebrow">YOUR DESKTOP</span><h3>Desktop text</h3><p>Hide the welcome message or put your own words on the wallpaper.</p></div></div>' +
      settingRow("Show welcome text","Display the default Wippix welcome block.",'<input id="desktopWelcomeVisible" type="checkbox">') +
      settingRow("Use custom text","Replace the default welcome with your own text.",'<input id="desktopCustomTextEnabled" type="checkbox">') +
      '<label class="setting-row experience-stacked"><span><strong>Main text</strong><small>Up to 100 characters</small></span><input id="desktopCustomText" type="text" maxlength="100" placeholder="Make this space yours"></label>' +
      '<label class="setting-row experience-stacked"><span><strong>Second line</strong><small>Optional supporting text</small></span><input id="desktopCustomSubtitle" type="text" maxlength="140" placeholder="A little line underneath"></label>' +
      settingRow("Text font","Choose the desktop typography.",'<select id="desktopTextFont"><option value="Manrope">Manrope</option><option value="system">System</option><option value="serif">Serif</option><option value="rounded">Rounded</option></select>') +
      settingRow("Text size","Scale your custom desktop text.",'<input id="desktopTextSize" type="range" min="28" max="112" step="2" value="64">') +
      settingRow("Text colour","Choose a readable colour for your wallpaper.",'<input id="desktopTextColor" type="color" value="#ffffff">') +
      settingRow("Text alignment","Choose where your text sits.",'<select id="desktopTextAlign"><option value="center">Centre</option><option value="left">Left</option><option value="right">Right</option></select>') +
      settingRow("Vertical position","Move the text up or down.",'<input id="desktopTextPosition" type="range" min="8" max="62" value="23">') +
      '<p class="settings-note">Your text is saved on this device and stays in place when you reopen Wippix.</p>';
    panel.append(section);
    const welcome = $(".welcome-block");
    if (!welcome) return;
    let custom = $(".wippix-desktop-custom-text", welcome);
    if (!custom) {
      custom = document.createElement("div");
      custom.className = "wippix-desktop-custom-text";
      custom.innerHTML = '<h1></h1><p></p>';
      welcome.append(custom);
    }
    const defaults = $(".welcome-block > :not(.wippix-desktop-custom-text)", welcome);
    const apply = () => {
      const p = read(KEY_TEXT);
      const showDefault = p.showDefault !== false;
      const enabled = p.enabled === true;
      welcome.classList.toggle("desktop-text-hidden", !showDefault && !enabled);
      welcome.classList.toggle("desktop-text-custom-active", enabled);
      welcome.classList.toggle("desktop-text-default-hidden", enabled || !showDefault);
      $(".wippix-desktop-custom-text h1", welcome).textContent = p.title || "";
      $(".wippix-desktop-custom-text p", welcome).textContent = p.subtitle || "";
      const font = ({Manrope:'Manrope,"DM Sans",sans-serif',system:'system-ui,sans-serif',serif:'Georgia,serif',rounded:'"Arial Rounded MT Bold",system-ui,sans-serif'})[p.font] || 'Manrope,"DM Sans",sans-serif';
      welcome.style.setProperty("--desktop-text-font", font);
      welcome.style.setProperty("--desktop-text-size", Math.max(28,Math.min(112,Number(p.size)||64))+"px");
      welcome.style.setProperty("--desktop-text-color", p.color || "#ffffff");
      welcome.style.setProperty("--desktop-text-align", ["left","center","right"].includes(p.align)?p.align:"center");
      welcome.style.setProperty("--desktop-text-top", Math.max(8,Math.min(62,Number(p.top)||23))+"%");
      welcome.dataset.textAlign = p.align || "center";
    };
    const ids = ["desktopWelcomeVisible","desktopCustomTextEnabled","desktopCustomText","desktopCustomSubtitle","desktopTextFont","desktopTextSize","desktopTextColor","desktopTextAlign","desktopTextPosition"];
    const controls = Object.fromEntries(ids.map(id => [id,$("#"+id)]));
    const sync = () => {
      const p = read(KEY_TEXT);
      controls.desktopWelcomeVisible.checked = p.showDefault !== false;
      controls.desktopCustomTextEnabled.checked = p.enabled === true;
      controls.desktopCustomText.value = p.title || "";
      controls.desktopCustomSubtitle.value = p.subtitle || "";
      controls.desktopTextFont.value = p.font || "Manrope";
      controls.desktopTextSize.value = String(p.size || 64);
      controls.desktopTextColor.value = p.color || "#ffffff";
      controls.desktopTextAlign.value = p.align || "center";
      controls.desktopTextPosition.value = String(p.top || 23);
      apply();
    };
    const save = () => {
      const p = {
        showDefault: controls.desktopWelcomeVisible.checked,
        enabled: controls.desktopCustomTextEnabled.checked,
        title: controls.desktopCustomText.value,
        subtitle: controls.desktopCustomSubtitle.value,
        font: controls.desktopTextFont.value,
        size: Number(controls.desktopTextSize.value),
        color: controls.desktopTextColor.value,
        align: controls.desktopTextAlign.value,
        top: Number(controls.desktopTextPosition.value)
      };
      write(KEY_TEXT,p); apply();
    };
    ids.forEach(id => { controls[id].addEventListener("input",save); controls[id].addEventListener("change",save); });
    sync();
  }

  function buildSettings() {
    const modal = $(".settings-modal");
    if (!modal) return false;
    if (modal.querySelector(".experience-settings-shell")) return true;
    const header = $(".settings-header", modal);
    if (!header) throw new Error("Settings header is missing; refusing to move controls.");

    // Unify Wippix Settings and Windows Settings inside one macOS 27-style sidebar.
    modal.querySelector(".preferences-tabs")?.remove();
    const generalPreferencesPane = modal.querySelector('.preferences-pane[data-preferences-pane="general"]');
    if (generalPreferencesPane) {
      [...generalPreferencesPane.children].forEach(node => modal.insertBefore(node, generalPreferencesPane));
      generalPreferencesPane.remove();
    }

    const original = [...modal.children].filter(node => node !== header);
    const shell = document.createElement("div");
    shell.className = "experience-settings-shell";
    const nav = document.createElement("nav");
    nav.className = "experience-settings-nav";
    nav.setAttribute("aria-label", "Settings categories");
    const content = document.createElement("div");
    content.className = "experience-settings-content";
    const categories = [
      ["appearance", "Appearance", "Glass, theme & sound"],
      ["desktop", "Desktop & Dock", "Wallpaper, icons & dock"],
      ["lock", "Lock Screen", "2nd-layer lock & clock"],
      ["system", "System & Devices", "Windows hardware & OS"],
      ["widgets", "Widgets & Control", "Tray, alerts & controls"],
      ["security", "Security & Privacy", "Defender & Windows privacy"],
      ["shortcuts", "Shortcuts", "Keyboard navigation"],
      ["about", "About Wippix", "v0.8.8 & updates"]
    ];
    const navMarks = ["◈","▦","◷","⚙","▧","⛨","⌘","✦"];
    const panels = {};
    const activate = id => {
      Object.entries(panels).forEach(([key, panel]) => { panel.hidden = key !== id; });
      nav.querySelectorAll("button").forEach(button => {
        button.setAttribute("aria-selected", button.dataset.settingsTab === id ? "true" : "false");
      });
      content.scrollTop = 0;
    };
    categories.forEach(([id, title, desc], index) => {
      const button = document.createElement("button");
      button.type = "button";
      button.className = "experience-settings-nav-item";
      button.dataset.settingsTab = id;
      button.setAttribute("aria-selected", index === 0 ? "true" : "false");
      button.innerHTML = '<span class="experience-settings-nav-mark">' + (navMarks[index] || "✦") + '</span><span><strong>' + title + '</strong><small>' + desc + '</small></span>';
      button.addEventListener("click", () => activate(id));
      nav.append(button);

      const panel = document.createElement("section");
      panel.className = "experience-settings-panel";
      panel.dataset.settingsPanel = id;
      panel.hidden = index !== 0;
      panel.innerHTML = '<div class="experience-panel-heading"><span class="eyebrow">SYSTEM SETTINGS</span><h3>' + title + '</h3><p>' + desc + '</p></div>';
      panels[id] = panel;
      content.append(panel);
    });

    const classify = node => {
      const prefPane = node.dataset?.preferencesPane;
      if (prefPane === "system" || prefPane === "devices" || prefPane === "windows") {
        node.classList.add("is-active");
        return "system";
      }
      if (prefPane === "personalization") {
        node.classList.add("is-active");
        return "desktop";
      }
      if (prefPane === "security") {
        node.classList.add("is-active");
        return "security";
      }
      if (prefPane === "shortcuts") {
        node.classList.add("is-active");
        return "shortcuts";
      }
      if (node.classList.contains("windows-settings-grid")) return "system";
      if (node.classList.contains("preferences-quick-tools")) return "desktop";
      const ids = [...node.querySelectorAll("[id]"), ...(node.id ? [node] : [])].map(el => el.id);
      if (ids.some(id => ["startupLockToggle","alwaysOnLockToggle","lockDepthToggle","lockWidgetsToggle","lockNotificationsToggle","lockWallpaperSelect","lockWallpaperUpload","lockGreetingInput","lockAccountInput","lockCredentialType","lockCustomizePanel"].includes(id)) || node.classList.contains("lock-settings-group")) return "lock";
      if (ids.some(id => ["desktopIconScale","dockScale","dockMagnificationToggle","dockMagnificationStrength","wallpaperSelect","desktopWallpaperUpload","clearDesktopWallpaper"].includes(id))) return "desktop";
      if (ids.some(id => ["glassSlider","motionToggle","liquidIconsToggle","soundEffectsToggle","soundEffectsVolume"].includes(id))) return "appearance";
      if (node.classList.contains("evolution-settings-section")) return "desktop";
      if (node.classList.contains("settings-credits") || node.classList.contains("settings-note")) return "about";
      if (node.classList.contains("settings-subheading")) {
        const text = (node.textContent || "").toUpperCase();
        if (text.includes("WINDOWS")) return "system";
        if (text.includes("LOCK")) return "lock";
        return "desktop";
      }
      return "appearance";
    };
    original.forEach(node => panels[classify(node)].append(node));

    // Attach the shell before creating controls: helpers query live DOM elements,
    // so building inside a detached fragment silently left Settings uninitialised.
    header.insertAdjacentElement("afterend", shell);
    shell.append(nav, content);

    const appearanceCard = document.createElement("section");
    appearanceCard.className = "experience-settings-card";
    appearanceCard.innerHTML =
      '<div class="experience-card-heading"><div><span class="eyebrow">PERSONALISE</span><h3>Colour & theme</h3><p>Choose the overall desktop appearance.</p></div></div>' +
      settingRow("Interface theme", "Switch between dark and light desktop styling.", '<select id="experienceTheme"><option value="dark">Dark</option><option value="light">Light</option></select>') +
      settingRow("Accent colour", "Set the highlight colour used by Wippix controls.", '<input id="experienceAccent" type="color" value="#a9d5ff">');
    panels.appearance.append(appearanceCard);
    const themeControl = $("#experienceTheme", appearanceCard);
    const accentControl = $("#experienceAccent", appearanceCard);
    const themePrefs = read("wippix.experience.appearance.v1");
    themeControl.value = themePrefs.theme === "light" || themePrefs.theme === "dark" ? themePrefs.theme : (document.body.classList.contains("theme-light") ? "light" : "dark");
    accentControl.value = /^#[0-9a-f]{6}$/i.test(themePrefs.accent || "") ? themePrefs.accent : "#a9d5ff";
    const applyTheme = () => {
      const prefs = { theme: themeControl.value, accent: accentControl.value };
      write("wippix.experience.appearance.v1", prefs);
      document.body.classList.toggle("theme-light", prefs.theme === "light");
      document.documentElement.style.setProperty("--wippix-accent", prefs.accent);
    };
    themeControl.addEventListener("change", applyTheme);
    accentControl.addEventListener("input", applyTheme);
    applyTheme();
    const appearanceNote = document.createElement("p");
    appearanceNote.className = "settings-note";
    appearanceNote.textContent = "Liquid Glass and motion preferences apply across the desktop interface.";
    panels.appearance.append(appearanceNote);

    addDesktopTextSettings(panels.desktop);

    const widgetCard = document.createElement("section");
    widgetCard.className = "experience-settings-card";
    widgetCard.innerHTML = '<div class="experience-card-heading"><div><span class="eyebrow">WIDGET STUDIO</span><h3>Your widget tray</h3><p>Add, remove, resize and arrange your desktop widgets. Changes are saved locally.</p></div></div><button type="button" class="experience-action-button" id="openWidgetManagerFromSettings">Manage widget library <span>↗</span></button>';
    panels.widgets.append(widgetCard);
    $("#openWidgetManagerFromSettings", widgetCard).addEventListener("click", () => $("#widgetStudioManage")?.click());

    const controlCard = document.createElement("section");
    controlCard.className = "experience-settings-card";
    controlCard.innerHTML = '<div class="experience-card-heading"><div><span class="eyebrow">QUICK CONTROLS</span><h3>Control Centre</h3><p>Brightness, sound, connectivity and quick system toggles live in Control Centre.</p></div></div><button type="button" class="experience-action-button" id="openControlCentreFromSettings">Open Control Centre <span>↗</span></button><div class="experience-settings-hint">Notification cards and lock-screen alerts can be managed from the Lock Screen section.</div>';
    panels.widgets.append(controlCard);
    $("#openControlCentreFromSettings", controlCard).addEventListener("click", () => $("#controlCentreButton")?.click());

    const lockCard = document.createElement("section");
    lockCard.className = "experience-settings-card";
    lockCard.innerHTML = '<div class="experience-card-heading"><div><span class="eyebrow">LOCK SCREEN STUDIO 2.0</span><h3>Advanced lock-screen design</h3><p>Customise the clock, its Liquid Glass material, typography and layout in the Lock Screen Studio.</p></div></div><button type="button" class="experience-action-button" id="openLockStudioFromSettings">Open Lock Screen Studio <span>↗</span></button>';
    panels.lock.append(lockCard);
    $("#openLockStudioFromSettings", lockCard).addEventListener("click", () => {
      const lock = $("#lockScreen");
      if (lock) {
        lock.classList.add("is-visible");
        lock.setAttribute("aria-hidden", "false");
        window.setTimeout(() => $("#lockQuickSettings")?.click(), 180);
      }
    });

    const lockPreviewCard = document.createElement("section");
    lockPreviewCard.className = "experience-settings-card lock-live-preview-card";
    lockPreviewCard.innerHTML =
      '<div class="experience-card-heading"><div><span class="eyebrow">LIVE PREVIEW</span><h3>Lock Screen Preview</h3><p>Changes to clock style, font, colour and greeting update live below.</p></div></div>' +
      '<div class="lock-live-preview" id="lockLivePreview">' +
        '<div class="lock-live-preview-date" id="lockPreviewDate">Saturday, Dec 12</div>' +
        '<div class="lock-live-preview-time" id="lockPreviewTime">10:30</div>' +
        '<div class="lock-live-preview-greeting" id="lockPreviewGreeting">Welcome back</div>' +
        '<div class="lock-live-preview-pill"><span class="lock-live-preview-avatar" id="lockPreviewAvatar">D</span><span id="lockPreviewAccount">Daniel</span></div>' +
      '</div>';
    panels.lock.prepend(lockPreviewCard);

    const updateLockLivePreview = () => {
      const preview = $("#lockLivePreview");
      if (!preview) return;
      const p = read(KEY_LOCK);
      const now = new Date();
      const timeOpts = { hour: "2-digit", minute: "2-digit", hour12: p.clockFormat === "12" };
      if (p.showSeconds === true) timeOpts.second = "2-digit";
      const timeEl = $("#lockPreviewTime");
      const dateEl = $("#lockPreviewDate");
      const greetEl = $("#lockPreviewGreeting");
      const accEl = $("#lockPreviewAccount");
      const avEl = $("#lockPreviewAvatar");
      if (timeEl) {
        const formatted = new Intl.DateTimeFormat(undefined, timeOpts).format(now);
        timeEl.textContent = formatted;
        timeEl.style.color = p.clockColor || "#ffffff";
        timeEl.style.fontWeight = String(p.clockWeight || 600);
        timeEl.style.opacity = String((Number(p.clockOpacity) || 100) / 100);
        timeEl.dataset.style = p.clockStyle || "glass";
      }
      if (dateEl) {
        dateEl.hidden = p.showClockDate === false;
        dateEl.textContent = new Intl.DateTimeFormat(undefined, { weekday: "long", month: "short", day: "numeric" }).format(now);
      }
      if (greetEl) {
        greetEl.hidden = p.showClockGreeting === false;
        greetEl.textContent = p.greeting || "Welcome back";
      }
      const accName = $("#lockAccountName")?.textContent || "User";
      if (accEl) accEl.textContent = accName;
      if (avEl) avEl.textContent = accName.slice(0, 1).toUpperCase();
      const bgImg = p.backgroundImage || window.getWippixDesktopWallpaperSnapshot?.() || "";
      if (bgImg) {
        preview.style.backgroundImage = `linear-gradient(180deg, rgba(6,12,24,.28), rgba(6,12,24,.48)), url('${bgImg}')`;
      }
    };
    window.WippixUpdateLockPreview = updateLockLivePreview;
    document.addEventListener("input", () => window.setTimeout(updateLockLivePreview, 0));
    document.addEventListener("change", () => window.setTimeout(updateLockLivePreview, 0));
    window.setTimeout(updateLockLivePreview, 300);

    const aboutCard = document.createElement("section");
    aboutCard.className = "experience-settings-card";
    const liveVersion = String(window.WIPPIX_VERSION || "0.8.8").replace(/^v/i, "");
    aboutCard.innerHTML = '<div class="experience-card-heading"><div><span class="eyebrow">WIPPIX DESKTOP</span><h3>About this build</h3><p>Unified Windows 10/11 desktop skin and Liquid Glass shell.</p></div></div><div class="experience-about-version"><strong>Wippix Desktop ' + liveVersion + '</strong><span>Liquid Glass &amp; Windows Sync</span></div><button type="button" class="experience-action-button" id="replaySetupWizardBtn">Replay Setup Wizard <span>↺</span></button><p class="experience-settings-hint">Created and developed by Dnl24x.</p>';
    panels.about.prepend(aboutCard);
    $("#replaySetupWizardBtn", aboutCard)?.addEventListener("click", () => {
      try {
        const s = JSON.parse(localStorage.getItem("desktop.setup.v1") || "{}") || {};
        s.complete = false;
        localStorage.setItem("desktop.setup.v1", JSON.stringify(s));
        sessionStorage.removeItem("wippix.booted");
      } catch {}
      window.location.reload();
    });

    modal.dataset.experienceBuilt = "true";
    activate("appearance");
    return true;
  }

  function addLockClockControls() {
    const section = $(".lock-clock-customize");
    if (!section || $("#lockClockFont")) return;
    const advanced = document.createElement("div");
    advanced.className = "lock-clock-advanced";
    advanced.innerHTML = '<strong>Clock design</strong>' +
      '<label><span><strong>Clock font</strong><small>Choose the time typography</small></span><select id="lockClockFont"><option value="system">SF Pro (macOS)</option><option value="rounded">SF Rounded</option><option value="Manrope">Manrope</option><option value="jakarta">Jakarta Geometric</option><option value="serif">Editorial Serif</option><option value="mono">Mono Precision</option><option value="condensed">Tall Condensed</option></select></label>' +
      '<label><span><strong>Font weight</strong><small>Control the thickness of the digits</small></span><select id="lockClockWeight"><option value="200">Ultralight</option><option value="300">Light</option><option value="400">Regular</option><option value="500">Medium</option><option value="600">Semibold</option><option value="700">Bold</option><option value="800">Heavy</option></select></label>' +
      '<label><span><strong>Letter spacing</strong><small>Fine-tune the time spacing</small></span><input id="lockClockSpacing" type="range" min="-12" max="8" value="-4"></label>' +
      '<div class="lock-clock-color-row"><div class="lock-clock-color-header"><span><strong>Clock colour</strong><small>Tint the glass and numerals</small></span><input id="lockClockColor" type="color" value="#ffffff" aria-label="Custom clock colour"></div><div class="lock-clock-swatches" role="group" aria-label="Preset clock colours"><button type="button" data-clock-color="#ffffff" style="--swatch:#ffffff" title="Crystal White"></button><button type="button" data-clock-color="#bfe6ff" style="--swatch:#bfe6ff" title="Ice Blue"></button><button type="button" data-clock-color="#b7f5de" style="--swatch:#b7f5de" title="Aurora Mint"></button><button type="button" data-clock-color="#d7c7ff" style="--swatch:#d7c7ff" title="Soft Lavender"></button><button type="button" data-clock-color="#ffd1b8" style="--swatch:#ffd1b8" title="Sunset Coral"></button><button type="button" data-clock-color="#ffe7a8" style="--swatch:#ffe7a8" title="Warm Gold"></button></div></div>' +
      '<label><span><strong>Clock opacity</strong><small>Adjust the time visibility</small></span><input id="lockClockOpacity" type="range" min="30" max="100" value="100"></label>' +
      '<label><span><strong>Clock alignment</strong><small>Align the clock block</small></span><select id="lockClockAlign"><option value="center">Centre</option><option value="left">Left</option><option value="right">Right</option></select></label>' +
      '<label><span><strong>Show seconds</strong><small>Display live seconds on the clock</small></span><input id="lockClockSecondsVisible" type="checkbox"></label>' +
      '<label><span><strong>Date format</strong><small>Choose how the date is written</small></span><select id="lockClockDateStyle"><option value="full">Full (Friday, Dec 4)</option><option value="compact">Compact (Fri, Dec 4)</option><option value="numeric">Numeric</option></select></label>' +
      '<label><span><strong>Show date</strong><small>Display the date above the time</small></span><input id="lockClockDateVisible" type="checkbox" checked></label>' +
      '<label><span><strong>Show greeting</strong><small>Display your greeting below the time</small></span><input id="lockClockGreetingVisible" type="checkbox" checked></label>' +
      '<div class="lock-clock-reset-row"><button type="button" id="resetLockClockStyle">Reset clock to Liquid Glass</button></div>';
    section.append(advanced);
    const ids = ["lockClockFont","lockClockWeight","lockClockSpacing","lockClockColor","lockClockOpacity","lockClockAlign","lockClockSecondsVisible","lockClockDateStyle","lockClockDateVisible","lockClockGreetingVisible"];
    const controls = Object.fromEntries(ids.map(id=>[id,$("#"+id)]));
    const fontMap = {
      system:'-apple-system,BlinkMacSystemFont,"SF Pro Display","Manrope",sans-serif',
      rounded:'"SF Pro Rounded","Outfit","Arial Rounded MT Bold",system-ui,sans-serif',
      Manrope:'Manrope,"DM Sans",sans-serif',
      jakarta:'"Plus Jakarta Sans","DM Sans",sans-serif',
      serif:'"Playfair Display",Georgia,serif',
      mono:'"JetBrains Mono",ui-monospace,monospace',
      condensed:'"Barlow Condensed","SF Pro Display",sans-serif'
    };
    const updateSwatches = color => {
      const normalized = String(color || "#ffffff").toLowerCase();
      advanced.querySelectorAll("[data-clock-color]").forEach(btn => {
        btn.classList.toggle("selected", btn.dataset.clockColor.toLowerCase() === normalized);
      });
    };
    const apply = () => {
      const p = read(KEY_LOCK);
      const sizeControl = $("#lockScreenClockSize");
      const styleControl = $("#lockScreenClockStyle");
      const greetingControl = $("#lockScreenGreetingInput");
      if (sizeControl) p.clockSize = Number(sizeControl.value);
      if (styleControl) p.clockStyle = styleControl.value;
      if (greetingControl) p.greeting = greetingControl.value.trim() || "Welcome back";
      const time = $("#lockTime"), block = $(".lock-clock-block"), date = $("#lockDate"), greeting = $("#lockGreeting");
      if (!time || !block) return;
      if (greeting) greeting.textContent = p.greeting || "Welcome back";
      const font = fontMap[p.clockFont] || fontMap.system;
      const style = p.clockStyle || "glass";
      $("#lockScreen").classList.toggle("wippix-lock-glass-clock",style==="glass"||style==="soft");
      $("#lockScreen").classList.toggle("wippix-lock-minimal-clock",style==="minimal");
      $("#lockScreen").style.setProperty("--wippix-clock-font",font);
      $("#lockScreen").style.setProperty("--lock-clock-scale",String(Math.max(.60,Math.min(1.85,(Number(p.clockSize)||100)/100))));
      $("#lockScreen").style.setProperty("--wippix-clock-weight",String(Math.max(200,Math.min(800,Number(p.clockWeight)||600))));
      $("#lockScreen").style.setProperty("--wippix-clock-spacing",(Number.isFinite(Number(p.clockSpacing))?Number(p.clockSpacing):-4)/100+"em");
      $("#lockScreen").style.setProperty("--wippix-clock-color",p.clockColor||"#ffffff");
      $("#lockScreen").style.setProperty("--wippix-clock-opacity",String(Math.max(30,Math.min(100,Number(p.clockOpacity)||100))/100));
      block.style.textAlign = ["left","center","right"].includes(p.clockAlign)?p.clockAlign:"center";
      if (date) date.hidden = p.showClockDate===false;
      if (greeting) greeting.hidden = p.showClockGreeting===false;
      updateSwatches(p.clockColor||"#ffffff");
      window.WippixLockScreen051?.apply();
    };
    const sync = () => {
      const p=read(KEY_LOCK);
      controls.lockClockFont.value=fontMap[p.clockFont]?p.clockFont:"system";
      const sizeControl=$("#lockScreenClockSize"); if(sizeControl){sizeControl.min="60";sizeControl.max="185";sizeControl.step="5";sizeControl.value=String(Math.max(60,Math.min(185,Number(p.clockSize)||100)));}
      const styleControl=$("#lockScreenClockStyle"); if(styleControl) styleControl.value=["glass","soft","classic","outline","minimal"].includes(p.clockStyle)?p.clockStyle:"glass";
      controls.lockClockWeight.value=String(p.clockWeight||600);
      controls.lockClockSpacing.value=String(Number.isFinite(Number(p.clockSpacing))?p.clockSpacing:-4);
      controls.lockClockColor.value=p.clockColor||"#ffffff";
      controls.lockClockOpacity.value=String(Math.max(30,Math.min(100,Number(p.clockOpacity)||100)));
      controls.lockClockAlign.value=["left","center","right"].includes(p.clockAlign)?p.clockAlign:"center";
      controls.lockClockSecondsVisible.checked=p.showSeconds===true;
      controls.lockClockDateStyle.value=["full","compact","numeric"].includes(p.dateStyle)?p.dateStyle:"full";
      controls.lockClockDateVisible.checked=p.showClockDate!==false;
      controls.lockClockGreetingVisible.checked=p.showClockGreeting!==false;
      updateSwatches(controls.lockClockColor.value);
      apply();
    };
    const save = () => {
      const p=read(KEY_LOCK);
      Object.assign(p,{
        clockFont:controls.lockClockFont.value,clockWeight:Number(controls.lockClockWeight.value),
        clockSpacing:Number(controls.lockClockSpacing.value),clockColor:controls.lockClockColor.value,
        clockOpacity:Number(controls.lockClockOpacity.value),clockAlign:controls.lockClockAlign.value,
        showSeconds:controls.lockClockSecondsVisible.checked,dateStyle:controls.lockClockDateStyle.value,
        showClockDate:controls.lockClockDateVisible.checked,showClockGreeting:controls.lockClockGreetingVisible.checked
      });
      write(KEY_LOCK,p); apply();
    };
    ids.forEach(id=>{controls[id].addEventListener("input",save);controls[id].addEventListener("change",save);});
    advanced.addEventListener("click",event=>{
      const swatch=event.target.closest("[data-clock-color]");
      if(swatch){controls.lockClockColor.value=swatch.dataset.clockColor;save();return;}
      if(event.target.id==="resetLockClockStyle"){
        const p=read(KEY_LOCK);
        Object.assign(p,{clockStyle:"glass",clockSize:100,clockFont:"system",clockWeight:600,clockSpacing:-4,clockColor:"#ffffff",clockOpacity:100,clockAlign:"center",showSeconds:false,dateStyle:"full",showClockDate:true,showClockGreeting:true});
        write(KEY_LOCK,p);
        const styleControl=$("#lockScreenClockStyle"); if(styleControl) styleControl.value="glass";
        const sizeControl=$("#lockScreenClockSize"); if(sizeControl) sizeControl.value="100";
        sync();
      }
    });
    const styleSelect=$("#lockScreenClockStyle");
    if(styleSelect){
      if(!styleSelect.querySelector('option[value="glass"]')){const glass=document.createElement("option");glass.value="glass";glass.textContent="Liquid Glass";styleSelect.append(glass);}
      if(!styleSelect.querySelector('option[value="minimal"]')){const minimal=document.createElement("option");minimal.value="minimal";minimal.textContent="Minimal";styleSelect.append(minimal);}
    }
    const size=$("#lockScreenClockSize");
    if(size){size.min="60";size.max="185";size.step="5";}
    const baseSave=event=>{
      apply();
      if(event?.target?.id==="lockScreenClockFormat"){
        const now=new Date();
        const clock=$("#lockTime");
        const p=read(KEY_LOCK);
        if(clock){
          const opts={hour:"2-digit",minute:"2-digit",hour12:event.target.value==="12"};
          if(p.showSeconds===true) opts.second="2-digit";
          const formatted=new Intl.DateTimeFormat(undefined,opts).format(now);
          if(clock.textContent!==formatted){clock.textContent=formatted;clock.dataset.time=formatted;}
        }
      }
    };
    ["lockScreenClockFormat","lockScreenClockSize","lockScreenClockStyle","lockScreenGreetingInput"].forEach(id=>{
      $("#"+id)?.addEventListener("input",baseSave);
      $("#"+id)?.addEventListener("change",baseSave);
    });
    $("#lockCustomizeDone")?.addEventListener("click",()=>window.setTimeout(apply,0));
    $("#lockQuickSettings")?.addEventListener("click",()=>window.setTimeout(sync,0));
    sync();
  }

  function improveWidgetTray() {
    const tray=$("#widgetTray"), sidebar=$("#widgetSidebar"), workspace=$("#workspace");
    if(!tray||!sidebar||!workspace)return;
    let dragDepth = 0;
    tray.addEventListener("dragenter",event=>{
      if(!event.dataTransfer?.types?.length) return;
      dragDepth++;
      sidebar.classList.add("widget-tray-drag-active");
    });
    tray.addEventListener("dragover",event=>{event.preventDefault();sidebar.classList.add("widget-tray-drag-active");});
    tray.addEventListener("dragleave",event=>{
      if(event.relatedTarget && tray.contains(event.relatedTarget)) return;
      dragDepth=Math.max(0,dragDepth-1);
      if(!dragDepth) sidebar.classList.remove("widget-tray-drag-active");
    });
    tray.addEventListener("drop",()=>{dragDepth=0;sidebar.classList.remove("widget-tray-drag-active");});
    tray.addEventListener("dragend",()=>{dragDepth=0;sidebar.classList.remove("widget-tray-drag-active");});
    tray.addEventListener("pointerenter",()=>sidebar.classList.add("widget-tray-hover"));
    tray.addEventListener("pointerleave",()=>sidebar.classList.remove("widget-tray-hover"));
    if (typeof ResizeObserver === "function") {
      const observer=new ResizeObserver(()=>{workspace.style.setProperty("--widget-trabounds",sidebar.getBoundingClientRect().width+"px");});
      observer.observe(sidebar);
    }
  }

  function init() {
    try { buildSettings(); }
    catch (error) { console.error("Wippix Settings could not be assembled.", error); }
    try { addLockClockControls(); }
    catch (error) { console.error("Wippix Lock Screen Studio controls could not be assembled.", error); }
    try { improveWidgetTray(); }
    catch (error) { console.error("Wippix Widget Tray refinement could not be initialised.", error); }
    document.body.classList.add("wippix-experience-overhaul");
  }
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", init, { once: true });
  else init();
  document.addEventListener("click", event => {
    if (event.target.closest("#openSettings, [data-comet-action='settings']")) {
      if (!document.querySelector(".experience-settings-shell")) {
        try { buildSettings(); }
        catch (error) { console.error("Wippix Settings retry failed.", error); }
      }
    }
  }, true);
})();
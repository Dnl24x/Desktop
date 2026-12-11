(() => {
  "use strict";
  const KEY = "desktop.setup.v1";
  const PHOTO_KEY = "desktop.wallpaper-photo.v1";
  const $ = (s, r = document) => r.querySelector(s);
  const $$ = (s, r = document) => [...r.querySelectorAll(s)];
  const wait = ms => new Promise(resolve => setTimeout(resolve, ms));
  const escapeHtml = value => String(value).replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
  const bridge = () => window.chrome?.webview?.hostObjects?.wippixSystem || null;

  let setup = null;
  try { setup = JSON.parse(localStorage.getItem(KEY) || "null"); } catch { localStorage.removeItem(KEY); }

  function applyPreferences(data) {
    document.body.classList.toggle("theme-light", data?.theme === "light");
    document.body.classList.toggle("midnight", data?.wallpaper === "midnight");
    const wallpaper = $("#wallpaperSelect");
    if (wallpaper && data?.wallpaper) {
      wallpaper.value = data.wallpaper === "windows" ? "custom" : data.wallpaper;
    }
    if (data?.customWallpaperDataUri) {
      try { localStorage.setItem(PHOTO_KEY, data.customWallpaperDataUri); } catch {}
      window.setDesktopWallpaperImage?.(data.customWallpaperDataUri);
    } else if (data?.wallpaper && data.wallpaper !== "custom" && data.wallpaper !== "windows") {
      window.dispatchEvent(new CustomEvent("comet:wallpaper", { detail: data.wallpaper }));
    }
  }
  applyPreferences(setup);

  function syncAccountName(name) {
    const clean = String(name || "").trim();
    if (!clean) return;
    const avatar = clean.slice(0, 1).toUpperCase();
    const accName = $("#lockAccountName");
    const accAvatar = $("#lockAvatar");
    const pinName = $("#lockPinName");
    const pinAvatar = $("#lockPinAvatar");
    if (accName) accName.textContent = clean;
    if (accAvatar) accAvatar.textContent = avatar;
    if (pinName) pinName.textContent = clean;
    if (pinAvatar) pinAvatar.textContent = avatar;
    try {
      const accounts = JSON.parse(localStorage.getItem("desktop.lock-accounts.v1") || "[]");
      if (Array.isArray(accounts) && !accounts.includes(clean)) {
        accounts.unshift(clean);
        localStorage.setItem("desktop.lock-accounts.v1", JSON.stringify(accounts.slice(0, 20)));
      }
      localStorage.setItem("desktop.lock-account.v1", clean);
    } catch {}
  }

  function playWippixDesktopEntrance(showBanner = false) {
    document.body.classList.remove("wippix-desktop-entering");
    void document.body.offsetWidth;
    document.body.classList.add("wippix-desktop-entering");
    window.setTimeout(() => document.body.classList.remove("wippix-desktop-entering"), 1250);

    if (!showBanner) return;
    document.querySelector(".wippix-welcome-banner")?.remove();
    const banner = document.createElement("div");
    banner.className = "wippix-welcome-banner";
    banner.setAttribute("role", "status");
    banner.innerHTML =
      '<span class="wippix-welcome-banner-mark" aria-hidden="true">✦</span>' +
      '<div><strong>Welcome to Wippix Desktop</strong><small>Beta 0.6.0' + (setup?.name ? " · " + escapeHtml(setup.name) : "") + '</small></div>';
    document.body.appendChild(banner);
    window.setTimeout(() => banner.classList.add("is-leaving"), 2200);
    window.setTimeout(() => banner.remove(), 2800);
  }
  window.playWippixDesktopEntrance = playWippixDesktopEntrance;

  const boot = document.createElement("div");
  boot.className = "comet-boot-screen";
  boot.setAttribute("aria-label", "Wippix Desktop startup");
  boot.innerHTML =
    '<div class="boot-brand">' +
      '<span class="boot-symbol" aria-hidden="true"><img src="Icon%20(1)-Photoroom.png" alt=""></span>' +
      '<span class="boot-title-stack"><span class="boot-wordmark">Wippix Desktop</span><span class="boot-beta-tag">Beta 0.6.0</span></span>' +
    '</div>' +
    '<div class="boot-credit"><span>Created by</span><strong>Dnl24x</strong></div>';
  document.body.appendChild(boot);

  const bootBrand = $(".boot-brand", boot);

  async function detectWindowsProfile() {
    const host = bridge();
    if (!host || typeof host.GetWindowsEnvironmentProfileJson !== "function") return null;
    try {
      return JSON.parse(await host.GetWindowsEnvironmentProfileJson()) || null;
    } catch {
      return null;
    }
  }

  async function fetchCurrentWindowsWallpaper() {
    const host = bridge();
    if (!host || typeof host.GetCurrentWindowsWallpaperDataUri !== "function") return "";
    try {
      return String(await host.GetCurrentWindowsWallpaperDataUri() || "");
    } catch {
      return "";
    }
  }

  runStartup();

  async function showWizard() {
    const [detected, windowsWallpaperUri] = await Promise.all([
      detectWindowsProfile(),
      fetchCurrentWindowsWallpaper()
    ]);

    const detectedName = detected?.userName ? String(detected.userName) : "";
    const detectedTheme = detected?.theme === "light" ? "light" : "dark";
    const hasWinBg = Boolean(windowsWallpaperUri);
    const detectedBadge = detected
      ? `${escapeHtml(detected.osName || "Windows")}${detected.displayVersion ? " " + escapeHtml(detected.displayVersion) : ""} · ${detected.screenWidth}×${detected.screenHeight}${detected.openAppsCount ? ` · ${detected.openAppsCount} open app${detected.openAppsCount === 1 ? "" : "s"}` : ""}`
      : "Wippix Beta 0.6.0 · Interactive Setup";

    let stepIndex = 0;
    let theme = detectedTheme;
    let wallpaperChoice = hasWinBg ? "windows" : "silver";
    let customPhotoUri = "";

    const wizard = document.createElement("section");
    wizard.className = "comet-onboarding";
    wizard.setAttribute("aria-label", "Wippix Beta 0.6.0 setup");
    wizard.innerHTML =
      '<div class="onboarding-card">' +
        '<div class="onboarding-brand"><span class="onboarding-mark">✦</span><span>Wippix Beta 0.6.0</span><span class="onboarding-detected-pill">' + detectedBadge + '</span></div>' +
        '<div class="onboarding-progress" aria-hidden="true"><span class="is-active"></span><span></span><span></span><span></span></div>' +

        '<div class="onboarding-step is-active" data-step="0">' +
          '<span class="onboarding-eyebrow">WIPPIX BETA 0.6.0</span>' +
          '<h1>Welcome' + (detectedName ? ", " + escapeHtml(detectedName) : "") + '.</h1>' +
          '<p>Your Windows desktop, reimagined with Liquid Glass. Open programs stay safe and will tuck right into your dock.</p>' +
          '<div class="onboarding-actions"><button class="onboarding-primary" id="step0Next" type="button">Get started <span>→</span></button></div>' +
        '</div>' +

        '<div class="onboarding-step" data-step="1" hidden>' +
          '<span class="onboarding-eyebrow">STEP 1 OF 3 · PROFILE &amp; LOOK</span>' +
          '<h1>Make it yours.</h1>' +
          '<p>We matched your Windows name and theme — change anything below.</p>' +
          '<label class="onboarding-field">Your name<input id="profileName" maxlength="24" autocomplete="nickname" placeholder="What should we call you?"></label>' +
          '<div class="onboarding-field"><span>Appearance</span><div class="theme-choices" role="group" aria-label="Appearance">' +
            '<button type="button" class="theme-choice' + (detectedTheme === "dark" ? " selected" : "") + '" data-theme-choice="dark" aria-pressed="' + (detectedTheme === "dark") + '"><span class="theme-preview theme-preview-dark"></span><strong>Dark</strong></button>' +
            '<button type="button" class="theme-choice' + (detectedTheme === "light" ? " selected" : "") + '" data-theme-choice="light" aria-pressed="' + (detectedTheme === "light") + '"><span class="theme-preview theme-preview-light"></span><strong>Light</strong></button>' +
          '</div></div>' +
          '<div class="onboarding-actions"><button class="onboarding-secondary" data-step-back type="button">Back</button><button class="onboarding-primary" data-step-next type="button">Continue <span>→</span></button></div>' +
        '</div>' +

        '<div class="onboarding-step" data-step="2" hidden>' +
          '<span class="onboarding-eyebrow">STEP 2 OF 3 · BACKGROUND</span>' +
          '<h1>Choose your backdrop.</h1>' +
          '<p>Keep your current Windows wallpaper or switch to a Wippix background. Your choice will also appear behind the Hello greeting.</p>' +
          '<div class="onboarding-bg-preview" id="setupBgPreview"></div>' +
          '<div class="onboarding-bg-grid" role="group" aria-label="Background choice">' +
            (hasWinBg ? '<button type="button" class="bg-choice selected" data-bg-choice="windows"><strong>Keep Windows</strong><small>Current desktop</small></button>' : '') +
            '<button type="button" class="bg-choice' + (!hasWinBg ? ' selected' : '') + '" data-bg-choice="silver"><strong>Silver Waves</strong><small>Liquid Glass</small></button>' +
            '<button type="button" class="bg-choice" data-bg-choice="midnight"><strong>Midnight</strong><small>Deep aurora</small></button>' +
            '<label class="bg-choice bg-choice-upload"><strong>Custom photo</strong><small>Pick image</small><input id="setupCustomBg" type="file" accept="image/*" hidden></label>' +
          '</div>' +
          '<div class="onboarding-actions"><button class="onboarding-secondary" data-step-back type="button">Back</button><button class="onboarding-primary" data-step-next type="button">Continue <span>→</span></button></div>' +
        '</div>' +

        '<div class="onboarding-step" data-step="3" hidden>' +
          '<span class="onboarding-eyebrow">STEP 3 OF 3 · LOCK SCREEN &amp; DOCK</span>' +
          '<h1>Final touches.</h1>' +
          '<p>Choose how Wippix integrates with your Windows lock screen and running programs.</p>' +
          '<label class="onboarding-lock-choice"><input id="setupMinimizeOpen" type="checkbox" checked><span><strong>Minimize open programs (never close)</strong><small>Tucks open apps cleanly into the dock without closing tabs or work.</small></span></label>' +
          '<label class="onboarding-lock-choice"><input id="setupSyncDock" type="checkbox" checked><span><strong>Auto-add open &amp; pinned apps to dock</strong><small>Shows your running and taskbar-pinned programs on the Wippix dock.</small></span></label>' +
          '<label class="onboarding-lock-choice"><input id="setupLockScreen" type="checkbox" checked><span><strong>Wippix Liquid Glass lock screen</strong><small>Show Wippix lock screen after setup and on startup.</small></span></label>' +
          '<label class="onboarding-lock-choice"><input id="setupAlwaysOnLock" type="checkbox" checked><span><strong>Always on (2nd layer after Windows lock)</strong><small>Also show Wippix lock screen right after unlocking Windows 10/11.</small></span></label>' +
          '<p class="onboarding-error" id="setupError" role="alert"></p>' +
          '<div class="onboarding-actions"><button class="onboarding-secondary" data-step-back type="button">Back</button><button class="onboarding-primary" id="finishSetup" type="button">Finish setup <span>→</span></button></div>' +
        '</div>' +
      '</div>';
    document.body.appendChild(wizard);

    const steps = $$(".onboarding-step", wizard);
    const dots = $$(".onboarding-progress span", wizard);
    const nameInput = $("#profileName", wizard);
    const bgPreview = $("#setupBgPreview", wizard);
    if (nameInput && detectedName) nameInput.value = detectedName;

    const updateBgPreview = () => {
      if (!bgPreview) return;
      bgPreview.className = "onboarding-bg-preview";
      bgPreview.style.backgroundImage = "";
      if (wallpaperChoice === "windows" && windowsWallpaperUri) {
        bgPreview.style.backgroundImage = `url('${windowsWallpaperUri}')`;
      } else if (wallpaperChoice === "custom" && customPhotoUri) {
        bgPreview.style.backgroundImage = `url('${customPhotoUri}')`;
      } else if (wallpaperChoice === "midnight") {
        bgPreview.classList.add("preview-midnight");
      } else {
        bgPreview.classList.add("preview-silver");
      }
    };
    updateBgPreview();

    const goToStep = next => {
      stepIndex = Math.max(0, Math.min(steps.length - 1, next));
      steps.forEach((step, idx) => {
        const active = idx === stepIndex;
        step.hidden = !active;
        step.classList.toggle("is-active", active);
      });
      dots.forEach((dot, idx) => dot.classList.toggle("is-active", idx <= stepIndex));
      if (stepIndex === 1) nameInput?.focus();
    };

    $("#step0Next", wizard).addEventListener("click", () => { window.playWippixSound?.("pop"); goToStep(1); });
    $$("[data-step-next]", wizard).forEach(btn => btn.addEventListener("click", () => { window.playWippixSound?.("pop"); goToStep(stepIndex + 1); }));
    $$("[data-step-back]", wizard).forEach(btn => btn.addEventListener("click", () => { window.playWippixSound?.("click"); goToStep(stepIndex - 1); }));

    $$("[data-theme-choice]", wizard).forEach(button => button.addEventListener("click", () => {
      theme = button.dataset.themeChoice;
      $$("[data-theme-choice]", wizard).forEach(choice => {
        const selected = choice === button;
        choice.classList.toggle("selected", selected);
        choice.setAttribute("aria-pressed", String(selected));
      });
    }));

    $$("[data-bg-choice]", wizard).forEach(button => button.addEventListener("click", () => {
      wallpaperChoice = button.dataset.bgChoice;
      $$(".bg-choice", wizard).forEach(c => c.classList.toggle("selected", c === button));
      updateBgPreview();
    }));

    $("#setupCustomBg", wizard)?.addEventListener("change", event => {
      const file = event.target.files?.[0];
      if (!file || !file.type.startsWith("image/")) return;
      const reader = new FileReader();
      reader.onload = () => {
        const img = new Image();
        img.onload = () => {
          const scale = Math.min(1, 1920 / img.width, 1200 / img.height);
          const canvas = document.createElement("canvas");
          canvas.width = Math.max(1, Math.round(img.width * scale));
          canvas.height = Math.max(1, Math.round(img.height * scale));
          canvas.getContext("2d").drawImage(img, 0, 0, canvas.width, canvas.height);
          customPhotoUri = canvas.toDataURL("image/jpeg", 0.85);
          wallpaperChoice = "custom";
          $$(".bg-choice", wizard).forEach(c => c.classList.toggle("selected", c.classList.contains("bg-choice-upload")));
          updateBgPreview();
        };
        img.src = reader.result;
      };
      reader.readAsDataURL(file);
    });

    const lockCheck = $("#setupLockScreen", wizard);
    const alwaysOnCheck = $("#setupAlwaysOnLock", wizard);
    lockCheck?.addEventListener("change", () => {
      if (alwaysOnCheck) {
        alwaysOnCheck.disabled = !lockCheck.checked;
        if (!lockCheck.checked) alwaysOnCheck.checked = false;
      }
    });

    $("#finishSetup", wizard).addEventListener("click", async () => {
      const error = $("#setupError", wizard);
      error.textContent = "";
      const name = nameInput.value.trim() || detectedName || "User";
      const lockScreen = lockCheck ? lockCheck.checked : true;
      const alwaysOnLock = alwaysOnCheck ? (lockScreen && alwaysOnCheck.checked) : true;
      const minimizeOpen = $("#setupMinimizeOpen", wizard)?.checked !== false;
      const syncDock = $("#setupSyncDock", wizard)?.checked !== false;
      const activeBgUri = wallpaperChoice === "windows" ? windowsWallpaperUri : wallpaperChoice === "custom" ? customPhotoUri : "";

      setup = {
        complete: true,
        name,
        theme,
        wallpaper: activeBgUri ? "custom" : wallpaperChoice,
        lockScreen,
        alwaysOnLock
      };
      try {
        localStorage.setItem(KEY, JSON.stringify(setup));
        if (activeBgUri) localStorage.setItem(PHOTO_KEY, activeBgUri);
      } catch {
        error.textContent = "Setup couldn’t save your setup in this browser.";
        return;
      }

      syncAccountName(name);
      const startupLockToggle = $("#startupLockToggle");
      if (startupLockToggle) startupLockToggle.checked = lockScreen;
      const alwaysOnToggle = $("#alwaysOnLockToggle");
      if (alwaysOnToggle) {
        alwaysOnToggle.checked = alwaysOnLock;
        alwaysOnToggle.disabled = !lockScreen;
      }

      applyPreferences({ ...setup, customWallpaperDataUri: activeBgUri });
      if (minimizeOpen) {
        try { await bridge()?.MinimizeOpenWindows?.(); } catch {}
      }
      if (syncDock) {
        window.dispatchEvent(new CustomEvent("wippix:sync-open-apps"));
      }

      wizard.classList.add("is-leaving");
      await wait(360);
      wizard.remove();

      await showHello(activeBgUri, wallpaperChoice);

      if (setup.lockScreen) {
        window.openCometLockScreen?.();
      } else {
        window.playWippixSound?.("unlock");
        playWippixDesktopEntrance(true);
      }
    });
  }

  async function showHello(backgroundUri = "", style = "silver") {
    const hello = document.createElement("div");
    hello.className = "comet-hello-screen" + (style === "midnight" ? " is-midnight" : "");
    if (backgroundUri) {
      hello.style.backgroundImage = `linear-gradient(180deg, rgba(6,12,24,.34), rgba(6,12,24,.52)), url('${backgroundUri}')`;
      hello.style.backgroundSize = "cover";
      hello.style.backgroundPosition = "center";
    }
    hello.innerHTML =
      '<div class="hello-stage">' +
        '<svg class="hello-script-svg" viewBox="0 0 640 200" aria-label="Hello">' +
          '<path class="hello-script-glow" d="M 48 142 C 62 114, 96 42, 86 28 C 76 16, 62 46, 56 140 C 68 104, 96 86, 114 92 C 128 96, 122 134, 138 138 C 154 142, 176 122, 192 104 C 204 90, 224 88, 228 102 C 232 116, 206 126, 186 120 C 174 116, 176 140, 204 140 C 232 140, 266 96, 286 38 C 292 22, 276 22, 268 48 C 254 96, 256 142, 276 142 C 296 142, 330 96, 350 38 C 356 22, 340 22, 332 48 C 318 96, 320 142, 342 142 C 362 142, 384 112, 404 96 C 424 82, 456 88, 456 114 C 456 138, 428 148, 408 136 C 392 126, 396 96, 422 92 C 448 88, 474 114, 512 108 C 538 104, 562 96, 588 86" fill="none" stroke-linecap="round" stroke-linejoin="round"/>' +
          '<path class="hello-script-stroke" d="M 48 142 C 62 114, 96 42, 86 28 C 76 16, 62 46, 56 140 C 68 104, 96 86, 114 92 C 128 96, 122 134, 138 138 C 154 142, 176 122, 192 104 C 204 90, 224 88, 228 102 C 232 116, 206 126, 186 120 C 174 116, 176 140, 204 140 C 232 140, 266 96, 286 38 C 292 22, 276 22, 268 48 C 254 96, 256 142, 276 142 C 296 142, 330 96, 350 38 C 356 22, 340 22, 332 48 C 318 96, 320 142, 342 142 C 362 142, 384 112, 404 96 C 424 82, 456 88, 456 114 C 456 138, 428 148, 408 136 C 392 126, 396 96, 422 92 C 448 88, 474 114, 512 108 C 538 104, 562 96, 588 86" fill="none" stroke-linecap="round" stroke-linejoin="round"/>' +
        '</svg>' +
        '<span class="hello-subtitle">Wippix Beta 0.6.0' + (setup?.name ? " · " + escapeHtml(setup.name) : "") + '</span>' +
      '</div>';
    document.body.appendChild(hello);
    window.playWippixSound?.("startup");
    await wait(2750);
    hello.classList.add("hello-leaving");
    await wait(520);
    hello.remove();
  }

  function revealLockScreenFallback() {
    const lock = $("#lockScreen");
    if (!lock) return false;
    lock.inert = false;
    lock.removeAttribute("inert");
    lock.style.pointerEvents = "auto";
    lock.classList.remove("is-unlocking");
    lock.classList.add("is-visible");
    lock.setAttribute("aria-hidden", "false");
    return true;
  }

  async function runStartup() {
    try {
      if (setup?.name) syncAccountName(setup.name);
      window.setTimeout(() => { window.playWippixSound?.("startup"); }, 240);

      await wait(1950);
      bootBrand.classList.add("boot-brand-away");
      boot.classList.add("show-credits");
      await wait(1300);
      boot.classList.add("boot-fade-out");
      await wait(520);
      boot.remove();

      if (!setup?.complete) {
        await showWizard();
      } else if (setup.lockScreen !== false) {
        if (typeof window.openCometLockScreen === "function") {
          try { window.openCometLockScreen(); }
          catch (error) {
            console.error("Wippix lock screen failed to initialise; using startup recovery.", error);
            revealLockScreenFallback();
          }
        } else {
          revealLockScreenFallback();
        }
      } else {
        playWippixDesktopEntrance(false);
      }
    } catch (error) {
      console.error("Wippix startup failed; recovering the desktop.", error);
      boot.remove();
      if (!setup?.complete) {
        try { await showWizard(); } catch {}
      } else if (setup.lockScreen !== false) {
        revealLockScreenFallback();
      }
    } finally {
      boot.remove();
      document.documentElement.classList.remove("wippix-booting");
    }
  }
})();

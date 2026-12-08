(() => {
  "use strict";
  const KEY = "desktop.setup.v1";
  const $ = (s, r = document) => r.querySelector(s);
  const $$ = (s, r = document) => [...r.querySelectorAll(s)];
  const wait = ms => new Promise(resolve => setTimeout(resolve, ms));
  const escapeHtml = value => String(value).replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
  let setup = null;
  try { setup = JSON.parse(localStorage.getItem(KEY) || "null"); } catch { localStorage.removeItem(KEY); }
  if (setup?.complete && setup.lockScreen !== true) { setup.lockScreen = true; try { localStorage.setItem(KEY, JSON.stringify(setup)); } catch {} }

  function applyPreferences(data) {
    document.body.classList.toggle("theme-light", data?.theme === "light");
    document.body.classList.toggle("midnight", data?.wallpaper === "midnight");
    const wallpaper = $("#wallpaperSelect");
    if (wallpaper && data?.wallpaper) wallpaper.value = data.wallpaper;
    if (data?.wallpaper) window.dispatchEvent(new CustomEvent("comet:wallpaper", {detail:data.wallpaper}));
  }
  applyPreferences(setup);

  const boot = document.createElement("div");
  boot.className = "comet-boot-screen";
  boot.setAttribute("aria-label", "Wippix Desktop startup");
  boot.innerHTML = '<div class="boot-brand"><span class="boot-symbol" aria-hidden="true"><img src="Icon%20(1)-Photoroom.png" alt=""></span><span class="boot-wordmark">Wippix Desktop</span></div><div class="boot-credit"><span>Created by</span><strong>Dnl24x</strong></div>';
  document.body.appendChild(boot);

  const bootBrand = $(".boot-brand", boot);

  runStartup();

  function showWizard() {
    const wizard = document.createElement("section");
    wizard.className = "comet-onboarding";
    wizard.setAttribute("aria-label", "Wippix Desktop setup");
    wizard.innerHTML =
      '<div class="onboarding-card">' +
        '<div class="onboarding-brand"><span class="onboarding-mark">✦</span><span>Wippix Desktop</span></div>' +
        '<div class="onboarding-step" id="onboardingStep"><span class="onboarding-eyebrow">A NEW DESKTOP EXPERIENCE</span><h1>Welcome.</h1><p>Your space, your style. Let’s get your desktop ready.</p><button class="onboarding-primary" id="welcomeNext" type="button">Get started <span>→</span></button></div>' +
        '<div class="onboarding-step" id="customiseStep" hidden>' +
          '<span class="onboarding-eyebrow">MAKE IT YOURS</span><h1>Set things up.</h1><p>Choose your name and the look of your desktop.</p>' +
          '<label class="onboarding-field">Your name<input id="profileName" maxlength="24" autocomplete="nickname" placeholder="What should we call you?"></label>' +
          '<div class="onboarding-field"><span>Appearance</span><div class="theme-choices" role="group" aria-label="Appearance"><button type="button" class="theme-choice selected" data-theme-choice="dark" aria-pressed="true"><span class="theme-preview theme-preview-dark"></span><strong>Dark</strong></button><button type="button" class="theme-choice" data-theme-choice="light" aria-pressed="false"><span class="theme-preview theme-preview-light"></span><strong>Light</strong></button></div></div>' +
          '<label class="onboarding-field">Wallpaper<select id="setupWallpaper"><option value="silver">Silver waves</option><option value="midnight">Midnight waves</option></select></label>' +
          '<label class="onboarding-lock-choice"><input id="setupLockScreen" type="checkbox" checked disabled><span><strong>Wippix lock screen</strong><small>Shown before the desktop. Windows sign-in security remains unchanged.</small></span></label>' +
          '<p class="onboarding-error" id="setupError" role="alert"></p><div class="onboarding-actions"><button class="onboarding-secondary" id="setupBack" type="button">Back</button><button class="onboarding-primary" id="finishSetup" type="button">Finish setup <span>→</span></button></div><p class="onboarding-footnote">You can change your appearance later in Settings.</p>' +
        '</div>' +
      '</div>';
    document.body.appendChild(wizard);
    const welcome = $("#onboardingStep", wizard);
    const customise = $("#customiseStep", wizard);
    let theme = "dark";

    $("#welcomeNext", wizard).addEventListener("click", () => { welcome.hidden = true; customise.hidden = false; $("#profileName", wizard).focus(); });
    $("#setupBack", wizard).addEventListener("click", () => { customise.hidden = true; welcome.hidden = false; });
    $$("[data-theme-choice]", wizard).forEach(button => button.addEventListener("click", () => {
      theme = button.dataset.themeChoice;
      $$("[data-theme-choice]", wizard).forEach(choice => {
        const selected = choice === button;
        choice.classList.toggle("selected", selected);
        choice.setAttribute("aria-pressed", String(selected));
      });
    }));

    $("#finishSetup", wizard).addEventListener("click", async () => {
      const error = $("#setupError", wizard);
      error.textContent = "";
      const name = $("#profileName", wizard).value.trim() || "User";
      const wallpaper = $("#setupWallpaper", wizard).value;
      setup = {complete:true,name,theme,wallpaper,lockScreen:true};
      try { localStorage.setItem(KEY, JSON.stringify(setup)); }
      catch { error.textContent = "Setup couldn’t save your setup in this browser."; return; }
      applyPreferences(setup);
      wizard.remove();
      if (setup.lockScreen) window.openCometLockScreen?.();
      else await showHello();
    });
  }

  async function showHello() {
    const hello = document.createElement("div");
    hello.className = "comet-hello-screen";
    hello.innerHTML = '<span class="hello-orbit">✦</span><p>Everything is ready</p><h1>Hello, ' + escapeHtml(setup?.name || "there") + '.</h1><span class="hello-subtitle">Welcome to your desktop</span>';
    document.body.appendChild(hello);
    await wait(1650);
    hello.classList.add("hello-leaving");
    await wait(450);
    hello.remove();
  }

  function revealLockScreenFallback() {
    const lock = $("#lockScreen");
    if (!lock) return false;
    // Startup recovery must restore interaction as well as visibility. The
    // normal app.js path clears inert in openLockScreen(); this path is used
    // precisely when that module did not finish initialising.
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
      await wait(1550);
      bootBrand.classList.add("boot-brand-away");
      boot.classList.add("show-credits");
      await wait(1500);
      boot.classList.add("boot-fade-out");
      await wait(500);
      boot.remove();

      // Mount the next screen before removing the startup visibility guard.
      if (!setup?.complete) {
        showWizard();
      } else if (setup.lockScreen !== false) {
        if (typeof window.openCometLockScreen === "function") {
          try { window.openCometLockScreen(); }
          catch (error) {
            console.error("Wippix lock screen failed to initialise; using startup recovery.", error);
            revealLockScreenFallback();
          }
        } else {
          console.warn("Wippix lock-screen module was unavailable; using startup recovery.");
          revealLockScreenFallback();
        }
      }
    } catch (error) {
      console.error("Wippix startup failed; recovering the desktop.", error);
      boot.remove();
      if (!setup?.complete) {
        try { showWizard(); }
        catch (wizardError) { console.error("Wippix setup could not open.", wizardError); }
      } else if (setup.lockScreen !== false) {
        revealLockScreenFallback();
      }
    } finally {
      // Never leave the whole desktop hidden if any startup step fails.
      boot.remove();
      document.documentElement.classList.remove("wippix-booting");
    }
  }
})();
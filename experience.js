/* Wippix Desktop 0.2 experience layer.
   Adds persistent personalisation and a genuinely useful Recent Apps section. */
(() => {
  "use strict";
  const $ = (selector, root = document) => root.querySelector(selector);
  const key = "desktop.experience.v1";
  let prefs = {};
  try { prefs = JSON.parse(localStorage.getItem(key) || "{}") || {}; } catch {}
  const save = () => { try { localStorage.setItem(key, JSON.stringify(prefs)); } catch {} };
  const accents = {
    sky: "#8fcaff", violet: "#b8a1ff", mint: "#8de2c0",
    rose: "#f0a9c5", amber: "#f2c27c"
  };
  function applyPrefs() {
    document.documentElement.style.setProperty("--wippix-accent", accents[prefs.accent] || accents.sky);
    document.body.classList.toggle("wippix-reduced-motion", prefs.reducedMotion === true);
  }
  function addPersonalisation() {
    const modal = $(".settings-modal"), credits = $(".settings-credits", modal);
    if (!modal || !credits || $("#wippixExperienceSettings")) return;
    const section = document.createElement("section");
    section.id = "wippixExperienceSettings";
    section.className = "wippix-experience-settings";
    section.innerHTML = `
      <div class="settings-subheading"><span class="eyebrow">DESKTOP EXPERIENCE</span></div>
      <div class="wippix-experience-card">
        <div class="wippix-experience-copy"><strong>Accent colour</strong><small>Choose the highlight colour used across Wippix</small></div>
        <div class="wippix-accent-options" role="group" aria-label="Accent colour">
          <button type="button" data-accent="sky" aria-label="Sky blue"></button>
          <button type="button" data-accent="violet" aria-label="Violet"></button>
          <button type="button" data-accent="mint" aria-label="Mint"></button>
          <button type="button" data-accent="rose" aria-label="Rose"></button>
          <button type="button" data-accent="amber" aria-label="Amber"></button>
        </div>
      </div>
      <label class="wippix-experience-card wippix-motion-setting">
        <span class="wippix-experience-copy"><strong>Reduce motion</strong><small>Use shorter transitions and fewer movement effects</small></span>
        <input id="wippixReduceMotion" type="checkbox">
      </label>`;
    credits.insertAdjacentElement("beforebegin", section);
    section.querySelectorAll("[data-accent]").forEach(button => {
      button.style.setProperty("--swatch", accents[button.dataset.accent]);
      button.addEventListener("click", () => {
        prefs.accent = button.dataset.accent; save(); applyPrefs(); updateAccentButtons();
      });
    });
    const motion = $("#wippixReduceMotion", section);
    motion.checked = prefs.reducedMotion === true;
    motion.addEventListener("change", () => { prefs.reducedMotion = motion.checked; save(); applyPrefs(); });
    function updateAccentButtons() {
      section.querySelectorAll("[data-accent]").forEach(button => {
        const selected = button.dataset.accent === (prefs.accent || "sky");
        button.classList.toggle("is-selected", selected);
        button.setAttribute("aria-pressed", String(selected));
      });
    }
    updateAccentButtons();
  }
  const recentKey = "desktop.recent-apps.v1";
  function recordApp(name) {
    if (!name || name === "Settings") return;
    let recent = [];
    try { recent = JSON.parse(localStorage.getItem(recentKey) || "[]"); } catch {}
    recent = [name, ...recent.filter(item => item !== name)].slice(0, 4);
    try { localStorage.setItem(recentKey, JSON.stringify(recent)); } catch {}
    renderRecent();
  }
  function renderRecent() {
    const menu = $(".start-menu");
    if (!menu || !menu.isConnected) return;
    let recent = [];
    try { recent = JSON.parse(localStorage.getItem(recentKey) || "[]"); } catch {}
    let section = $("#wippixRecentApps", menu);
    if (!section) {
      section = document.createElement("section");
      section.id = "wippixRecentApps";
      section.className = "wippix-recent-apps";
      const footer = $(".start-menu-footer", menu);
      (footer || menu.lastElementChild).before(section);
    }
    section.innerHTML = "";
    if (!recent.length) { section.hidden = true; return; }
    section.hidden = false;
    const heading = document.createElement("div");
    heading.className = "start-menu-section-title";
    heading.innerHTML = "<strong>Recently opened</strong><span>Recent</span>";
    const list = document.createElement("div");
    list.className = "wippix-recent-list";
    recent.forEach(name => {
      const button = document.createElement("button");
      button.type = "button"; button.dataset.recentApp = name;
      button.textContent = name;
      button.addEventListener("click", () => {
        const launcher = document.querySelector('.dock-app[data-open="' + CSS.escape(name) + '"]') ||
          document.querySelector('.desktop-icon[data-open="' + CSS.escape(name) + '"]');
        if (launcher) launcher.click();
        else document.querySelector('[data-start-app="' + CSS.escape(name) + '"]')?.click();
        document.querySelector("#startMenuButton")?.click();
      });
      list.append(button);
    });
    section.append(heading, list);
  }
  document.addEventListener("click", event => {
    const item = event.target.closest("[data-open], [data-start-app]");
    if (item) recordApp(item.dataset.open || item.dataset.startApp);
  });
  // Render once for menus already present. The observer below only reacts when
  // a menu/modal root is inserted, never to changes made inside those roots.
  // Watching every descendant caused renderRecent() to observe its own DOM
  // rewrite and repeatedly rebuild the recent-app list after the first launch.
  const observer = new MutationObserver(records => {
    let startMenuAdded = false;
    let settingsModalAdded = false;
    for (const record of records) {
      for (const node of record.addedNodes) {
        if (node.nodeType !== Node.ELEMENT_NODE) continue;
        if (node.matches?.(".start-menu") || node.querySelector?.(".start-menu")) startMenuAdded = true;
        if (node.matches?.(".settings-modal") || node.querySelector?.(".settings-modal")) settingsModalAdded = true;
      }
    }
    if (startMenuAdded) renderRecent();
    if (settingsModalAdded) addPersonalisation();
  });
  observer.observe(document.body, { childList: true, subtree: true });
  const initialise = () => { applyPrefs(); addPersonalisation(); renderRecent(); };
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", initialise, { once: true });
  else initialise();
})();
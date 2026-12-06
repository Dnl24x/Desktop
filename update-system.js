(() => {
  "use strict";
  const ROOT = "https://api.github.com/repos/Dnl24x/Desktop";
  const RAW = "https://raw.githubusercontent.com/Dnl24x/Desktop/main/updates";
  const CURRENT_VERSION = "0.5.0.1";
  const FIRST_INSTALL_BASELINE = "a15ebddf92da1d9a3cde419de6c7fc3790e3caa0";
  const KEYS = {
    seenCommit: "desktop.updates.seen-commit.v1",
    history: "desktop.updates.history.v1"
  };
  const $ = (selector, root = document) => root.querySelector(selector);
  const safe = value => String(value || "").replace(/[&<>"']/g, char => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[char]));
  let manifest = null;
  let catalog = [];
  let latestCommit = null;
  let updateAvailable = false;
  let modal = null;
  let releaseIntroPending = false;
  const RELEASE_INTRO_KEY = "desktop.updates.last-intro-version.v1";

  function compareVersions(a, b) {
    const parse = value => String(value || "0").split(/[.+-]/).map(part => Number.parseInt(part, 10) || 0);
    const left = parse(a), right = parse(b);
    const length = Math.max(left.length, right.length);
    for (let i = 0; i < length; i++) {
      const difference = (left[i] || 0) - (right[i] || 0);
      if (difference) return difference;
    }
    return 0;
  }
  function sectionFor(commit) {
    const files = (commit.files || []).map(file => file.filename || "").join(" ").toLowerCase();
    const message = (commit.commit?.message || "").toLowerCase();
    if (/update|release|version/.test(files + " " + message)) return "Updates & system";
    if (/files|finder/.test(files + " " + message)) return "Files";
    if (/widget|notification/.test(files + " " + message)) return "Widgets & notifications";
    if (/window|dock|desktop|control|menu/.test(files + " " + message)) return "Desktop & window management";
    if (/setting|appearance|mobile|css/.test(files + " " + message)) return "Settings & appearance";
    return "Other improvements";
  }
  function normaliseCommit(commit) {
    return {
      sha: commit.sha,
      shortSha: String(commit.sha || "").slice(0, 7),
      message: (commit.commit?.message || "Wippix improvements").split("\n")[0],
      date: commit.commit?.author?.date || new Date().toISOString(),
      section: sectionFor(commit),
      files: (commit.files || []).map(file => file.filename).filter(Boolean)
    };
  }
  function ensureMenuItems() {
    const menu = $("#cometSystemMenu");
    if (!menu || menu.querySelector("[data-update-action='catalog']")) return;
    const divider = document.createElement("div");
    divider.className = "update-menu-divider";
    divider.setAttribute("role", "separator");
    const catalogButton = document.createElement("button");
    catalogButton.type = "button";
    catalogButton.setAttribute("role", "menuitem");
    catalogButton.dataset.updateAction = "catalog";
    catalogButton.innerHTML = '<span class="update-menu-icon"><svg viewBox="0 0 24 24"><path d="m12 3 2.4 5.6L20 11l-5.6 2.4L12 19l-2.4-5.6L4 11l5.6-2.4Z"/></svg></span><span>What’s New</span><span class="menu-chevron">↗</span>';
    const downloadButton = document.createElement("button");
    downloadButton.type = "button";
    downloadButton.setAttribute("role", "menuitem");
    downloadButton.dataset.updateAction = "download";
    downloadButton.hidden = true;
    downloadButton.innerHTML = '<span class="update-menu-icon"><svg viewBox="0 0 24 24"><path d="M12 3v12m-5-5 5 5 5-5M4 20h16"/></svg></span><span>New update · View release</span><span class="update-new-dot"></span>';
    menu.append(divider, catalogButton, downloadButton);
  }
  function buildModal() {
    if (modal) return modal;
    modal = document.createElement("section");
    modal.className = "wippix-update-overlay";
    modal.hidden = true;
    modal.innerHTML = '<div class="wippix-update-dialog" role="dialog" aria-modal="true" aria-labelledby="wippixUpdateTitle"><header class="wippix-update-header"><div><span class="wippix-update-eyebrow">WIPPIX DESKTOP</span><h2 id="wippixUpdateTitle">What’s new</h2><p class="wippix-update-subtitle"></p></div><button type="button" class="wippix-update-close" aria-label="Close">×</button></header><div class="wippix-update-body"></div><footer class="wippix-update-footer"><span class="wippix-update-version"></span><button type="button" class="wippix-update-done">Done</button></footer></div>';
    document.body.appendChild(modal);
    modal.addEventListener("click", event => {
      if (event.target === modal || event.target.closest(".wippix-update-close, .wippix-update-done")) closeModal();
    });
    document.addEventListener("keydown", event => {
      if (event.key === "Escape" && !modal.hidden) closeModal();
    });
    return modal;
  }
  function openModal(title, subtitle, body, version = "") {
    const node = buildModal();
    $("#wippixUpdateTitle", node).textContent = title;
    $(".wippix-update-subtitle", node).textContent = subtitle;
    $(".wippix-update-body", node).innerHTML = body;
    $(".wippix-update-version", node).textContent = version;
    node.hidden = false;
    requestAnimationFrame(() => node.classList.add("is-visible"));
  }
  function closeModal() {
    if (!modal) return;
    modal.classList.remove("is-visible");
    window.setTimeout(() => { if (modal) modal.hidden = true; }, 220);
    if (latestCommit?.sha) {
      localStorage.setItem(KEYS.seenCommit, latestCommit.sha);
      const pending = JSON.parse(localStorage.getItem(KEYS.history) || "[]");
      localStorage.setItem(KEYS.history, JSON.stringify(pending.slice(0, 30)));
    }
  }
  function renderCommitGroups(commits) {
    if (!commits.length) return '<div class="wippix-update-empty"><span>✦</span><strong>You’re all caught up</strong><p>There are no new desktop changes to show.</p></div>';
    const groups = new Map();
    commits.forEach(item => {
      if (!groups.has(item.section)) groups.set(item.section, []);
      groups.get(item.section).push(item);
    });
    return [...groups].map(([section, items]) => '<section class="wippix-release-section"><h3>' + safe(section) + '</h3>' + items.map(item => '<article class="wippix-release-entry"><span class="wippix-release-mark">✦</span><div><strong>' + safe(item.message) + '</strong><p>' + safe(item.files.length ? item.files.slice(0, 4).join(" · ") : "Desktop improvements") + '</p><small>' + safe(new Date(item.date).toLocaleString()) + ' · ' + safe(item.shortSha) + '</small></div></article>').join("") + '</section>').join("");
  }
  async function fetchJson(url) {
    const response = await fetch(url, { cache: "no-store" });
    if (!response.ok) throw new Error("HTTP " + response.status);
    return response.json();
  }
  function maybeShowReleaseIntro() {
    const version = String(manifest?.latestVersion || "");
    if (!version || localStorage.getItem(RELEASE_INTRO_KEY) === version) return;
    releaseIntroPending = true;
    const intro = document.createElement("section");
    intro.className = "wippix-release-intro";
    intro.setAttribute("aria-label", "Wippix update introduction");
    intro.innerHTML = '<div class="wippix-release-intro-core"><div class="wippix-release-orb"><span>W</span><i></i></div><p>WIPPIX DESKTOP</p><h1>Update to <strong>Wippix ' + safe(version) + '</strong></h1><div class="wippix-release-progress"><span></span></div><small>Preparing your release notes</small></div>';
    document.body.appendChild(intro);
    window.playWippixSound?.("notification");
    requestAnimationFrame(() => intro.classList.add("is-visible"));
    window.setTimeout(() => {
      intro.classList.add("is-leaving");
      window.setTimeout(() => {
        intro.remove();
        releaseIntroPending = false;
        openCatalog(true).then(opened => {
          if (opened) localStorage.setItem(RELEASE_INTRO_KEY, version);
        }).catch(error => console.warn("Wippix release notes could not open.", error));
      }, 520);
    }, 2100);
  }
  async function checkRelease() {
    try {
      manifest = await fetchJson(RAW + "/manifest.json");
      updateAvailable = compareVersions(manifest.latestVersion, CURRENT_VERSION) > 0;
      maybeShowReleaseIntro();
    } catch (error) {
      console.info("Wippix release feed is not reachable yet.", error);
      updateAvailable = false;
    }
    const button = $("#cometSystemMenu [data-update-action='download']");
    if (button) button.hidden = !updateAvailable;
    if (button && updateAvailable) {
      const label = button.querySelector("span:nth-child(2)");
      if (label) label.textContent = "New update · View release";
      button.title = "Wippix " + manifest.latestVersion + " is available";
    }
  }
  async function checkCommitNews() {
    try {
      const commits = await fetchJson(ROOT + "/commits?per_page=1");
      const newest = commits?.[0];
      if (!newest?.sha) return;
      latestCommit = newest;
      const previous = localStorage.getItem(KEYS.seenCommit) || FIRST_INSTALL_BASELINE;
      if (previous === newest.sha) return;
      let changed = [];
      try {
        const comparison = await fetchJson(ROOT + "/compare/" + previous + "..." + newest.sha);
        changed = (comparison.commits || []).map(commit => ({
          sha: commit.sha,
          commit: commit.commit,
          files: []
        }));
        if (comparison.files?.length && changed.length) changed[changed.length - 1].files = comparison.files;
      } catch {
        changed = [newest];
      }
      if (!changed.length) changed = [newest];
      const entries = changed.map(normaliseCommit);
      const history = JSON.parse(localStorage.getItem(KEYS.history) || "[]");
      const merged = [...entries, ...history].filter((item, index, array) => array.findIndex(other => other.sha === item.sha) === index);
      localStorage.setItem(KEYS.history, JSON.stringify(merged.slice(0, 30)));
      if (releaseIntroPending) {
        localStorage.setItem(KEYS.seenCommit, newest.sha);
      } else {
        window.setTimeout(() => {
          if (releaseIntroPending) { localStorage.setItem(KEYS.seenCommit, newest.sha); return; }
          openModal("What’s new", "Here’s what changed since your last visit.", renderCommitGroups(entries), "Wippix " + CURRENT_VERSION + " · Build " + newest.sha.slice(0, 7));
        }, 900);
      }
    } catch (error) {
      console.info("Wippix commit news could not be checked.", error);
    }
  }
  async function openCatalog(fromRelease = false) {
    let releases = catalog;
    try { releases = await fetchJson(RAW + "/catalog.json"); } catch {}
    const history = JSON.parse(localStorage.getItem(KEYS.history) || "[]");
    const releaseHtml = (Array.isArray(releases) ? releases : []).map(release =>
      '<section class="wippix-release-section"><h3>Wippix ' + safe(release.version) + ' · ' + safe(release.date) + '</h3>' +
      (release.sections || []).map(section => '<div class="wippix-catalog-group"><strong>' + safe(section.title) + '</strong><ul>' + (section.items || []).map(item => '<li>' + safe(item) + '</li>').join("") + '</ul></div>').join("") + '</section>'
    ).join("");
    const historyHtml = history.length ? '<section class="wippix-release-section"><h3>Recent development commits</h3>' + renderCommitGroups(history) + '</section>' : "";
    openModal(fromRelease ? "Wippix " + safe(manifest?.latestVersion || CURRENT_VERSION) : "Update catalogue", fromRelease ? "Your desktop has a fresh update. Here’s everything that changed." : "Release notes and the latest development changes.", releaseHtml + historyHtml || '<div class="wippix-update-empty"><strong>No releases yet</strong><p>Release notes will appear here as Wippix versions ship.</p></div>', "Installed version " + CURRENT_VERSION);
    return true;
  }
  function downloadUpdate() {
    if (!updateAvailable || !manifest) return;
    const destination = manifest.releaseUrl || "https://github.com/Dnl24x/Desktop/releases";
    window.open(destination, "_blank", "noopener,noreferrer");
  }
  document.addEventListener("click", event => {
    const action = event.target.closest("[data-update-action]")?.dataset.updateAction;
    if (!action) return;
    event.preventDefault();
    event.stopPropagation();
    if (action === "catalog") openCatalog();
    if (action === "download") downloadUpdate();
  }, true);
  ensureMenuItems();
  buildModal();
  (async () => {
    if (localStorage.getItem("desktop.updates.auto-check") !== "off") await checkRelease();
    await checkCommitNews();
  })();
  window.WippixUpdates = {
    check: async () => { await checkRelease(); await checkCommitNews(); },
    openCatalogue: openCatalog,
    get installedVersion() { return CURRENT_VERSION; }
  };
})();
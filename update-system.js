(() => {
  "use strict";
  const CURRENT_VERSION = "0.8.8";
  window.WIPPIX_VERSION = CURRENT_VERSION;
  const RELEASE_API = "https://api.github.com/repos/Dnl24x/WippixDesktop/releases/latest";
  const RAW = "https://raw.githubusercontent.com/Dnl24x/WippixDesktop/main/updates";
  const K = {
    installed: "wippix.updates.installed-version.v2",
    newsVersion: "wippix.updates.whats-new-version.v1",
    newsUntil: "wippix.updates.whats-new-until.v1",
    dismissed: "wippix.updates.dismissed-version.v1"
  };
  let latest = null, checking = false, downloading = false, ready = false, modal = null;
  const $ = (s, r = document) => r.querySelector(s);
  const bridge = () => { try { return window.chrome?.webview?.hostObjects?.wippixSystem || null; } catch { return null; } };
  const safe = v => String(v || "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

  function compare(a, b) {
    const x = String(a || "0").replace(/^v/i, "").split(/[.+-]/).map(n => parseInt(n, 10) || 0);
    const y = String(b || "0").replace(/^v/i, "").split(/[.+-]/).map(n => parseInt(n, 10) || 0);
    for (let i = 0; i < Math.max(x.length, y.length); i++) {
      const z = (x[i] || 0) - (y[i] || 0);
      if (z) return z;
    }
    return 0;
  }

  function status(s) { const n = $("#wippixUpdateStatus"); if (n) n.textContent = s; }
  function progress(v, s, show = true) {
    const p = $("#wippixUpdateProgress"), f = $("#wippixUpdateProgressFill"), l = $("#wippixUpdateProgressLabel");
    if (p) p.hidden = !show;
    if (f) f.style.width = Math.max(0, Math.min(100, Number(v) || 0)) + "%";
    if (l) l.textContent = s || "";
  }
  function toast(s) {
    const n = $("#toast");
    if (n) { n.textContent = s; n.classList.add("visible"); clearTimeout(toast.timer); toast.timer = setTimeout(() => n.classList.remove("visible"), 3500); }
    window.dispatchEvent(new CustomEvent("wippix:toast", { detail: { message: s } }));
  }
  async function json(url) {
    const r = await fetch(url, { cache: "no-store", headers: { Accept: "application/vnd.github+json" } });
    if (!r.ok) throw Error("GitHub returned HTTP " + r.status);
    return r.json();
  }

  function ensureSettingsUpdateCard() {
    const aboutPanel = document.querySelector('[data-settings-panel="about"]') || $("#settingsBackdrop .settings-modal");
    if (!aboutPanel || $("#wippixSoftwareUpdateCard")) return;
    const card = document.createElement("section");
    card.id = "wippixSoftwareUpdateCard";
    card.className = "experience-settings-card wippix-update-card";
    card.innerHTML =
      '<div class="experience-card-heading"><div><span class="eyebrow">SOFTWARE UPDATE</span><h3>Wippix Updater</h3><p id="wippixUpdateStatus">Checking for updates…</p></div></div>' +
      '<div class="wippix-update-progress" id="wippixUpdateProgress" hidden><div class="wippix-update-progress-track"><div class="wippix-update-progress-fill" id="wippixUpdateProgressFill"></div></div><small id="wippixUpdateProgressLabel"></small></div>' +
      '<div class="wippix-update-actions">' +
        '<button type="button" class="experience-action-button" id="wippixCheckUpdates">Check for updates</button>' +
        '<button type="button" class="experience-action-button" id="wippixInstallUpdate" hidden>Download update</button>' +
        '<button type="button" class="experience-action-button" data-wippix-update-action="whats-new">What’s New ↗</button>' +
        '<button type="button" class="experience-action-button" id="wippixReplayUpdated">Preview Update Splash</button>' +
      '</div>';
    card.querySelector("#wippixReplayUpdated")?.addEventListener("click", () => {
      window.showWippixUpdatedSplash?.(CURRENT_VERSION);
    });
    aboutPanel.append(card);
  }

  function addMenu() {
    const m = $("#cometSystemMenu");
    if (!m || m.querySelector("[data-wippix-update-action='whats-new']")) return;
    const d = document.createElement("div");
    d.className = "update-menu-divider";
    d.dataset.wippixUpdateDivider = "";
    const n = document.createElement("button");
    n.type = "button";
    n.setAttribute("role", "menuitem");
    n.dataset.wippixUpdateAction = "whats-new";
    n.innerHTML = '<span class="update-menu-icon"><svg viewBox="0 0 24 24"><path d="m12 3 2.4 5.6L20 11l-5.6 2.4L12 19l-2.4-5.6L4 11l5.6-2.4Z"/></svg></span><span>What’s New</span><span class="menu-chevron">↗</span>';
    const u = document.createElement("button");
    u.type = "button";
    u.setAttribute("role", "menuitem");
    u.dataset.wippixUpdateAction = "install";
    u.hidden = true;
    u.innerHTML = '<span class="update-menu-icon"><svg viewBox="0 0 24 24"><path d="M12 3v12m-5-5 5 5 5-5M4 20h16"/></svg></span><span>Update Wippix</span><span class="update-new-dot"></span>';
    m.append(d, n, u);
  }

  function syncMenu() {
    const u = $("[data-wippix-update-action='install']");
    if (u) {
      u.hidden = !latest;
      if (latest) {
        const label = u.querySelector("span:nth-child(2)");
        if (label) label.textContent = ready ? "Install update & restart" : "Update to Wippix " + latest.version;
      }
    }
  }

  async function check(manual = false) {
    ensureSettingsUpdateCard();
    if (checking) return;
    checking = true;
    if (manual) status("Checking GitHub for the latest Wippix release…");
    try {
      const release = await json(RELEASE_API);
      const version = String(release.tag_name || "").replace(/^v/i, "");
      if (!version || compare(version, CURRENT_VERSION) <= 0) {
        latest = null; ready = false;
        status("You’re up to date · Wippix Desktop " + CURRENT_VERSION);
        const button = $("#wippixInstallUpdate");
        if (button) button.hidden = true;
        syncMenu();
        return;
      }

      const installer = (release.assets || []).find(asset => asset.name === "Wippix-Desktop-Setup.exe");
      const manifestAsset = (release.assets || []).find(asset => asset.name === "Wippix-Update.json");
      if (!installer?.browser_download_url) throw Error("Release does not include Wippix-Desktop-Setup.exe.");

      let digest = String(installer.digest || "").replace(/^sha256:/i, "");
      let data;
      if (/^[a-f0-9]{64}$/i.test(digest)) {
        data = { product: "Wippix Desktop", version, installerUrl: installer.browser_download_url, sha256: digest, notes: release.body || "" };
      } else if (manifestAsset?.browser_download_url) {
        const manifest = await json(manifestAsset.browser_download_url);
        data = { ...manifest, version: manifest.version || version };
      } else {
        throw Error("Release is missing a verified SHA-256 checksum.");
      }

      latest = { ...data, version: String(data.version || version) };
      status("Update available · Wippix " + latest.version);
      const button = $("#wippixInstallUpdate");
      if (button) {
        button.hidden = false;
        button.disabled = false;
        button.textContent = "Download update " + latest.version;
      }
      syncMenu();
      if (manual) toast("Wippix " + latest.version + " is available!");
    } catch (error) {
      latest = null;
      syncMenu();
      status("Could not check for updates · " + error.message);
      if (manual) toast("Update check failed: " + error.message);
    } finally {
      checking = false;
    }
  }

  async function poll() {
    const n = bridge();
    if (!n) return;
    try {
      const s = JSON.parse(await n.GetUpdateDownloadStatus());
      progress(s.progress, s.message + (s.state === "downloading" ? " · " + s.progress + "%" : ""), s.state !== "idle");
      if (s.state === "starting" || s.state === "downloading") { setTimeout(poll, 500); return; }
      downloading = false;
      const b = $("#wippixInstallUpdate");
      if (b) b.disabled = false;
      if (s.state === "ready") {
        ready = true;
        status("Wippix " + s.version + " downloaded and verified.");
        if (b) b.textContent = "Install update & restart";
        progress(100, "Verified installer saved · ready to install");
        syncMenu();
        toast("Wippix update downloaded and verified");
      } else {
        ready = false;
        status("Update download failed · " + s.message);
        progress(0, s.message);
      }
    } catch (e) {
      downloading = false;
      status("Could not read update status · " + e.message);
      const b = $("#wippixInstallUpdate");
      if (b) b.disabled = false;
    }
  }

  async function download() {
    if (!latest || downloading) return;
    const n = bridge();
    if (!n) {
      window.open(latest.installerUrl, "_blank", "noopener");
      return;
    }
    downloading = true;
    status("Preparing Wippix " + latest.version + "…");
    const b = $("#wippixInstallUpdate");
    if (b) b.disabled = true;
    progress(0, "Preparing verified download");
    try {
      await n.BeginUpdateDownload(latest.installerUrl, latest.sha256, latest.version);
      poll();
    } catch (e) {
      downloading = false;
      if (b) b.disabled = false;
      status("Could not start download · " + e.message);
      progress(0, e.message);
    }
  }

  async function install() {
    const n = bridge();
    if (!n) return;
    if (!confirm("Wippix will close briefly, install the verified update, and restart. Your settings and open Windows programs will be kept. Continue?")) return;
    try {
      await n.PrepareUpdateInstall();
      status("Closing Wippix and opening the installer…");
      setTimeout(() => { try { n.ExitForUpdate(); } catch {} }, 700);
    } catch (e) {
      status("Could not start installer · " + e.message);
      toast("Could not start the Wippix installer.");
    }
  }

  function modalShow(title, subtitle, body) {
    if (!modal) {
      modal = document.createElement("section");
      modal.className = "wippix-update-overlay";
      modal.hidden = true;
      modal.innerHTML = '<div class="wippix-update-dialog" role="dialog" aria-modal="true" aria-labelledby="wippixUpdateTitle"><header class="wippix-update-header"><div><span class="wippix-update-eyebrow">WIPPIX DESKTOP</span><h2 id="wippixUpdateTitle"></h2><p class="wippix-update-subtitle"></p></div><button type="button" class="wippix-update-close" aria-label="Close">×</button></header><div class="wippix-update-body"></div><footer class="wippix-update-footer"><span class="wippix-update-version"></span><button type="button" class="wippix-update-done">Done</button></footer></div>';
      document.body.append(modal);
      modal.addEventListener("click", e => {
        if (e.target === modal || e.target.closest(".wippix-update-close,.wippix-update-done")) {
          modal.classList.remove("is-visible");
          setTimeout(() => { if (modal) modal.hidden = true; }, 220);
        }
      });
    }
    $("#wippixUpdateTitle", modal).textContent = title;
    $(".wippix-update-subtitle", modal).textContent = subtitle;
    $(".wippix-update-body", modal).innerHTML = body;
    $(".wippix-update-version", modal).textContent = "Wippix Desktop " + CURRENT_VERSION;
    modal.hidden = false;
    requestAnimationFrame(() => modal.classList.add("is-visible"));
  }

  async function whatsNew() {
    let list = [];
    try {
      const localRes = await fetch("updates/catalog.json?v=" + encodeURIComponent(CURRENT_VERSION), { cache: "no-store" });
      if (localRes.ok) list = await localRes.json();
    } catch {}
    if (!Array.isArray(list) || !list.length) {
      try { list = await json(RAW + "/catalog.json"); } catch {}
    }
    const shortVer = String(CURRENT_VERSION).split(".").slice(0, 3).join(".");
    const item = Array.isArray(list) ? (list.find(x => x.version === CURRENT_VERSION || x.version === shortVer) || list[0]) : null;
    let body = "";
    if (item?.sections?.length) {
      body = item.sections.map(s => '<section class="wippix-release-section"><h3>' + safe(s.title) + '</h3><ul>' + (s.items || []).map(x => '<li>' + safe(x) + '</li>').join("") + '</ul></section>').join("");
    } else if (Array.isArray(item?.notes) && item.notes.length) {
      body = '<section class="wippix-release-section"><h3>' + safe(item.title || ("New in Wippix " + shortVer)) + '</h3>' + (item.summary ? '<p style="opacity:.8;margin:4px 0 10px;">' + safe(item.summary) + '</p>' : '') + '<ul>' + item.notes.map(x => '<li>' + safe(x) + '</li>').join("") + '</ul></section>';
    } else {
      body = '<div class="wippix-update-empty"><strong>Wippix Desktop ' + safe(shortVer) + '</strong><p>Your desktop is up to date.</p></div>';
    }
    modalShow("What’s New in Wippix " + shortVer, item?.summary || ("Highlights in Wippix Desktop " + shortVer), body);
  }

  document.addEventListener("click", e => {
    if (e.target.closest("#wippixCheckUpdates")) { e.preventDefault(); check(true); return; }
    if (e.target.closest("#wippixInstallUpdate")) { e.preventDefault(); ready ? install() : download(); return; }
    const a = e.target.closest("[data-wippix-update-action]")?.dataset.wippixUpdateAction;
    if (a === "whats-new") { e.preventDefault(); e.stopPropagation(); whatsNew(); }
    if (a === "install" || a === "download") { e.preventDefault(); e.stopPropagation(); ready ? install() : download(); }
  }, true);

  localStorage.setItem(K.installed, CURRENT_VERSION);
  addMenu();
  window.setTimeout(() => { ensureSettingsUpdateCard(); check(false); }, 900);
  setInterval(() => check(false), 6 * 60 * 60 * 1000);
  window.WippixUpdates = { check: () => check(true), whatsNew, get installedVersion() { return CURRENT_VERSION; }, get updateAvailable() { return Boolean(latest); } };
})();

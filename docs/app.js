(() => {
  "use strict";

  const REPO = "Dnl24x/WippixDesktop";
  const RELEASE_API = `https://api.github.com/repos/${REPO}/releases/latest`;
  const FALLBACK_URL = `https://github.com/${REPO}/releases/latest`;

  // Live clock inside the interactive desktop preview
  function updatePreviewClocks() {
    const now = new Date();
    const time = now.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", hour12: false });
    const shortDate = now.toLocaleDateString(undefined, { weekday: "long", day: "numeric", month: "short" });
    const longDate = now.toLocaleDateString(undefined, { weekday: "long", day: "numeric", month: "long" });

    const elClock = document.getElementById("mockClock");
    const elWTime = document.getElementById("mockWidgetTime");
    const elWDate = document.getElementById("mockWidgetDate");
    const elLTime = document.getElementById("mockLockTime");
    const elLDate = document.getElementById("mockLockDate");

    if (elClock) elClock.textContent = time;
    if (elWTime) elWTime.textContent = time;
    if (elWDate) elWDate.textContent = shortDate;
    if (elLTime) elLTime.textContent = time;
    if (elLDate) elLDate.textContent = longDate;
  }
  updatePreviewClocks();
  setInterval(updatePreviewClocks, 15000);

  // Interactive Dark Glass / Light Glass / Lock Screen preview switcher
  const preview = document.getElementById("desktopPreview");
  document.querySelectorAll("[data-preview-mode]").forEach(btn => {
    btn.addEventListener("click", () => {
      const mode = btn.dataset.previewMode;
      if (preview) preview.dataset.mode = mode;
      document.querySelectorAll("[data-preview-mode]").forEach(b => {
        b.classList.toggle("is-active", b === btn);
      });
    });
  });

  // Auto-fetch latest GitHub Release for 1-click direct .exe download & live changelog
  async function loadLatestRelease() {
    try {
      const res = await fetch(RELEASE_API, { headers: { Accept: "application/vnd.github+json" } });
      if (!res.ok) return;
      const release = await res.json();
      const tag = String(release.tag_name || "").trim();
      const cleanVer = tag.replace(/^v/i, "");
      const displayVer = cleanVer.split(".").slice(0, 3).join(".") || cleanVer;
      const assets = Array.isArray(release.assets) ? release.assets : [];
      const exeAsset = assets.find(a => /\.exe$/i.test(a.name || "")) || null;
      const downloadUrl = exeAsset?.browser_download_url || release.html_url || FALLBACK_URL;
      const sizeMb = exeAsset?.size ? `${(exeAsset.size / (1024 * 1024)).toFixed(1)} MB` : "";

      ["navDownloadBtn", "mainDownloadBtn", "midDownloadBtn"].forEach(id => {
        const el = document.getElementById(id);
        if (el) el.href = downloadUrl;
      });

      const heroVer = document.getElementById("heroVersionText");
      if (heroVer && displayVer) {
        heroVer.textContent = `Wippix Desktop v${displayVer} · Free & Open Source`;
      }

      const meta = document.getElementById("downloadMeta");
      if (meta) {
        const parts = [exeAsset?.name || "Wippix-Desktop-Setup.exe"];
        if (sizeMb) parts.push(sizeMb);
        parts.push("Windows 10 / 11");
        meta.textContent = parts.join(" · ");
      }

      const titleEl = document.getElementById("changelogTitle");
      if (titleEl && displayVer) {
        titleEl.textContent = `What's New in v${displayVer}`;
      }

      const dateEl = document.getElementById("changelogDate");
      if (dateEl && release.published_at) {
        const d = new Date(release.published_at);
        dateEl.textContent = `Released ${d.toLocaleDateString(undefined, { year: "numeric", month: "long", day: "numeric" })}`;
      }

      const body = String(release.body || "").trim();
      const lines = body
        .split(/\r?\n/)
        .map(l => l.trim())
        .filter(l => /^[-*•]\s+/.test(l))
        .map(l => l.replace(/^[-*•]\s+/, "").trim())
        .filter(Boolean);

      const listEl = document.getElementById("changelogList");
      if (listEl && lines.length) {
        listEl.innerHTML = "";
        lines.slice(0, 8).forEach(line => {
          const li = document.createElement("li");
          li.textContent = line;
          listEl.appendChild(li);
        });
      }
    } catch {
      // Gracefully keep fallback GitHub Releases link
    }
  }

  loadLatestRelease();
})();

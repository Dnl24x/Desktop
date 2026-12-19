/* =========================================================================
 * macOS 26 Tahoe Native Controller (v0.8.7)
 * Powers the remade Tahoe Top Bar Clock, Live Desktop Widgets
 * (Month Calendar + Clock/Weather + Interactive Reminders),
 * Control Centre Now Playing card, and Dock Floating Pill Tooltips.
 * ========================================================================= */
(() => {
  "use strict";

  const $ = (s, r = document) => r.querySelector(s);
  const bridge = () => window.chrome?.webview?.hostObjects?.wippixSystem || null;

  /* 1. Top Menu Bar Clock (`Sat 19 Dec  15:40` — exact macOS Tahoe format) + Widget Time */
  const menuClockEl = $("#tahoeMenuClock");
  const wxTimeEl = $("#tahoeWxTime");
  const dayFmt = new Intl.DateTimeFormat(undefined, { weekday: "short", day: "numeric", month: "short" });

  function updateTahoeClocks() {
    const now = new Date();
    const datePart = dayFmt.format(now).replace(/,/g, "");
    const timePart = now.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", hour12: false });
    if (menuClockEl) menuClockEl.textContent = `${datePart}  ${timePart}`;
    if (wxTimeEl) wxTimeEl.textContent = timePart;
  }
  updateTahoeClocks();
  window.setInterval(updateTahoeClocks, 10000);

  /* 2. Live Month Calendar Desktop Widget (exact macOS Tahoe 7-col grid with red today circle) */
  function renderTahoeCalendar() {
    const monthEl = $("#tahoeCalMonth");
    const daysEl = $("#tahoeCalDays");
    if (!monthEl || !daysEl) return;

    const now = new Date();
    const year = now.getFullYear();
    const month = now.getMonth();
    const today = now.getDate();

    monthEl.textContent = now.toLocaleDateString(undefined, { month: "long" }).toUpperCase();
    const firstDayJs = new Date(year, month, 1).getDay(); // 0=Sun..6=Sat
    const leadBlanks = (firstDayJs + 6) % 7; // Monday-first like macOS Tahoe recording
    const totalDays = new Date(year, month + 1, 0).getDate();

    let html = "";
    for (let i = 0; i < leadBlanks; i++) html += '<span class="is-empty"></span>';
    for (let d = 1; d <= totalDays; d++) {
      html += `<span class="${d === today ? "is-today" : ""}">${d}</span>`;
    }
    daysEl.innerHTML = html;
  }
  renderTahoeCalendar();

  /* 3. Interactive Reminders Desktop Widget */
  const REM_KEY = "desktop.tahoe-reminders.v1";
  const DEFAULT_REMS = [
    { text: "Customise Wippix Desktop", done: false },
    { text: "Try Alt + Space Spotlight", done: false },
    { text: "Check Control Centre", done: false }
  ];
  let reminders = [];
  try {
    reminders = JSON.parse(localStorage.getItem(REM_KEY) || "null") || DEFAULT_REMS;
  } catch {
    reminders = [...DEFAULT_REMS];
  }

  function saveReminders() {
    try { localStorage.setItem(REM_KEY, JSON.stringify(reminders)); } catch {}
  }

  function renderReminders() {
    const listEl = $("#tahoeRemList");
    const countEl = $("#tahoeRemCount");
    if (!listEl) return;
    listEl.innerHTML = "";
    const remaining = reminders.filter(r => !r.done).length;
    if (countEl) countEl.textContent = String(remaining);

    reminders.forEach((item, idx) => {
      const row = document.createElement("div");
      row.className = "tahoe-rem-row" + (item.done ? " is-done" : "");
      const check = document.createElement("button");
      check.type = "button";
      check.className = "tahoe-rem-circle";
      check.setAttribute("aria-label", "Complete reminder");
      check.addEventListener("click", () => {
        item.done = !item.done;
        saveReminders();
        renderReminders();
      });
      const text = document.createElement("span");
      text.textContent = item.text;
      const del = document.createElement("button");
      del.type = "button";
      del.className = "tahoe-rem-del";
      del.textContent = "×";
      del.setAttribute("aria-label", "Delete reminder");
      del.addEventListener("click", () => {
        reminders.splice(idx, 1);
        saveReminders();
        renderReminders();
      });
      row.append(check, text, del);
      listEl.appendChild(row);
    });
  }
  renderReminders();

  $("#tahoeRemForm")?.addEventListener("submit", e => {
    e.preventDefault();
    const inp = $("#tahoeRemInput");
    const val = (inp?.value || "").trim();
    if (!val) return;
    reminders.unshift({ text: val, done: false });
    inp.value = "";
    saveReminders();
    renderReminders();
  });

  $("#tahoeEditWidgetsBtn")?.addEventListener("click", () => {
    const mgrBtn = $("#widgetStudioManage");
    if (mgrBtn) mgrBtn.click();
  });

  /* 4. Tahoe Control Centre Live Media Card */
  const ccMediaCard = $("#tahoeCcMediaCard");
  const ccMediaTitle = $("#tahoeCcMediaTitle");
  const ccMediaSub = $("#tahoeCcMediaSub");

  ccMediaCard?.addEventListener("click", async e => {
    const act = e.target.closest("[data-cc-media]")?.dataset.ccMedia;
    if (!act) return;
    const host = bridge();
    if (host && typeof host.SendMediaKey === "function") {
      try { await host.SendMediaKey(act); } catch {}
    }
  });

  window.setInterval(async () => {
    if (document.hidden) return;
    const host = bridge();
    if (!host || typeof host.GetMediaSessionJson !== "function") return;
    try {
      const m = JSON.parse(await host.GetMediaSessionJson()) || null;
      if (m && m.title) {
        if (ccMediaTitle) ccMediaTitle.textContent = m.title;
        if (ccMediaSub) ccMediaSub.textContent = m.artist || (m.isPlaying ? "Playing" : "Paused");
      } else {
        if (ccMediaTitle) ccMediaTitle.textContent = "Not Playing";
        if (ccMediaSub) ccMediaSub.textContent = "Media";
      }
    } catch {}
  }, 4500);

  /* 5. Authentic macOS Tahoe Floating Frosted Pill Tooltip above Dock Icons */
  const dock = $(".desktop-shell .dock");
  if (dock) {
    const tip = document.createElement("div");
    tip.className = "tahoe-dock-tooltip";
    tip.setAttribute("aria-hidden", "true");
    document.body.appendChild(tip);

    let activeBtn = null;
    const positionTip = btn => {
      const label = btn.dataset.dockLabel || btn.getAttribute("aria-label")?.replace(/^Launch\s+/i, "") || "";
      if (!label) { tip.classList.remove("is-visible"); return; }
      if (btn.hasAttribute("title")) btn.removeAttribute("title");
      tip.textContent = label;
      const r = btn.getBoundingClientRect();
      tip.style.left = `${Math.round(r.left + r.width / 2)}px`;
      tip.style.top = `${Math.round(r.top - 12)}px`;
      tip.classList.add("is-visible");
    };

    dock.addEventListener("pointerover", e => {
      const btn = e.target.closest(".dock-app");
      if (!btn) return;
      activeBtn = btn;
      positionTip(btn);
    });
    dock.addEventListener("pointermove", () => {
      if (activeBtn) positionTip(activeBtn);
    }, { passive: true });
    dock.addEventListener("pointerleave", () => {
      activeBtn = null;
      tip.classList.remove("is-visible");
    });
  }
})();

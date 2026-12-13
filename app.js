const $ = (selector, root = document) => root.querySelector(selector);
const queryAll = (selector, root = document) => [...root.querySelectorAll(selector)];

// Cache the wallpaper snapshot used by the lock screen; WebGL canvas encoding is expensive.
(() => {
  let snapshot = null, refreshFrame = 0;
  window.getWippixDesktopWallpaperSnapshot = () => {
    if (snapshot) return snapshot;
    try {
      const canvas = document.getElementById("wallpaperCanvas");
      if (canvas?.width && canvas?.height) snapshot = canvas.toDataURL("image/jpeg", .88);
    } catch {}
    return snapshot || "";
  };
  const invalidate = () => {
    snapshot = null;
    if (refreshFrame) cancelAnimationFrame(refreshFrame);
    refreshFrame = requestAnimationFrame(() => {
      refreshFrame = requestAnimationFrame(() => {
        refreshFrame = 0;
        if (document.querySelector("#lockScreen.is-visible")) window.WippixLockScreen051?.apply?.();
      });
    });
  };
  window.addEventListener("comet:wallpaper", invalidate, {passive:true});
  window.addEventListener("resize", invalidate, {passive:true});
})();

// Migrate saved preferences from the previous internal namespace.
const previousStoragePrefix = ["come", "tos."].join("");
const currentStoragePrefix = "desktop.";
[
  "ui-sounds", "ui-sound-volume", "widgets.v1", "desktop-icons.v1",
  "recycle-bin.v1", "wifi", "bluetooth", "notes", "appearance.v1",
  "lock-pin.v1", "lock-screen.v1", "lock-accounts.v1", "setup.v1", "lock-account.v1"
].forEach(suffix => {
  try {
    const previousKey = previousStoragePrefix + suffix;
    const currentKey = currentStoragePrefix + suffix;
    const previousValue = localStorage.getItem(previousKey);
    if (localStorage.getItem(currentKey) === null && previousValue !== null) {
      localStorage.setItem(currentKey, previousValue);
    }
    localStorage.removeItem(previousKey);
  } catch {}
});

 // Desktop UI sounds: lightweight synthesized effects, no external audio files.
let uiAudioContext = null;
let lastUISoundAt = 0;
let uiSoundsEnabled = localStorage.getItem("desktop.ui-sounds") !== "off";
let uiSoundVolume = Math.max(0, Math.min(1, Number(localStorage.getItem("desktop.ui-sound-volume") ?? 42) / 100));

function playUISound(kind = "click") {
  lastUISoundAt = performance.now();
  if (!uiSoundsEnabled || uiSoundVolume <= 0) return;
  const AudioContextClass = window.AudioContext || window.webkitAudioContext;
  if (!AudioContextClass) return;
  try {
    if (!uiAudioContext) uiAudioContext = new AudioContextClass();
    if (uiAudioContext.state === "suspended") uiAudioContext.resume().catch(() => {});
    if (kind === "startup" && uiAudioContext.state !== "running") return false;
    const context = uiAudioContext, now = context.currentTime;
    const master = context.createGain();
    const filter = context.createBiquadFilter();
    filter.type = "lowpass";
    filter.frequency.setValueAtTime(kind === "startup" ? 4400 : 3400, now);
    filter.Q.setValueAtTime(0.7, now);
    master.gain.setValueAtTime(uiSoundVolume * (kind === "startup" ? 0.44 : 0.26), now);
    filter.connect(master);
    master.connect(context.destination);

    const tone = (wave, from, to, duration, peak, delay = 0) => {
      const oscillator = context.createOscillator(), envelope = context.createGain(), start = now + delay;
      oscillator.type = wave;
      oscillator.frequency.setValueAtTime(from, start);
      oscillator.frequency.exponentialRampToValueAtTime(Math.max(1, to), start + duration);
      envelope.gain.setValueAtTime(0.0001, start);
      envelope.gain.linearRampToValueAtTime(Math.max(0.0002, peak), start + Math.min(0.028, duration * 0.28));
      envelope.gain.exponentialRampToValueAtTime(0.0001, start + duration);
      oscillator.connect(envelope); envelope.connect(filter);
      oscillator.start(start); oscillator.stop(start + duration + 0.02);
    };
    const softSweep = (duration, peak, lowHz, highHz, delay = 0) => {
      const start = now + delay, length = Math.max(1, Math.floor(context.sampleRate * duration));
      const buffer = context.createBuffer(1, length, context.sampleRate), samples = buffer.getChannelData(0);
      for (let i = 0; i < length; i++) samples[i] = (Math.random() * 2 - 1) * Math.sin(Math.PI * i / length);
      const source = context.createBufferSource(), highpass = context.createBiquadFilter(), lowpass = context.createBiquadFilter(), envelope = context.createGain();
      source.buffer = buffer;
      highpass.type = "highpass"; highpass.frequency.setValueAtTime(Math.max(80, lowHz), start);
      highpass.frequency.exponentialRampToValueAtTime(Math.max(100, highHz), start + duration * 0.72);
      lowpass.type = "lowpass"; lowpass.frequency.setValueAtTime(Math.max(200, highHz * 1.4), start);
      lowpass.frequency.exponentialRampToValueAtTime(Math.max(150, lowHz * 1.6), start + duration);
      envelope.gain.setValueAtTime(0.0001, start);
      envelope.gain.linearRampToValueAtTime(peak, start + duration * 0.34);
      envelope.gain.exponentialRampToValueAtTime(0.0001, start + duration);
      source.connect(highpass); highpass.connect(lowpass); lowpass.connect(envelope); envelope.connect(filter);
      source.start(start); source.stop(start + duration);
    };
    switch (kind) {
      case "startup":
        // Warm Liquid Glass polyphonic startup chord + silky air swell.
        softSweep(1.45, 0.22, 220, 4200, 0.02);
        tone("sine", 261.63, 261.63, 1.35, 0.14, 0.04);
        tone("sine", 392.00, 392.00, 1.25, 0.11, 0.11);
        tone("triangle", 587.33, 587.33, 1.10, 0.08, 0.20);
        tone("sine", 659.25, 659.25, 1.25, 0.12, 0.30);
        tone("sine", 1046.50, 1046.50, 0.90, 0.05, 0.42);
        break;
      case "unlock":
        softSweep(0.28, 0.11, 600, 3200, 0);
        tone("sine", 523.25, 659.25, 0.22, 0.16, 0.01);
        tone("sine", 783.99, 1046.5, 0.34, 0.14, 0.09);
        break;
      case "lock":
        tone("sine", 587.33, 440.00, 0.20, 0.14, 0);
        tone("sine", 440.00, 329.63, 0.24, 0.11, 0.08);
        break;
      case "minimize":
        softSweep(0.18, 0.09, 500, 1800, 0);
        tone("sine", 540, 290, 0.16, 0.15, 0);
        break;
      case "open":
        tone("sine", 420, 640, 0.15, 0.18);
        tone("sine", 640, 860, 0.16, 0.09, 0.05);
        softSweep(0.16, 0.08, 850, 3200);
        break;
      case "close":
        tone("sine", 560, 360, 0.14, 0.15);
        softSweep(0.12, 0.06, 650, 2200);
        break;
      case "pop":
        tone("sine", 390, 560, 0.085, 0.16);
        break;
      case "toggle":
        tone("sine", 520, 700, 0.075, 0.14);
        break;
      case "notification":
        tone("sine", 659.25, 783.99, 0.16, 0.15);
        tone("sine", 987.77, 1046.5, 0.24, 0.11, 0.11);
        break;
      default:
        tone("sine", 520, 440, 0.048, 0.10);
    }
    window.setTimeout(() => { filter.disconnect(); master.disconnect(); }, kind === "startup" ? 1750 : 600);
    return true;
  } catch (error) { console.warn("UI sound could not play.", error); return false; }
}
// Give every interactive control a subtle sound unless its own action already played one.
document.addEventListener("click", event => {
  const control = event.target.closest("button,[role='button'],input[type='checkbox'],input[type='radio'],select,summary");
  if (!control || control.disabled) return;
  if (performance.now() - lastUISoundAt < 85) return;
  const kind = control.matches("[aria-pressed],input[type='checkbox'],input[type='radio']") ? "toggle" : "click";
  playUISound(kind);
});
window.playWippixSound = playUISound;
function enableCometAudio() {
  if (!uiSoundsEnabled || uiSoundVolume <= 0) return Promise.resolve(false);
  const AudioContextClass = window.AudioContext || window.webkitAudioContext;
  if (!AudioContextClass) return Promise.resolve(false);
  try {
    if (!uiAudioContext) uiAudioContext = new AudioContextClass();
    return uiAudioContext.resume().then(() => uiAudioContext.state === "running").catch(() => false);
  } catch {
    return Promise.resolve(false);
  }
}
window.playUISound = playUISound;
window.enableCometAudio = enableCometAudio;

const toast = $("#toast");
let toastTimer;

function showToast(message) {
  playUISound("notification");
  toast.textContent = message;
  window.dispatchEvent(new CustomEvent("wippix:toast", { detail: { message } }));
  toast.classList.add("visible");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => toast.classList.remove("visible"), 2400);
}

// Clock face
for (let i = 0; i < 60; i++) {
  const tick = document.createElement("span");
  tick.className = `clock-tick${i % 5 === 0 ? " major" : ""}`;
  tick.style.transform = `rotate(${i * 6}deg)`;
  $("#clockTicks").appendChild(tick);
}

for (let i = 1; i <= 12; i++) {
  const angle = (i * 30 - 90) * Math.PI / 180;
  const number = document.createElement("span");
  number.className = "clock-number";
  number.textContent = i;
  number.style.left = `${50 + Math.cos(angle) * 40}%`;
  number.style.top = `${50 + Math.sin(angle) * 40}%`;
  $("#clockNumbers").appendChild(number);
}

const pad = value => String(value).padStart(2, "0");
const clockDateFormatter = new Intl.DateTimeFormat(undefined, { month: "short", day: "numeric" });
const clockWeekdayFormatter = new Intl.DateTimeFormat(undefined, { weekday: "long" });
const clockElements = {
  hour: $("#hourHand"),
  minute: $("#minuteHand"),
  second: $("#secondHand"),
  digitalTime: $("#digitalTime"),
  topTime: $("#topTime"),
  clockDate: $("#clockDate"),
  topDate: $("#topDate"),
  dayLabel: $("#dayLabel"),
  dockTime: $("#dockTime"),
  dockDate: $("#dockDate")
};

function updateClock() {
  const now = new Date();
  const h = now.getHours();
  const m = now.getMinutes();
  const s = now.getSeconds();
  const ms = now.getMilliseconds();

  clockElements.hour.style.transform = `rotate(${((h % 12) + m / 60) * 30}deg)`;
  clockElements.minute.style.transform = `rotate(${(m + s / 60) * 6}deg)`;
  clockElements.second.style.transform = `rotate(${(s + ms / 1000) * 6}deg)`;

  const time = `${pad(h)}:${pad(m)}`;
  const date = clockDateFormatter.format(now);
  const weekday = clockWeekdayFormatter.format(now);

  clockElements.digitalTime.textContent = time;
  clockElements.topTime.textContent = time;
  clockElements.clockDate.textContent = date;
  clockElements.topDate.textContent = `${weekday}, ${date}`;
  clockElements.dayLabel.textContent = weekday.toUpperCase();
  if (clockElements.dockTime) clockElements.dockTime.textContent = time;
  if (clockElements.dockDate) clockElements.dockDate.textContent = date;
}

updateClock();
// The clock only displays whole seconds; avoid rebuilding dates and touching the DOM 10 times per second.
setInterval(updateClock, 1000);

// Widgets: always draggable, no Edit mode required
const editButton = $("#editButton");
const widgetTray = $("#widgetTray");
const workspace = $("#workspace");
const placedWidgets = $("#placedWidgets");
const storageKey = "desktop.widgets.v1";

const widgetInfo = {
  focus: {
    title: "Focus",
    body: '<p>It’s never too late to <strong>lock in.</strong></p><div class="focus-timer"><strong data-focus-time>25:00</strong><div><button type="button" data-focus-toggle>Start</button><button type="button" data-focus-reset>Reset</button></div></div>'
  },
  tasks: {
    title: "Quick tasks",
    body: `<label class="task-line"><input type="checkbox"> Buy groceries</label>
           <label class="task-line"><input type="checkbox"> Walk the dog</label>
           <label class="task-line"><input type="checkbox"> Watch Netflix</label>`
  },
  schedule: {
    title: "Today",
    body: "<p><strong>11:30 — 12:30</strong></p><p>Design review</p><p>Business meeting</p>"
  },
  stocks: {
    title: "Activity",
    body: `<p>Sample activity</p>
      <svg class="mini-chart" viewBox="0 0 180 36" preserveAspectRatio="none">
        <polyline fill="none" stroke="white" stroke-width="2"
          points="0,26 18,20 35,25 52,12 69,18 87,8 105,22 123,14 140,19 158,7 180,12"/>
      </svg>`
  }
};

function saveWidgets() {
  const widgets = queryAll(".placed-widget", placedWidgets).map(card => ({
    id: card.dataset.id,
    kind: card.dataset.kind,
    x: parseFloat(card.style.left) || 0,
    y: parseFloat(card.style.top) || 0,
    width: Number.parseFloat(card.style.width) || 0,
    height: Number.parseFloat(card.style.height) || 0,
    tasks: queryAll(".task-line input", card).map(input => input.checked)
  }));

  localStorage.setItem(storageKey, JSON.stringify(widgets));
}

function addWidget(kind, x, y, id = `widget-${Date.now()}-${Math.random().toString(16).slice(2)}`) {
  const info = widgetInfo[kind];
  if (!info) return null;

  const card = document.createElement("article");
  card.className = "placed-widget glass-panel";
  card.dataset.id = id;
  card.dataset.kind = kind;
  card.style.left = `${x}px`;
  card.style.top = `${y}px`;
  card.draggable = false;

  card.innerHTML = `
    <button class="widget-close" type="button" aria-label="Remove widget" title="Remove widget">×</button>
    <h3>${info.title}</h3>
    <div class="widget-content">${info.body}</div>
    <button class="widget-resize" type="button" aria-label="Resize widget" title="Drag to resize">⌟</button>
  `;

  $(".widget-close", card).addEventListener("click", event => {
    event.stopPropagation();
    recycleWidget(card);
  });

  queryAll(".task-line input", card).forEach(input => input.addEventListener("change", () => {
    input.closest(".task-line")?.classList.toggle("is-complete", input.checked);
    saveWidgets();
  }));

  const focusTime = $("[data-focus-time]", card);
  const focusToggle = $("[data-focus-toggle]", card);
  const focusReset = $("[data-focus-reset]", card);
  if (focusTime && focusToggle && focusReset) {
    let remaining = 25 * 60;
    let focusInterval = 0;
    const paintFocusTime = () => { focusTime.textContent = `${Math.floor(remaining / 60).toString().padStart(2,"0")}:${(remaining % 60).toString().padStart(2,"0")}`; };
    focusToggle.addEventListener("click", () => {
      if (focusInterval) {
        clearInterval(focusInterval);
        focusInterval = 0;
        card._focusInterval = 0;
        focusToggle.textContent = "Resume";
        return;
      }
      if (remaining <= 0) remaining = 25 * 60;
      paintFocusTime();
      focusToggle.textContent = "Pause";
      focusInterval = window.setInterval(() => {
        remaining = Math.max(0, remaining - 1);
        paintFocusTime();
        if (!remaining) {
          clearInterval(focusInterval);
          focusInterval = 0;
          focusToggle.textContent = "Start again";
          showToast("Focus session complete.");
        }
      }, 1000);
      card._focusInterval = focusInterval;
    });
    focusReset.addEventListener("click", () => {
      clearInterval(focusInterval);
      focusInterval = 0;
      card._focusInterval = 0;
      remaining = 25 * 60;
      focusToggle.textContent = "Start";
      paintFocusTime();
    });
  }

  // Pointer-based move/resize works with a mouse, pen, or touchscreen.
  let widgetGesture = null;
  card.addEventListener("pointerdown", event => {
    if (event.button !== 0 || event.target.closest("button:not(.widget-resize), input, textarea, a")) return;
    const resizing = Boolean(event.target.closest(".widget-resize"));
    const bounds = workspace.getBoundingClientRect();
    const rect = card.getBoundingClientRect();
    widgetGesture = {
      pointerId: event.pointerId,
      resizing,
      startX: event.clientX,
      startY: event.clientY,
      left: rect.left - bounds.left,
      top: rect.top - bounds.top,
      width: rect.width,
      height: rect.height
    };
    card.classList.add(resizing ? "is-resizing" : "is-moving");
    card.setPointerCapture?.(event.pointerId);
    event.preventDefault();
  });
  card.addEventListener("pointermove", event => {
    if (!widgetGesture || event.pointerId !== widgetGesture.pointerId) return;
    const bounds = workspace.getBoundingClientRect();
    const dx = event.clientX - widgetGesture.startX;
    const dy = event.clientY - widgetGesture.startY;
    if (widgetGesture.resizing) {
      const width = Math.max(190, Math.min(bounds.width - widgetGesture.left - 10, widgetGesture.width + dx));
      const height = Math.max(112, Math.min(bounds.height - widgetGesture.top - 10, widgetGesture.height + dy));
      card.style.width = `${width}px`;
      card.style.height = `${height}px`;
    } else {
      const maxLeft = Math.max(10, bounds.width - card.offsetWidth - 10);
      const maxTop = Math.max(10, bounds.height - card.offsetHeight - 10);
      card.style.left = `${Math.max(10, Math.min(widgetGesture.left + dx, maxLeft))}px`;
      card.style.top = `${Math.max(10, Math.min(widgetGesture.top + dy, maxTop))}px`;
    }
  });
  const finishWidgetGesture = event => {
    if (!widgetGesture || event.pointerId !== widgetGesture.pointerId) return;
    widgetGesture = null;
    card.classList.remove("is-moving", "is-resizing");
    saveWidgets();
  };
  card.addEventListener("pointerup", finishWidgetGesture);
  card.addEventListener("pointercancel", finishWidgetGesture);

  placedWidgets.appendChild(card);
  return card;
}

// Restore previously placed widgets
try {
  const savedWidgets = JSON.parse(localStorage.getItem(storageKey) || "[]");

  savedWidgets.forEach(item => {
    const restored = addWidget(item.kind, item.x, item.y, item.id);
    if (restored && Number.isFinite(item.width) && item.width > 0) restored.style.width = `${item.width}px`;
    if (restored && Number.isFinite(item.height) && item.height > 0) restored.style.height = `${item.height}px`;
    if (restored && Array.isArray(item.tasks)) queryAll(".task-line input", restored).forEach((input, index) => { input.checked = Boolean(item.tasks[index]); input.closest(".task-line")?.classList.toggle("is-complete", input.checked); });
  });
} catch {
  localStorage.removeItem(storageKey);
}


/* Widget interaction polish: tactile drag/resize and saved card dimensions. */
const widgetInteractionStyles = document.createElement("style");
widgetInteractionStyles.textContent = `
  .placed-widget { min-width: 190px; min-height: 112px; max-width: min(420px, calc(100% - 20px)); max-height: calc(100% - 20px); touch-action: none; user-select: none; }
  .placed-widget.is-moving, .placed-widget.is-resizing { z-index: 12; transition: none !important; box-shadow: 0 18px 42px rgba(0,0,0,.28), inset 0 1px rgba(255,255,255,.48); }
  .placed-widget .widget-close { z-index: 2; }
  .placed-widget .widget-resize { position:absolute; right:7px; bottom:7px; width:22px; height:22px; display:grid; place-items:center; border:0; border-radius:7px; color:rgba(255,255,255,.78); background:rgba(255,255,255,.10); cursor:nwse-resize; font-size:17px; line-height:1; touch-action:none; }
  .placed-widget .widget-resize:hover { background:rgba(255,255,255,.2); }
  .placed-widget .widget-content { min-width:0; }
  .placed-widget .task-line { display:flex; align-items:center; gap:8px; }
  .placed-widget .task-line input { accent-color:#d9efff; }
`;
document.head.appendChild(widgetInteractionStyles);

// Tray cards are always draggable
queryAll(".tray-card", widgetTray).forEach(card => {
  card.draggable = true;

  // Native HTML drag-and-drop is unavailable or awkward on phones.
  // A tap adds the selected widget to the centre of the visible workspace.
  card.addEventListener("click", () => {
    if (document.body.dataset.device !== "mobile") return;
    const bounds = workspace.getBoundingClientRect();
    const count = placedWidgets.children.length;
    const x = Math.max(10, Math.min(bounds.width / 2 - 96 + (count % 3) * 12, bounds.width - 205));
    const y = Math.max(10, Math.min(bounds.height / 2 - 55 + (count % 3) * 12, bounds.height - 125));
    if (addWidget(card.dataset.widget, x, y)) {
      saveWidgets();
      showToast(`${widgetInfo[card.dataset.widget].title} added.`);
      window.dispatchEvent(new CustomEvent("wippix:widget-added"));
    }
  });
});

widgetTray.addEventListener("dragstart", event => {
  const card = event.target.closest(".tray-card");
  if (!card) return;

  event.dataTransfer.setData("desktop-widget-kind", card.dataset.widget);
  event.dataTransfer.effectAllowed = "copy";
});

function getDropPosition(event) {
  const bounds = workspace.getBoundingClientRect();

  const x = Math.max(
    10,
    Math.min(event.clientX - bounds.left - 100, bounds.width - 220)
  );

  const y = Math.max(
    10,
    Math.min(event.clientY - bounds.top - 35, bounds.height - 145)
  );

  return { x, y };
}

workspace.addEventListener("dragover", event => {
  event.preventDefault();
  event.dataTransfer.dropEffect = "copy";
});

workspace.addEventListener("drop", event => {
  event.preventDefault();

  // Desktop shortcuts can be dropped anywhere on the wallpaper.
  const desktopIconId = event.dataTransfer.getData("desktop-icon-id");
  if (desktopIconId) {
    const icon = getDesktopIcons().find(item => item.dataset.desktopIcon === desktopIconId);
    if (icon) {
      const bounds = workspace.getBoundingClientRect();
      const x = Math.max(8, Math.min(event.clientX - bounds.left - icon.offsetWidth / 2, bounds.width - icon.offsetWidth - 8));
      const y = Math.max(8, Math.min(event.clientY - bounds.top - icon.offsetHeight / 2, bounds.height - icon.offsetHeight - 8));
      icon.style.left = `${x}px`;
      icon.style.top = `${y}px`;
      icon.style.right = "auto";
      saveDesktopIcons();
    }
    return;
  }

  const { x, y } = getDropPosition(event);

  // Moving an existing widget
  const widgetId = event.dataTransfer.getData("desktop-widget-id");

  if (widgetId) {
    const card = queryAll(".placed-widget", placedWidgets)
      .find(item => item.dataset.id === widgetId);

    if (card) {
      card.style.left = `${x}px`;
      card.style.top = `${y}px`;
      saveWidgets();
    }

    return;
  }

  // Adding a new widget from the tray
  const kind = event.dataTransfer.getData("desktop-widget-kind");

  if (kind && addWidget(kind, x, y)) {
    saveWidgets();
    showToast(`${widgetInfo[kind].title} added.`);
  }
});


// Desktop shortcuts: every shortcut (including dynamically pinned apps) shares
// the same pointer-drag and position-persistence implementation.
const desktopIconStorageKey = "desktop.desktop-icons.v1";
const getDesktopIcons = () => queryAll(".desktop-icon", workspace);

function saveDesktopIcons() {
  const positions = getDesktopIcons().map(icon => ({
    id: icon.dataset.desktopIcon,
    x: parseFloat(icon.style.left),
    y: parseFloat(icon.style.top)
  })).filter(item => item.id && Number.isFinite(item.x) && Number.isFinite(item.y));
  try { localStorage.setItem(desktopIconStorageKey, JSON.stringify(positions)); }
  catch (error) { console.warn("Could not save desktop icon positions.", error); }
}

function registerDesktopIconDrag(icon) {
  if (icon.dataset.dragRegistered === "true") return;
  icon.dataset.dragRegistered = "true";
  icon.dataset.desktopIcon = icon.dataset.desktopIcon || icon.dataset.open || icon.id || icon.dataset.pinnedApp || "desktop-icon";
  icon.draggable = false;
  icon.querySelectorAll("*").forEach(child => { if ("draggable" in child) child.draggable = false; });
  icon.addEventListener("dragstart", event => event.preventDefault(), true);

  let drag = null;

  const paint = () => {
    if (!drag || !drag.moved) return;
    drag.frame = 0;
    const bounds = drag.parent.getBoundingClientRect();
    const minX = bounds.left + 8, minY = bounds.top + 8;
    const maxX = Math.max(minX, bounds.right - drag.width - 8);
    const maxY = Math.max(minY, bounds.bottom - drag.height - 8);
    const x = Math.max(minX, Math.min(drag.startLeft + drag.dx, maxX));
    const y = Math.max(minY, Math.min(drag.startTop + drag.dy, maxY));
    icon.style.transform = `translate3d(${x - drag.startLeft}px, ${y - drag.startTop}px, 0)`;
    drag.finalX = x;
    drag.finalY = y;
  };

  const move = event => {
    if (!drag || event.pointerId !== drag.pointerId) return;
    const dx = event.clientX - drag.pointerX;
    const dy = event.clientY - drag.pointerY;
    if (!drag.moved && Math.hypot(dx, dy) < 4) return;
    drag.moved = true;
    icon.classList.add("desktop-icon-dragging");
    icon.style.willChange = "transform";
    drag.dx = dx;
    drag.dy = dy;
    if (!drag.frame) drag.frame = requestAnimationFrame(paint);
    event.preventDefault();
  };

  const finish = event => {
    if (!drag || event.pointerId !== drag.pointerId) return;
    const current = drag;
    drag = null;
    if (current.frame) cancelAnimationFrame(current.frame);
    if (current.moved) {
      const parentBounds = current.parent.getBoundingClientRect();
      const minX = parentBounds.left + 8, minY = parentBounds.top + 8;
      const maxX = Math.max(minX, parentBounds.right - current.width - 8);
      const maxY = Math.max(minY, parentBounds.bottom - current.height - 8);
      let x = Math.max(minX, Math.min(current.startLeft + current.dx, maxX));
      let y = Math.max(minY, Math.min(current.startTop + current.dy, maxY));
      if (localStorage.getItem("desktop.icon-snap") !== "off") { const grid = 24; x = Math.max(minX, Math.min(minX + Math.round((x - minX) / grid) * grid, maxX)); y = Math.max(minY, Math.min(minY + Math.round((y - minY) / grid) * grid, maxY)); }
      // Commit the exact position already shown by the drag transform. No grid
      // snap or left/top transition means the icon cannot jump on pointer-up.
      icon.style.left = `${x - parentBounds.left}px`;
      icon.style.top = `${y - parentBounds.top}px`;
      icon.style.right = "auto";
      icon.style.bottom = "auto";
      icon.style.transform = "none";
      icon.classList.remove("desktop-icon-dragging");
      icon.style.removeProperty("will-change");
      saveDesktopIcons();
      playUISound("pop");
      icon.dataset.suppressNextClick = "true";
      window.setTimeout(() => { delete icon.dataset.suppressNextClick; }, 350);
    }
    if (icon.hasPointerCapture?.(event.pointerId)) icon.releasePointerCapture(event.pointerId);
    window.removeEventListener("pointermove", move);
    window.removeEventListener("pointerup", finish);
    window.removeEventListener("pointercancel", finish);
  };

  icon.addEventListener("pointerdown", event => {
    if (event.button !== 0 || drag || event.target.closest("button[data-no-drag]")) return;
    const rect = icon.getBoundingClientRect();
    const parent = icon.parentElement;
    const parentBounds = parent.getBoundingClientRect();
    drag = {
      pointerId: event.pointerId,
      pointerX: event.clientX,
      pointerY: event.clientY,
      parent,
      startLeft: rect.left,
      startTop: rect.top,
      width: rect.width,
      height: rect.height,
      dx: 0,
      dy: 0,
      finalX: rect.left,
      finalY: rect.top,
      moved: false,
      frame: 0
    };
    // Normalize the original right/top anchored position once, then move only
    // with a compositor transform. The icon stays in its real desktop layer.
    icon.style.left = `${rect.left - parentBounds.left}px`;
    icon.style.top = `${rect.top - parentBounds.top}px`;
    icon.style.right = "auto";
    icon.style.bottom = "auto";
    icon.style.transition = "none";
    icon.setPointerCapture?.(event.pointerId);
    window.addEventListener("pointermove", move, { passive: false });
    window.addEventListener("pointerup", finish);
    window.addEventListener("pointercancel", finish);
  });

  icon.addEventListener("click", event => {
    if (icon.dataset.suppressNextClick === "true") {
      event.preventDefault();
      event.stopImmediatePropagation();
      delete icon.dataset.suppressNextClick;
    }
  }, true);
}

getDesktopIcons().forEach(registerDesktopIconDrag);
try {
  const savedPositions = JSON.parse(localStorage.getItem(desktopIconStorageKey) || "[]");
  savedPositions.forEach(item => {
    const icon = getDesktopIcons().find(candidate => candidate.dataset.desktopIcon === item.id);
    if (!icon || !Number.isFinite(item.x) || !Number.isFinite(item.y)) return;
    icon.style.left = `${item.x}px`;
    icon.style.top = `${item.y}px`;
    icon.style.right = "auto";
  });
} catch {
  localStorage.removeItem(desktopIconStorageKey);
}

// Recycling Bin: deleted widgets are recoverable until permanently cleared.
const trashStorageKey = "desktop.recycle-bin.v1";
let recycledWidgets = [];
try { recycledWidgets = JSON.parse(localStorage.getItem(trashStorageKey) || "[]"); }
catch { recycledWidgets = []; }
function saveTrash() {
  try { localStorage.setItem(trashStorageKey, JSON.stringify(recycledWidgets)); }
  catch (error) { console.warn("Could not save Recycling Bin.", error); }
}
function recycleWidget(card) {
  if (!card) return;
  playUISound("close");
  if (card._focusInterval) clearInterval(card._focusInterval);
  recycledWidgets.push({
    id: card.dataset.id,
    kind: card.dataset.kind,
    x: parseFloat(card.style.left) || 0,
    y: parseFloat(card.style.top) || 0,
    width: Number.parseFloat(card.style.width) || 0,
    height: Number.parseFloat(card.style.height) || 0,
    tasks: queryAll(".task-line input", card).map(input => input.checked),
    recycledAt: Date.now()
  });
  card.classList.add("recycling-out");
  saveTrash();
  setTimeout(() => {
    card.remove();
    saveWidgets();
  }, 260);
  showToast("Moved to Recycling Bin.");
}
function openRecycleBin(event) {
  if (appWindowBusy) return;
  const alreadyOpen = !appBackdrop.hidden && activeAppName === "Recycling Bin";
  activeAppName = "Recycling Bin";
  appOriginElement = event?.currentTarget || appOriginElement || $("#dockBinButton");
  appIsMinimized = false;
  appWindow.style.setProperty("--window-drag-x", "0px");
  appWindow.style.setProperty("--window-drag-y", "0px");
  appTitle.textContent = "Recycling Bin";

  if (!recycledWidgets.length) {
    appContent.innerHTML = '<div class="bin-empty"><span>♲</span><h3>Bin is empty</h3><p>Items you remove from the desktop will appear here.</p><div id="windowsRecycleSection"></div></div>';
  } else {
    appContent.innerHTML = `
      <div class="bin-toolbar"><span>${recycledWidgets.length} item${recycledWidgets.length === 1 ? "" : "s"}</span><button type="button" id="emptyBinButton">Empty Bin</button></div>
      <div id="windowsRecycleSection"></div>
      <div class="bin-items">${recycledWidgets.map((item,index) => {
        const title = widgetInfo[item.kind]?.title || "Widget";
        return `<div class="bin-item"><span class="bin-item-icon">▤</span><span><strong>${title}</strong><small>Desktop widget</small></span><button type="button" data-restore-bin="${index}">Restore</button></div>`;
      }).join("")}</div>`;
    $("#emptyBinButton").addEventListener("click", () => {
      recycledWidgets = [];
      saveTrash();
      openRecycleBin();
      showToast("Recycling Bin emptied.");
    });
    queryAll(".bin-item [data-restore-bin]").forEach(button => button.addEventListener("click", () => {
      const index = Number(button.dataset.restoreBin);
      const item = recycledWidgets[index];
      if (!item) return;
      const restored = addWidget(item.kind, item.x, item.y, item.id);
      if (restored && item.width > 0) restored.style.width = `${item.width}px`;
      if (restored && item.height > 0) restored.style.height = `${item.height}px`;
      if (restored && Array.isArray(item.tasks)) queryAll(".task-line input", restored).forEach((input, taskIndex) => { input.checked = Boolean(item.tasks[taskIndex]); input.closest(".task-line")?.classList.toggle("is-complete", input.checked); });
      recycledWidgets.splice(index, 1);
      saveTrash();
      saveWidgets();
      openRecycleBin();
      showToast("Widget restored to desktop.");
    }));
  }

  const winBinSection = $("#windowsRecycleSection");
  if (winBinSection && windowsBridge && typeof windowsBridge.GetRecycleBinStatusJson === "function") {
    Promise.resolve(windowsBridge.GetRecycleBinStatusJson()).then(raw => {
      if (!winBinSection.isConnected) return;
      const info = JSON.parse(raw || "{}");
      if (!info.available) return;
      const mb = (Number(info.sizeBytes || 0) / (1024 * 1024)).toFixed(1);
      winBinSection.innerHTML = `<div class="bin-toolbar"><span>Windows Recycle Bin: ${info.itemCount} item${info.itemCount === 1 ? "" : "s"} (${mb} MB)</span><div><button type="button" id="openWindowsBinBtn">Open in Explorer</button> <button type="button" id="emptyWindowsBinBtn"${info.itemCount ? "" : " disabled"}>Empty Windows Bin</button></div></div>`;
      $("#openWindowsBinBtn")?.addEventListener("click", () => windowsBridge.OpenWindowsRecycleBin?.());
      $("#emptyWindowsBinBtn")?.addEventListener("click", async () => {
        if (!window.confirm("Permanently delete all items in the Windows Recycle Bin?")) return;
        const ok = await windowsBridge.EmptyWindowsRecycleBin?.();
        showToast(ok ? "Windows Recycle Bin emptied." : "Could not empty Windows Recycle Bin.");
        openRecycleBin();
      });
    }).catch(() => {});
  }

  if (!alreadyOpen) playWindowArrival(appOriginElement);
}
$("#recycleBin")?.addEventListener("click", openRecycleBin);
$("#dockBinButton").addEventListener("click", openRecycleBin);
$("#recycleBin")?.addEventListener("dragover", event => {
  event.preventDefault();
  event.dataTransfer.dropEffect = "move";
});
$("#recycleBin")?.addEventListener("drop", event => {
  event.preventDefault();
  const id = event.dataTransfer.getData("desktop-widget-id");
  const card = queryAll(".placed-widget", placedWidgets).find(item => item.dataset.id === id);
  if (card) recycleWidget(card);
});

// Widget sidebar hide/show controls, with an animated compact desktop state.
const hideWidgetsButton = $("#hideWidgetsButton");
const showWidgetsButton = $("#showWidgetsButton");

function fitPlacedWidgetsToWorkspace(horizontalShift = 0) {
  const bounds = workspace.getBoundingClientRect();
  const margin = 10;

  queryAll(".placed-widget", placedWidgets).forEach(card => {
    const savedLeft = Number.parseFloat(card.style.left);
    const savedTop = Number.parseFloat(card.style.top);
    const currentLeft = Number.isFinite(savedLeft) ? savedLeft : margin;
    const currentTop = Number.isFinite(savedTop) ? savedTop : margin;
    const maxLeft = Math.max(margin, bounds.width - card.offsetWidth - margin);
    const maxTop = Math.max(margin, bounds.height - card.offsetHeight - margin);

    const nextLeft = Math.max(margin, Math.min(currentLeft + horizontalShift, maxLeft));
    const nextTop = Math.max(margin, Math.min(currentTop, maxTop));
    card.style.left = `${nextLeft}px`;
    card.style.top = `${nextTop}px`;
  });

  saveWidgets();
}

function fitDesktopIconsToWorkspace() {
  const iconLayer = $(".desktop-icons", workspace);
  if (!iconLayer) return;
  const bounds = iconLayer.getBoundingClientRect();
  const margin = 8;

  getDesktopIcons().forEach(icon => {
    const visualRect = icon.getBoundingClientRect();
    const savedLeft = Number.parseFloat(icon.style.left);
    const savedTop = Number.parseFloat(icon.style.top);
    // Icon coordinates are local to the desktop layer. Keep them there when
    // the widget sidebar animates; only clamp if the workspace truly gets smaller.
    const desiredLeft = Number.isFinite(savedLeft) ? savedLeft : visualRect.left - bounds.left;
    const desiredTop = Number.isFinite(savedTop) ? savedTop : visualRect.top - bounds.top;

    const maxLeft = Math.max(margin, bounds.width - icon.offsetWidth - margin);
    const maxTop = Math.max(margin, bounds.height - icon.offsetHeight - margin);
    icon.style.left = `${Math.max(margin, Math.min(desiredLeft, maxLeft))}px`;
    icon.style.top = `${Math.max(margin, Math.min(desiredTop, maxTop))}px`;
    icon.style.right = "auto";
    icon.style.transform = "none";
  });

  saveDesktopIcons();
}

const desktopShell = $(".desktop-shell");
let pendingSidebarLayoutFit = null;

function afterSidebarLayoutTransition(callback) {
  if (pendingSidebarLayoutFit) {
    desktopShell.removeEventListener("transitionend", pendingSidebarLayoutFit.onEnd);
    clearTimeout(pendingSidebarLayoutFit.timeout);
    pendingSidebarLayoutFit = null;
  }

  const finish = () => {
    if (!pendingSidebarLayoutFit) return;
    desktopShell.removeEventListener("transitionend", pendingSidebarLayoutFit.onEnd);
    clearTimeout(pendingSidebarLayoutFit.timeout);
    pendingSidebarLayoutFit = null;
    callback();
  };

  const onEnd = event => {
    if (event.target !== desktopShell || event.propertyName !== "grid-template-columns") return;
    finish();
  };

  const timeout = window.setTimeout(finish, 850);
  pendingSidebarLayoutFit = { onEnd, timeout };
  desktopShell.addEventListener("transitionend", onEnd);
}

function setWidgetsHidden(hidden) {
  playUISound(hidden ? "close" : "open");
  const previousWorkspaceLeft = workspace.getBoundingClientRect().left;

  document.body.classList.toggle("widgets-hidden", hidden);
  hideWidgetsButton.setAttribute("aria-expanded", String(!hidden));
  showWidgetsButton.setAttribute("aria-hidden", String(!hidden));

  afterSidebarLayoutTransition(() => {
    const nextWorkspaceLeft = workspace.getBoundingClientRect().left;
    fitPlacedWidgetsToWorkspace(previousWorkspaceLeft - nextWorkspaceLeft);
    fitDesktopIconsToWorkspace();
  });
}

hideWidgetsButton.addEventListener("click", () => setWidgetsHidden(true));
showWidgetsButton.addEventListener("click", () => setWidgetsHidden(false));

let widgetResizeFrame = 0;
window.addEventListener("resize", () => {
  if (widgetResizeFrame) cancelAnimationFrame(widgetResizeFrame);
  widgetResizeFrame = requestAnimationFrame(() => {
    widgetResizeFrame = 0;
    fitPlacedWidgetsToWorkspace();
    fitDesktopIconsToWorkspace();
  });
});

// Connectivity and status are read from the Windows session in the installed desktop host.
const wifiButton = $("#wifiButton");
const bluetoothStatusButton = $("#bluetoothStatusButton");
const networkStatusIsland = $("#networkStatusIsland");
const controlWifiToggle = $("#controlWifiToggle");
const controlCentreButton = $("#controlCentreButton");
const controlCentre = $("#controlCentre");
const windowsBridge = window.chrome?.webview?.hostObjects?.wippixSystem;
let nativeSystemStatus = null;

function openWindowsSettingsPage(page) {
  if (!windowsBridge) {
    showToast("Real Windows controls are available in the installed Wippix desktop.");
    return;
  }
  try { windowsBridge.OpenWindowsSettings(page); }
  catch { showToast("Windows Settings could not be opened."); }
}

async function refreshWindowsSystemStatus() {
  if (!windowsBridge) return;
  try {
    nativeSystemStatus = JSON.parse(await windowsBridge.GetSystemStatusJson());
    const wifiConnected = !!(nativeSystemStatus.wifiConnected || nativeSystemStatus.ethernetConnected);
    wifiButton.classList.toggle("is-disabled", !wifiConnected);
    wifiButton.setAttribute("aria-label", wifiConnected ? "Open network settings — connected" : "Open network settings — disconnected");
    wifiButton.title = wifiConnected ? "Network connected · Open settings" : "Not connected · Open settings";
    networkStatusIsland.classList.toggle("is-empty", !wifiConnected);
    const language = nativeSystemStatus.inputLanguage || nativeSystemStatus.locale || "—";
    const languageNode = $("#windowsLanguage");
    if (languageNode) languageNode.textContent = language.split("-")[0].toUpperCase();
    if ($("#dockLanguage")) $("#dockLanguage").textContent = language.split("-")[0].toUpperCase();
    const dockBatteryNode = $("#dockBattery");
    if (dockBatteryNode) {
      dockBatteryNode.hidden = !nativeSystemStatus.hasBattery;
      dockBatteryNode.innerHTML = nativeSystemStatus.hasBattery ? '<svg class="battery-status-icon" viewBox="0 0 28 16" aria-hidden="true"><rect x="1" y="2" width="23" height="12" rx="3" fill="none" stroke="currentColor" stroke-width="1.6"/><path d="M26 6v4" stroke="currentColor" stroke-width="2" stroke-linecap="round"/><rect x="3.5" y="4.5" width="' + Math.max(1, Math.min(18, 18 * nativeSystemStatus.batteryPercent / 100)) + '" height="7" rx="1.4" fill="currentColor"/></svg><span>' + nativeSystemStatus.batteryPercent + '%</span>' : "";
    }
    const batteryNode = $("#windowsBattery");
    if (batteryNode) {
      batteryNode.hidden = !nativeSystemStatus.hasBattery;
      batteryNode.innerHTML = nativeSystemStatus.hasBattery
        ? '<svg class="battery-status-icon" viewBox="0 0 28 16" aria-hidden="true"><rect x="1" y="2" width="23" height="12" rx="3" fill="none" stroke="currentColor" stroke-width="1.6"/><path d="M26 6v4" stroke="currentColor" stroke-width="2" stroke-linecap="round"/><rect x="3.5" y="4.5" width="' + Math.max(1, Math.min(18, 18 * nativeSystemStatus.batteryPercent / 100)) + '" height="7" rx="1.4" fill="currentColor"/></svg><span>' + (nativeSystemStatus.batteryCharging ? '⚡ ' : '') + nativeSystemStatus.batteryPercent + '%</span>'
        : "";
      batteryNode.title = nativeSystemStatus.hasBattery
        ? "Windows battery · " + nativeSystemStatus.batteryPercent + "%"
        : "";
    }
    $("#controlWifiLabel").textContent = wifiConnected ? "Connected" : "Not connected";
    $("#bluetoothLabel").textContent = "Manage in Windows";
    controlWifiToggle.classList.toggle("active", wifiConnected);
    controlWifiToggle.setAttribute("aria-pressed", String(wifiConnected));
    $("#bluetoothToggle").classList.remove("active");
    $("#bluetoothToggle").setAttribute("aria-pressed", "false");
    $("#lockStatusBar")?.classList.toggle("is-empty", !wifiConnected);
    if (typeof nativeSystemStatus.masterVolumePercent === "number" &&
        performance.now() - lastSoundInputAt > 1500) {
      const vol = Math.max(0, Math.min(100, nativeSystemStatus.masterVolumePercent));
      soundSlider.value = String(vol);
      soundSlider.style.setProperty("--sound-level", vol + "%");
    }
    if (nativeSystemStatus.brightnessSupported === true &&
        typeof nativeSystemStatus.brightnessPercent === "number" &&
        performance.now() - lastBrightnessInputAt > 1500) {
      const level = Math.max(35, Math.min(100, nativeSystemStatus.brightnessPercent));
      brightnessSlider.value = String(level);
      document.documentElement.style.setProperty("--desktop-brightness", "1");
      document.documentElement.style.setProperty("--desktop-dim-overlay", "0");
    }
  } catch {
    showToast("Windows system status could not be read.");
  }
}

wifiButton.addEventListener("click", event => {
  if (window.WippixSpotlight?.openNetworkPopover) {
    event.stopPropagation();
    window.WippixSpotlight.openNetworkPopover();
    return;
  }
  openWindowsSettingsPage("network");
});
$("#dockWifiButton")?.addEventListener("click", () => openWindowsSettingsPage("network"));
$("#dockBluetoothButton")?.addEventListener("click", () => openWindowsSettingsPage("bluetooth"));
$("#dockPowerButton")?.addEventListener("click", () => $("#brandButton").click());
$("#dockClockButton")?.addEventListener("click", () => openWindowsSettingsPage("time"));
document.addEventListener("click", event => {
  const shortcut = event.target.closest("[data-windows-setting]");
  if (shortcut) openWindowsSettingsPage(shortcut.dataset.windowsSetting);
});
bluetoothStatusButton.addEventListener("click", () => openWindowsSettingsPage("bluetooth"));
controlWifiToggle.addEventListener("click", () => openWindowsSettingsPage("wifi"));
$("#bluetoothToggle").addEventListener("click", () => openWindowsSettingsPage("bluetooth"));
$("#lockWifiToggle").addEventListener("click", () => openWindowsSettingsPage("wifi"));
$("#lockBluetoothToggle").addEventListener("click", () => openWindowsSettingsPage("bluetooth"));
refreshWindowsSystemStatus();
window.setInterval(refreshWindowsSystemStatus, 10000);
controlCentreButton.addEventListener("click", event => {
  event.stopPropagation();
  const opening = controlCentre.hidden;
  playUISound(opening ? "open" : "close");
  controlCentre.hidden = !opening;
  controlCentreButton.setAttribute("aria-expanded", String(opening));
});
controlCentre.addEventListener("click", event => event.stopPropagation());
document.addEventListener("click", event => {
  if (!controlCentre.hidden && !controlCentre.contains(event.target) && event.target !== controlCentreButton) {
    controlCentre.hidden = true;
    controlCentreButton.setAttribute("aria-expanded", "false");
  }
});
const brightnessSlider = $("#brightnessSlider"), soundSlider = $("#soundSlider");
const brightnessPercentLabel = $("#brightnessPercentLabel"), soundPercentLabel = $("#soundPercentLabel");
let lastBrightnessInputAt = 0;
let lastSoundInputAt = 0;
function getBridge() { return window.chrome?.webview?.hostObjects?.wippixSystem || null; }
function updateSliderVisual(slider, value, labelEl) {
  const min = Number(slider.min || 0), max = Number(slider.max || 100);
  const pct = Math.max(0, Math.min(100, ((Number(value) - min) / Math.max(1, max - min)) * 100));
  slider.style.setProperty("--range-fill", pct.toFixed(1) + "%");
  if (labelEl) labelEl.textContent = Math.round(Number(value)) + "%";
}
let brightnessSyncTimer = 0;
let pendingBrightnessLevel = null;
let soundSyncTimer = 0;
let pendingSoundLevel = null;

function flushNativeBrightness() {
  brightnessSyncTimer = 0;
  if (pendingBrightnessLevel === null) return;
  const val = Math.round(pendingBrightnessLevel);
  pendingBrightnessLevel = null;
  const host = getBridge();
  if (host && typeof host.SetBrightnessPercent === "function") {
    try { host.SetBrightnessPercent(val); } catch {}
  }
}

function flushNativeSound() {
  soundSyncTimer = 0;
  if (pendingSoundLevel === null) return;
  const val = Math.round(pendingSoundLevel);
  pendingSoundLevel = null;
  const host = getBridge();
  if (host && typeof host.SetMasterVolumePercent === "function") {
    try { host.SetMasterVolumePercent(val); } catch {}
  }
}

function applyDesktopBrightness(value, syncWindows = false){
  const level=Math.max(10,Math.min(100,Number(value)||100));
  updateSliderVisual(brightnessSlider, level, brightnessPercentLabel);
  // Apply instant 0ms live visual brightness feedback while throttling slow DDC/CI hardware calls.
  document.documentElement.style.setProperty("--desktop-brightness",String(Math.max(0.35, level/100)));
  document.documentElement.style.setProperty("--desktop-dim-overlay",String((100-level)/100*.48));
  if (syncWindows) {
    pendingBrightnessLevel = level;
    if (!brightnessSyncTimer) {
      brightnessSyncTimer = window.setTimeout(flushNativeBrightness, 90);
    }
  }
}
function applyDesktopSound(value, syncWindows = false){
  const level=Math.max(0,Math.min(100,Number(value)||0));
  updateSliderVisual(soundSlider, level, soundPercentLabel);
  document.querySelectorAll("audio, video").forEach(media=>{media.volume=level/100;});
  soundSlider.style.setProperty("--sound-level",level+"%");
  if (syncWindows) {
    pendingSoundLevel = level;
    if (!soundSyncTimer) {
      soundSyncTimer = window.setTimeout(flushNativeSound, 70);
    }
  }
}
async function syncLiveControlCentreSliders() {
  const host = getBridge();
  if (!host) return;
  try {
    const raw = typeof host.GetLiveAudioBrightnessJson === "function"
      ? await host.GetLiveAudioBrightnessJson()
      : await host.GetSystemStatusJson?.();
    const live = JSON.parse(raw || "{}");
    if (typeof live.masterVolumePercent === "number" && performance.now() - lastSoundInputAt > 800) {
      soundSlider.value = String(live.masterVolumePercent);
      updateSliderVisual(soundSlider, live.masterVolumePercent, soundPercentLabel);
    }
    if (live.brightnessSupported && typeof live.brightnessPercent === "number" && performance.now() - lastBrightnessInputAt > 800) {
      if (nativeSystemStatus) nativeSystemStatus.brightnessSupported = true;
      brightnessSlider.value = String(Math.max(10, live.brightnessPercent));
      updateSliderVisual(brightnessSlider, live.brightnessPercent, brightnessPercentLabel);
    }
  } catch {}
}
controlCentreButton.addEventListener("click", () => {
  if (!controlCentre.hidden) syncLiveControlCentreSliders();
});
brightnessSlider.value=localStorage.getItem("desktop.brightness")||"100";soundSlider.value=localStorage.getItem("desktop.sound")||"72";applyDesktopBrightness(brightnessSlider.value, false);applyDesktopSound(soundSlider.value, false);
brightnessSlider.addEventListener("input",event=>{lastBrightnessInputAt=performance.now();applyDesktopBrightness(event.target.value, true);localStorage.setItem("desktop.brightness",event.target.value);});
brightnessSlider.addEventListener("change",flushNativeBrightness);
soundSlider.addEventListener("input",event=>{lastSoundInputAt=performance.now();applyDesktopSound(event.target.value, true);localStorage.setItem("desktop.sound",event.target.value);});
soundSlider.addEventListener("change",flushNativeSound);

// Real in-place Control Centre tiles (no redirecting to Windows Settings)
(() => {
  const themeBtn = $("#controlThemeToggle"), themeLabel = $("#controlThemeLabel");
  const dndBtn = $("#controlDndToggle"), dndLabel = $("#controlDndLabel");
  const muteBtn = $("#controlMuteToggle"), muteLabel = $("#controlMuteLabel");
  const iconsBtn = $("#controlIconsToggle"), iconsLabel = $("#controlIconsLabel");
  const nightBtn = $("#controlNightShiftToggle"), nightLabel = $("#controlNightShiftLabel");
  const todBtn = $("#controlTodToggle"), todLabel = $("#controlTodLabel");

  function syncControlTiles() {
    const isLight = document.body.classList.contains("theme-light");
    if (themeBtn) { themeBtn.classList.toggle("active", !isLight); themeBtn.setAttribute("aria-pressed", String(!isLight)); }
    if (themeLabel) themeLabel.textContent = isLight ? "Light" : "Dark";

    const dnd = localStorage.getItem("desktop.dnd.v1") === "1";
    document.body.classList.toggle("wippix-dnd-active", dnd);
    if (dndBtn) { dndBtn.classList.toggle("active", dnd); dndBtn.setAttribute("aria-pressed", String(dnd)); }
    if (dndLabel) dndLabel.textContent = dnd ? "On" : "Off";

    const iconsHidden = $(".desktop-icons")?.classList.contains("desktop-icons-hidden") || false;
    if (iconsBtn) { iconsBtn.classList.toggle("active", !iconsHidden); iconsBtn.setAttribute("aria-pressed", String(!iconsHidden)); }
    if (iconsLabel) iconsLabel.textContent = iconsHidden ? "Hidden" : "Shown";

    const night = localStorage.getItem("desktop.night-shift.v1") === "1";
    document.body.classList.toggle("wippix-night-shift", night);
    if (nightBtn) { nightBtn.classList.toggle("active", night); nightBtn.setAttribute("aria-pressed", String(night)); }
    if (nightLabel) nightLabel.textContent = night ? "Warm" : "Off";

    const todOn = localStorage.getItem("desktop.tod-tint.v1") !== "off";
    if (todBtn) { todBtn.classList.toggle("active", todOn); todBtn.setAttribute("aria-pressed", String(todOn)); }
    if (todLabel) todLabel.textContent = todOn ? "On" : "Off";
  }

  themeBtn?.addEventListener("click", () => {
    const nextLight = !document.body.classList.contains("theme-light");
    document.body.classList.toggle("theme-light", nextLight);
    try {
      const s = JSON.parse(localStorage.getItem("desktop.setup.v1") || "{}");
      s.theme = nextLight ? "light" : "dark";
      localStorage.setItem("desktop.setup.v1", JSON.stringify(s));
    } catch {}
    syncControlTiles();
  });

  dndBtn?.addEventListener("click", () => {
    const next = localStorage.getItem("desktop.dnd.v1") !== "1";
    try { localStorage.setItem("desktop.dnd.v1", next ? "1" : "0"); } catch {}
    syncControlTiles();
  });

  let mutedState = false;
  muteBtn?.addEventListener("click", () => {
    mutedState = !mutedState;
    muteBtn.classList.toggle("active", mutedState);
    muteBtn.setAttribute("aria-pressed", String(mutedState));
    if (muteLabel) muteLabel.textContent = mutedState ? "Muted" : "Sound On";
    try { getBridge()?.SetMasterMute?.(mutedState); } catch {}
  });

  iconsBtn?.addEventListener("click", () => {
    const layer = $(".desktop-icons");
    if (!layer) return;
    const hide = !layer.classList.contains("desktop-icons-hidden");
    layer.classList.toggle("desktop-icons-hidden", hide);
    try {
      localStorage.setItem("desktop.icons-hidden", String(hide));
      localStorage.setItem("desktop.icon-placement.v1", hide ? "hidden" : "left");
    } catch {}
    syncControlTiles();
  });

  nightBtn?.addEventListener("click", () => {
    const next = localStorage.getItem("desktop.night-shift.v1") !== "1";
    try { localStorage.setItem("desktop.night-shift.v1", next ? "1" : "0"); } catch {}
    syncControlTiles();
  });

  todBtn?.addEventListener("click", () => {
    const next = localStorage.getItem("desktop.tod-tint.v1") === "off";
    window.WippixWindowsSync?.setTimeOfDayTint?.(next);
    syncControlTiles();
  });

  $("#ccQuickShot")?.addEventListener("click", () => {
    controlCentre.hidden = true;
    window.WippixSpotlight?.triggerScreenshot?.("snip");
  });
  $("#ccQuickMission")?.addEventListener("click", () => {
    controlCentre.hidden = true;
    window.WippixSpotlight?.openMissionControl?.();
  });
  $("#ccQuickLock")?.addEventListener("click", () => {
    controlCentre.hidden = true;
    window.openCometLockScreen?.();
  });

  controlCentreButton.addEventListener("click", () => {
    if (!controlCentre.hidden) syncControlTiles();
  });
  syncControlTiles();
})();

// Top-left Windows 11-style background/tray apps arrow popover.
const backgroundAppsButton = $("#backgroundAppsButton");
const backgroundAppsPanel = $("#backgroundAppsPanel");
const backgroundAppsList = $("#backgroundAppsList");
async function renderBackgroundApps(forceRefresh = false) {
  if (!backgroundAppsList) return;
  const host = getBridge();
  if (!host || typeof host.GetBackgroundAppsJson !== "function") {
    backgroundAppsList.innerHTML = '<p class="background-apps-empty">Background app monitoring is available in the installed Wippix desktop.</p>';
    return;
  }
  try {
    if (forceRefresh && typeof host.RefreshBackgroundApps === "function") host.RefreshBackgroundApps();
    const items = JSON.parse(await host.GetBackgroundAppsJson()) || [];
    if (!items.length) {
      backgroundAppsList.innerHTML = '<p class="background-apps-empty">No background apps detected right now.</p>';
      return;
    }
    backgroundAppsList.replaceChildren();
    for (const item of items) {
      const row = document.createElement("div");
      row.className = "background-app-row";
      const iconWrap = document.createElement("span");
      iconWrap.className = "background-app-icon";
      if (item.icon) {
        const img = document.createElement("img");
        img.src = item.icon;
        img.alt = "";
        img.onerror = () => { img.remove(); iconWrap.textContent = String(item.name || "A").slice(0, 1).toUpperCase(); };
        iconWrap.append(img);
      } else {
        iconWrap.textContent = String(item.name || "A").slice(0, 1).toUpperCase();
      }
      const meta = document.createElement("div");
      meta.className = "background-app-meta";
      const strong = document.createElement("strong");
      strong.textContent = item.name;
      const small = document.createElement("small");
      small.textContent = item.memoryMb + " MB";
      meta.append(strong, small);
      const endBtn = document.createElement("button");
      endBtn.type = "button";
      endBtn.className = "background-app-end";
      endBtn.textContent = "End";
      endBtn.title = "End " + item.name;
      endBtn.addEventListener("click", async () => {
        try {
          const ok = await host.EndBackgroundProcess?.(item.pid);
          showToast(ok ? item.name + " ended." : "Could not end " + item.name + ".");
          window.setTimeout(() => renderBackgroundApps(true), 450);
        } catch { showToast("Could not end " + item.name + "."); }
      });
      row.append(iconWrap, meta, endBtn);
      backgroundAppsList.append(row);
    }
  } catch {
    backgroundAppsList.innerHTML = '<p class="background-apps-empty">Could not read background apps.</p>';
  }
}
backgroundAppsButton?.addEventListener("click", event => {
  event.stopPropagation();
  const opening = backgroundAppsPanel.hidden;
  backgroundAppsPanel.hidden = !opening;
  backgroundAppsButton.setAttribute("aria-expanded", String(opening));
  backgroundAppsButton.classList.toggle("is-open", opening);
  playUISound(opening ? "open" : "close");
  if (opening) renderBackgroundApps(true);
});
$("#refreshBackgroundApps")?.addEventListener("click", () => renderBackgroundApps(true));
backgroundAppsPanel?.addEventListener("click", event => event.stopPropagation());
document.addEventListener("click", event => {
  if (backgroundAppsPanel && !backgroundAppsPanel.hidden && !backgroundAppsPanel.contains(event.target) && event.target !== backgroundAppsButton) {
    backgroundAppsPanel.hidden = true;
    backgroundAppsButton?.setAttribute("aria-expanded", "false");
    backgroundAppsButton?.classList.remove("is-open");
  }
});

// Persistent Windows apps pinned directly onto the Wippix desktop wallpaper.
const desktopPinnedAppsKey = "desktop.pinned-windows-apps.v1";
function readDesktopPinnedApps() {
  try {
    const parsed = JSON.parse(localStorage.getItem(desktopPinnedAppsKey) || "[]");
    return Array.isArray(parsed) ? parsed : [];
  } catch { return []; }
}
function saveDesktopPinnedApps(list) {
  try { localStorage.setItem(desktopPinnedAppsKey, JSON.stringify(list)); } catch {}
}
function toggleDesktopPinnedApp(app) {
  if (!app?.id) return false;
  const list = readDesktopPinnedApps();
  const idx = list.findIndex(item => item.id === app.id);
  if (idx >= 0) {
    list.splice(idx, 1);
    saveDesktopPinnedApps(list);
    renderDesktopPinnedWindowsApps();
    showToast(app.name + " unpinned from desktop.");
    return false;
  }
  list.push({ id: app.id, name: app.name, icon: app.icon || "" });
  saveDesktopPinnedApps(list);
  renderDesktopPinnedWindowsApps();
  showToast(app.name + " pinned to desktop.");
  return true;
}
function renderDesktopPinnedWindowsApps() {
  const layer = $(".desktop-icons");
  if (!layer) return;
  layer.querySelectorAll(".desktop-pinned-windows-app").forEach(node => node.remove());
  const catalogById = new Map((window.WippixWindowsApps?.list?.() || []).map(a => [a.id, a]));
  const items = readDesktopPinnedApps();
  items.forEach((entry, index) => {
    const live = catalogById.get(entry.id) || entry;
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "desktop-icon desktop-pinned-windows-app";
    btn.dataset.desktopWindowsAppId = live.id;
    btn.style.left = (16 + Math.floor(index / 6) * 102) + "px";
    btn.style.top = (16 + (index % 6) * 98) + "px";
    btn.title = live.name + " · Right-click to unpin from desktop";
    const art = document.createElement("span");
    art.className = "pinned-app-art";
    if (live.icon) {
      const img = document.createElement("img");
      img.src = live.icon;
      img.alt = "";
      img.draggable = false;
      img.onerror = () => { img.remove(); art.textContent = String(live.name || "A").slice(0, 1).toUpperCase(); };
      art.append(img);
    } else {
      art.textContent = String(live.name || "A").slice(0, 1).toUpperCase();
    }
    const label = document.createElement("span");
    label.className = "desktop-icon-label";
    label.textContent = live.name;
    btn.append(art, label);
    btn.addEventListener("click", async () => {
      try {
        if (window.WippixWindowsApps?.launch) await window.WippixWindowsApps.launch(live.id);
        else await getBridge()?.LaunchInstalledApp?.(live.id);
      } catch (err) {
        showToast("Could not open " + live.name + ": " + (err?.message || "Unavailable"));
      }
    });
    btn.addEventListener("contextmenu", event => {
      event.preventDefault();
      event.stopPropagation();
      toggleDesktopPinnedApp(live);
    });
    layer.append(btn);
  });
}
window.WippixDesktopPins = { list: readDesktopPinnedApps, toggle: toggleDesktopPinnedApp, render: renderDesktopPinnedWindowsApps };
window.addEventListener("wippix:apps-ready", renderDesktopPinnedWindowsApps);
window.setTimeout(renderDesktopPinnedWindowsApps, 600);

// Edit now only controls the visual editing state
editButton.addEventListener("click", () => {
  const editing = document.body.classList.toggle("editing");
  playUISound(editing ? "toggle" : "click");

  editButton.setAttribute("aria-pressed", String(editing));
  editButton.textContent = editing ? "Done" : "Edit";

  showToast(editing ? "Desktop editing enabled." : "Desktop editing finished.");
});

// In-page apps
const appBackdrop = $("#appWindowBackdrop");
const appTitle = $("#appWindowTitle");
const appContent = $("#appWindowContent");
const appWindow = $(".app-window");
let activeAppName = null;
let appOriginElement = null;
let appIsMinimized = false;
let appWindowBusy = false;

let windowDrag = null;
let windowDragFrame = 0;
const appWindowHeader = $(".app-window-header");
function applyPendingWindowDragPosition() {
  if (!windowDrag || !windowDrag.hasPendingPosition) return;
  appWindow.style.setProperty("--window-drag-x", `${windowDrag.pendingX}px`);
  appWindow.style.setProperty("--window-drag-y", `${windowDrag.pendingY}px`);
  windowDrag.hasPendingPosition = false;
}
appWindowHeader.addEventListener("pointerdown", event => {
  if (event.button !== 0 || appWindow.classList.contains("is-maximized")) return;
  if (event.target.closest("button, input, textarea, select, a")) return;
  const rect = appWindow.getBoundingClientRect();
  windowDrag = { pointerId: event.pointerId, startX: event.clientX, startY: event.clientY, left: rect.left, top: rect.top, width: rect.width, height: rect.height, baseX: parseFloat(appWindow.style.getPropertyValue("--window-drag-x")) || 0, baseY: parseFloat(appWindow.style.getPropertyValue("--window-drag-y")) || 0, moved: false };
  appWindowHeader.setPointerCapture(event.pointerId);
  appWindowHeader.classList.add("is-dragging");
  event.preventDefault();
});
appWindowHeader.addEventListener("pointermove", event => {
  if (!windowDrag || event.pointerId !== windowDrag.pointerId) return;
  const dx = event.clientX - windowDrag.startX, dy = event.clientY - windowDrag.startY;
  if (Math.hypot(dx, dy) < 3 && !windowDrag.moved) return;
  windowDrag.moved = true;
  const margin = 12;
  const minX = margin - windowDrag.left, maxX = window.innerWidth - margin - windowDrag.width - windowDrag.left;
  const minY = margin - windowDrag.top, maxY = window.innerHeight - margin - windowDrag.height - windowDrag.top;
  const nextX = Math.max(minX, Math.min(maxX, windowDrag.baseX + dx));
  const nextY = Math.max(minY, Math.min(maxY, windowDrag.baseY + dy));
  windowDrag.pendingX = nextX;
  windowDrag.pendingY = nextY;
  windowDrag.hasPendingPosition = true;
  if (!windowDragFrame) {
    windowDragFrame = requestAnimationFrame(() => {
      windowDragFrame = 0;
      applyPendingWindowDragPosition();
    });
  }
});
const finishWindowDrag = event => {
  if (!windowDrag || event.pointerId !== windowDrag.pointerId) return;
  if (windowDragFrame) {
    cancelAnimationFrame(windowDragFrame);
    windowDragFrame = 0;
  }
  applyPendingWindowDragPosition();
  windowDrag = null;
  appWindowHeader.classList.remove("is-dragging");
  window.dispatchEvent(new CustomEvent("comet:glass-refresh", {
    detail: { surface: appWindow }
  }));
};
appWindowHeader.addEventListener("pointerup", finishWindowDrag);
appWindowHeader.addEventListener("pointercancel", finishWindowDrag);

function setWindowOrigin(sourceElement) {
  const source = sourceElement?.getBoundingClientRect();
  const target = appWindow.getBoundingClientRect();
  const width = Math.max(target.width, 1);
  const height = Math.max(target.height, 1);
  const originX = source ? source.left + source.width / 2 - (target.left + target.width / 2) : 0;
  const originY = source ? source.top + source.height / 2 - (target.top + target.height / 2) : 0;
  const scaleX = source ? Math.max(.04, source.width / width) : .88;
  const scaleY = source ? Math.max(.04, source.height / height) : .88;

  appWindow.style.setProperty("--origin-x", `${originX}px`);
  appWindow.style.setProperty("--origin-y", `${originY}px`);
  appWindow.style.setProperty("--origin-scale-x", scaleX);
  appWindow.style.setProperty("--origin-scale-y", scaleY);
}

function setAppWindowMaximized(maximized, { silent = false } = {}) {
  const next = Boolean(maximized);
  appWindow.classList.remove("is-snapped");
  delete appWindow.dataset.snap;
  delete appWindow.dataset.snapPreview;
  appWindow.style.removeProperty("--window-snap");
  appWindow.style.removeProperty("left");
  appWindow.style.removeProperty("top");
  appWindow.style.removeProperty("width");
  appWindow.style.removeProperty("height");
  if (next) {
    appWindow.style.setProperty("--window-drag-x", "0px");
    appWindow.style.setProperty("--window-drag-y", "0px");
  }
  appWindow.classList.toggle("is-maximized", next);
  appBackdrop.classList.toggle("is-maximized", next);
  const maxBtn = $(".window-lights .window-maximize");
  if (maxBtn) {
    maxBtn.title = next ? "Restore window" : "Full screen";
    maxBtn.setAttribute("aria-label", next ? "Restore window" : "Full screen");
    maxBtn.setAttribute("aria-pressed", String(next));
  }
  if (!silent) playUISound(next ? "open" : "close");
  requestAnimationFrame(() => {
    window.dispatchEvent(new CustomEvent("comet:glass-refresh", { detail: { surface: appWindow } }));
  });
  return next;
}
window.WippixSetWindowMaximized = setAppWindowMaximized;

function playWindowArrival(sourceElement) {
  playUISound("pop");
  appWindow.classList.remove("is-closing", "is-minimizing", "is-opening", "is-origin-opening", "is-maximized", "is-snapped");
  delete appWindow.dataset.snap;
  delete appWindow.dataset.snapPreview;
  appWindow.style.removeProperty("--window-snap");
  appWindow.style.removeProperty("left");
  appWindow.style.removeProperty("top");
  appWindow.style.removeProperty("width");
  appWindow.style.removeProperty("height");
  appBackdrop.classList.remove("is-closing", "is-minimizing", "is-maximized");
  const maxBtn = $(".window-lights .window-maximize");
  if (maxBtn) {
    maxBtn.title = "Full screen";
    maxBtn.setAttribute("aria-label", "Full screen");
    maxBtn.setAttribute("aria-pressed", "false");
  }
  appBackdrop.hidden = false;
  void appBackdrop.offsetWidth;
  window.dispatchEvent(new Event("comet:glass-refresh"));

  // Reflow after showing the backdrop and restoring the normal window size.
  void appWindow.offsetWidth;
  setWindowOrigin(sourceElement);
  void appWindow.offsetWidth;
  appWindow.classList.add("is-origin-opening");
  window.setTimeout(() => appWindow.classList.remove("is-origin-opening"), 660);
}

function restoreMinimizedApp() {
  if (!appIsMinimized || !activeAppName || appWindowBusy) return;
  appIsMinimized = false;
  appWindow.classList.remove("is-minimized","is-minimizing","is-maximized","is-snapped","is-closing");
  delete appWindow.dataset.snap;
  delete appWindow.dataset.snapPreview;
  appWindow.style.removeProperty("--window-snap");
  appWindow.style.setProperty("--window-drag-x","0px");
  appWindow.style.setProperty("--window-drag-y","0px");
  appBackdrop.classList.remove("is-maximized","is-minimizing","is-closing");
  playWindowArrival(appOriginElement);
}


const filesStorageKey = "desktop.files-tree.v1";
const defaultFilesTree = {
  name: "Home", children: [
    { name: "Documents", children: [] },
    { name: "Downloads", children: [] },
    { name: "Pictures", children: [] }
  ]
};
let filesTree;
try {
  filesTree = JSON.parse(localStorage.getItem(filesStorageKey) || "null") || defaultFilesTree;
  if (!filesTree || !Array.isArray(filesTree.children)) filesTree = defaultFilesTree;
} catch { filesTree = defaultFilesTree; }
let filesPath = [];
let filesViewMode = localStorage.getItem("desktop.files-view-mode") === "list" ? "list" : "grid";
let filesSortMode = localStorage.getItem("desktop.files-sort-mode") === "type" ? "type" : "name";
function saveFilesTree() {
  try { localStorage.setItem(filesStorageKey, JSON.stringify(filesTree)); }
  catch (error) { console.warn("Could not save Files folders.", error); }
}
function getFilesFolder(path = filesPath) {
  return path.reduce((folder, name) => folder?.children?.find(item => item.name === name), filesTree);
}
function finderFileCategory(item) {
  if (item.type !== "file") return "folder";
  const ext = String(item.name || "").split(".").pop().toLowerCase();
  if (["png","jpg","jpeg","gif","webp","svg","bmp"].includes(ext)) return "image";
  if (["mp3","wav","ogg","m4a","flac"].includes(ext)) return "audio";
  if (["mp4","mov","webm","mkv"].includes(ext)) return "video";
  if (ext === "pdf") return "pdf";
  if (["html","css","js","json","py","xml","md"].includes(ext)) return "code";
  return "document";
}
function finderIconMarkup(item) {
  const type = finderFileCategory(item);
  if (type === "folder") return '<svg viewBox="0 0 48 40" aria-hidden="true"><path d="M3 9a4 4 0 0 1 4-4h12l5 6h17a4 4 0 0 1 4 4v17a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4z" fill="#438ce9"/><path d="M4 15h40v17a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4z" fill="#8fc8ff"/><path d="M4 15h40" stroke="#d9efff" stroke-width="1.5"/></svg>';
  const icons = {
    image:'<rect x="8" y="5" width="32" height="30" rx="4"/><circle cx="18" cy="15" r="3"/><path d="m11 31 9-9 6 6 5-5 7 8"/>',
    audio:'<path d="M9 17v-4m6 10V7m6 14V9m6 10v-7m6 5v-3"/>',
    video:'<rect x="5" y="9" width="29" height="22" rx="4"/><path d="m34 16 9-5v18l-9-5z"/><path d="m17 15 9 5-9 5z"/>',
    pdf:'<path d="M12 4h16l9 9v27H12z"/><path d="M28 4v10h9M17 29h16M17 34h12"/>',
    code:'<path d="m17 14-8 6 8 6m14-12 8 6-8 6m-5-16-5 20"/>',
    document:'<path d="M12 4h16l9 9v27H12z"/><path d="M28 4v10h9M18 23h13M18 29h13M18 35h9"/>'
  };
  const path = icons[type] || icons.document;
  return '<svg viewBox="0 0 48 44" aria-hidden="true" class="finder-type-icon finder-type-'+type+'">'+path+'</svg>';
}
function renderFilesApp() {
  if (window.WippixNativeFinder?.render()) return;
  const folder = getFilesFolder();
  if (!folder) { filesPath = []; return renderFilesApp(); }
  const crumbs = ["Home", ...filesPath];
  const visibleItems = [...folder.children].sort((a,b) => {
    if (filesSortMode === "type") {
      const typeOrder = finderFileCategory(a).localeCompare(finderFileCategory(b));
      if (typeOrder) return typeOrder;
    }
    return a.name.localeCompare(b.name, undefined, {numeric:true,sensitivity:"base"});
  });
  appContent.innerHTML = `
    <div class="finder-toolbar">
      <button type="button" data-files-back ${filesPath.length ? "" : "disabled"} aria-label="Go back">‹</button>
      <div class="finder-breadcrumbs">${crumbs.map((name,index) => `<button type="button" data-files-crumb="${index}">${name}</button>`).join('<span>›</span>')}</div>
      <input class="finder-search" type="search" data-files-search placeholder="Search this folder…" aria-label="Search this folder">
      <label class="finder-sort-control"><span>Sort</span><select data-files-sort aria-label="Sort files"><option value="name">Name</option><option value="type">Type</option></select></label>
      <button type="button" class="finder-view-toggle" data-files-view aria-label="Switch to list view" title="Switch view"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 5h16M4 12h16M4 19h16"/></svg></button>
      <button type="button" class="finder-new-folder" data-files-new>＋ New folder</button><button type="button" class="finder-new-file" data-files-new-file>＋ New file</button>
    </div>
    <div class="finder-content">
      <aside class="finder-sidebar"><strong>Favourites</strong><button type="button" data-files-home>⌂ Home</button>${filesTree.children.map(item => `<button type="button" data-files-root="${item.name}">▰ ${item.name}</button>`).join("")}</aside>
      <div class="finder-items finder-items-${filesViewMode}">${visibleItems.length ? visibleItems.map(item => `
        <button type="button" class="finder-folder ${item.type === "file" ? "finder-file" : ""}" ${item.type === "file" ? `data-files-file="${item.name}"` : `data-files-open="${item.name}"`}>
          <span class="finder-folder-icon finder-icon-${finderFileCategory(item)}" aria-hidden="true">${finderIconMarkup(item)}</span>
          <span>${item.name}</span>
        </button>`).join("") : '<div class="finder-empty"><span>▱</span><strong>This folder is empty</strong><small>Create a folder or text file to get started.</small></div>'}</div>
    </div>
    <div class="finder-status">${folder.children.length} folder${folder.children.length === 1 ? "" : "s"} · Stored on this desktop</div>`;
  const sortControl = appContent.querySelector("[data-files-sort]");
  if (sortControl) { sortControl.value = filesSortMode; sortControl.addEventListener("change", () => { filesSortMode = sortControl.value; localStorage.setItem("desktop.files-sort-mode", filesSortMode); renderFilesApp(); }); }
  appContent.querySelector("[data-files-view]")?.addEventListener("click", () => {
    filesViewMode = filesViewMode === "grid" ? "list" : "grid";
    localStorage.setItem("desktop.files-view-mode", filesViewMode);
    renderFilesApp();
  });
  const viewButton = appContent.querySelector("[data-files-view]");
  if (viewButton) { viewButton.setAttribute("aria-label", filesViewMode === "grid" ? "Switch to list view" : "Switch to grid view"); viewButton.title = filesViewMode === "grid" ? "List view" : "Grid view"; }
  appContent.querySelector("[data-files-back]")?.addEventListener("click", () => { filesPath.pop(); renderFilesApp(); });
  appContent.querySelector("[data-files-home]")?.addEventListener("click", () => { filesPath = []; renderFilesApp(); });
  queryAll("[data-files-root]", appContent).forEach(button => button.addEventListener("click", () => {
    const name = button.dataset.filesRoot;
    if (filesTree.children.some(item => item.name === name)) { filesPath = [name]; renderFilesApp(); }
  }));
  queryAll("[data-files-crumb]", appContent).forEach(button => button.addEventListener("click", () => {
    filesPath = filesPath.slice(0, Math.max(0, Number(button.dataset.filesCrumb)));
    renderFilesApp();
  }));
  queryAll("[data-files-open]", appContent).forEach(button => button.addEventListener("click", () => {
    const name = button.dataset.filesOpen;
    if (folder.children.some(item => item.name === name)) { filesPath.push(name); renderFilesApp(); }
  }));
  appContent.querySelector("[data-files-search]")?.addEventListener("input", event => {
    const query = event.target.value.trim().toLowerCase();
    queryAll(".finder-folder", appContent).forEach(item => { item.hidden = !item.textContent.toLowerCase().includes(query); });
  });
  queryAll("[data-files-file]", appContent).forEach(button => button.addEventListener("click", () => {
    const item = folder.children.find(entry => entry.name === button.dataset.filesFile && entry.type === "file");
    if (!item) return;
    appContent.innerHTML = `<div class="finder-editor-toolbar"><button type="button" data-file-editor-back>← Back</button><strong></strong><button type="button" data-file-editor-save>Save</button></div><textarea class="finder-file-editor" aria-label="File contents" placeholder="Start writing…"></textarea><div class="finder-status">Plain text · Saved locally in this browser</div>`;
    $(".finder-editor-toolbar strong", appContent).textContent = item.name;
    const editor = $(".finder-file-editor", appContent);
    editor.value = item.content || "";
    $("[data-file-editor-back]", appContent).addEventListener("click", renderFilesApp);
    $("[data-file-editor-save]", appContent).addEventListener("click", () => { item.content = editor.value; saveFilesTree(); showToast("File saved."); });
  }));
  queryAll(".finder-folder", appContent).forEach(button => button.addEventListener("contextmenu", event => {
    if (!filesPath.length) return;
    event.preventDefault();
    const item = folder.children.find(entry => entry.name === button.dataset.filesOpen || entry.name === button.dataset.filesFile);
    if (!item) return;
    const action = prompt("Type rename or delete for this item:", "rename");
    if (action?.toLowerCase() === "rename") {
      const next = prompt("New name:", item.name);
      if (next && next.trim()) { const clean = next.trim().slice(0, 48); if (folder.children.some(other => other !== item && other.name.toLowerCase() === clean.toLowerCase())) return showToast("An item with that name already exists."); item.name = clean; saveFilesTree(); renderFilesApp(); }
    } else if (action?.toLowerCase() === "delete" && confirm("Delete " + item.name + "?")) {
      folder.children.splice(folder.children.indexOf(item), 1); saveFilesTree(); renderFilesApp();
    }
  }));
  appContent.querySelector("[data-files-new-file]")?.addEventListener("click", () => {
    const name = prompt("Name your new text file:", "Untitled.txt");
    if (!name || !name.trim()) return;
    const clean = name.trim().slice(0, 48);
    if (folder.children.some(item => item.name.toLowerCase() === clean.toLowerCase())) return showToast("An item with that name already exists.");
    const fileName = /\.[a-z0-9]{1,8}$/i.test(clean) ? clean : clean + ".txt";
    folder.children.push({ name: fileName, type: "file", content: "" });
    saveFilesTree(); renderFilesApp(); showToast("Text file created.");
  });
  appContent.querySelector("[data-files-new]")?.addEventListener("click", () => {
    const name = prompt("Name your new folder:");
    if (!name || !name.trim()) return;
    const clean = name.trim().slice(0, 48);
    if (folder.children.some(item => item.name.toLowerCase() === clean.toLowerCase())) {
      showToast("A folder with that name already exists."); return;
    }
    folder.children.push({ name: clean, children: [] });
    saveFilesTree(); renderFilesApp(); showToast("Folder created.");
  });
}

function renderSystemApp(name) {
  const isTaskManager = name === "Task Manager";
  const tabs = isTaskManager
    ? ["Processes", "Performance", "App history", "Startup apps", "Users", "Details", "Services"]
    : ["Overview", "Device security", "Protection history", "Firewall & network", "App & browser control", "Account protection", "Privacy"];
  const key = isTaskManager ? "task-manager" : "security";
  const tabMarkup = tabs.map((tab,index) =>
    '<button class="system-app-tab' + (index === 0 ? ' is-active' : '') + '" type="button" role="tab" id="' + key + '-tab-' + index + '" aria-selected="' + (index === 0) + '" aria-controls="' + key + '-panel" tabindex="' + (index === 0 ? 0 : -1) + '" data-system-tab="' + index + '">' + tab + '</button>'
  ).join("");
  appContent.innerHTML =
    '<section class="wippix-system-app wippix-system-app-' + key + '" aria-label="' + name + '">' +
      '<nav class="system-app-tabs" role="tablist" aria-label="' + name + ' sections">' + tabMarkup + '</nav>' +
      '<div class="system-app-panel" id="' + key + '-panel" role="tabpanel" aria-labelledby="' + key + '-tab-0"></div>' +
    '</section>';

  const tabButtons = [...appContent.querySelectorAll("[data-system-tab]")];
  const panel = appContent.querySelector(".system-app-panel");
  const bridge = window.chrome?.webview?.hostObjects?.wippixSystem;

  const renderPanel = async index => {
    if (isTaskManager && index === 0) {
      panel.innerHTML = '<div class="system-app-content"><div class="system-app-heading"><div><span class="eyebrow">LIVE WINDOWS DATA</span><h3>Processes</h3><p>Running processes reported by Windows.</p></div><button type="button" class="system-app-refresh" data-system-refresh>Refresh</button></div><div class="system-app-table-wrap"><table class="system-app-table"><thead><tr><th>Name</th><th>PID</th><th>Memory</th></tr></thead><tbody data-process-rows><tr><td colspan="3">Loading live process information…</td></tr></tbody></table></div><p class="system-app-footnote" data-process-count>Waiting for Windows…</p></div>';
      if (!bridge) {
        panel.querySelector("[data-process-rows]").textContent = "Live process data is available in the installed Wippix desktop layer.";
        panel.querySelector("[data-process-count]").textContent = "Browser preview mode — no Windows process access.";
        return;
      }
      const refresh = async (attempt = 0) => {
        const rows = panel.querySelector("[data-process-rows]");
        const count = panel.querySelector("[data-process-count]");
        if (!rows || !rows.isConnected) return;
        if (attempt === 0) {
          rows.textContent = "Refreshing…";
          if (typeof bridge.RefreshProcesses === "function") bridge.RefreshProcesses();
        }
        try {
          let processes;
          if (typeof bridge.GetProcessesStateJson === "function") {
            const state = JSON.parse(await bridge.GetProcessesStateJson());
            if (!state.ready && attempt < 15) {
              window.setTimeout(() => refresh(attempt + 1), 250);
              return;
            }
            processes = state.processes || [];
          } else {
            processes = JSON.parse(await bridge.GetProcessesJson());
          }
          rows.replaceChildren();
          for (const process of processes) {
            const row = document.createElement("tr");
            for (const value of [process.name, process.id, String(process.memoryMb) + " MB"]) {
              const cell = document.createElement("td");
              cell.textContent = String(value);
              row.append(cell);
            }
            rows.append(row);
          }
          count.textContent = processes.length + " processes shown · live snapshot from Windows";
          if (!processes.length) rows.textContent = "Windows did not return any processes.";
        } catch {
          rows.textContent = "Windows process information could not be read.";
          count.textContent = "Try refreshing, or open the native Windows Task Manager.";
        }
      };
      panel.querySelector("[data-system-refresh]")?.addEventListener("click", () => refresh(0));
      await refresh(0);
      return;
    }

    if (!isTaskManager && index === 0) {
      panel.innerHTML = '<div class="system-app-content"><div class="system-app-heading"><div><span class="eyebrow">WINDOWS DEFENDER</span><h3>Security overview</h3><p>These values are queried from the actual Microsoft Defender service.</p></div><button type="button" class="system-app-refresh" data-security-refresh>Refresh</button></div><div class="security-status-grid" data-defender-status><div class="security-status-card">Checking Windows Defender…</div></div><p class="system-app-footnote" data-security-updated></p><button type="button" class="system-app-native-action" data-open-native-security>Open Windows Security</button></div>';
      const status = panel.querySelector("[data-defender-status]");
      const updated = panel.querySelector("[data-security-updated]");
      const loadStatus = async (attempt = 0) => {
        if (!status || !status.isConnected) return;
        if (attempt === 0) {
          status.textContent = "Checking Windows Defender…";
          updated.textContent = "";
          if (!bridge) {
            status.textContent = "Live Defender status is available in the installed Wippix desktop layer.";
            updated.textContent = "Browser preview mode — no Windows security access.";
            return;
          }
          if (typeof bridge.RefreshDefenderStatus === "function") bridge.RefreshDefenderStatus();
        }
        try {
          const result = JSON.parse(await bridge.GetDefenderStatusJson());
          if (result.pending && attempt < 30) {
            window.setTimeout(() => loadStatus(attempt + 1), 350);
            return;
          }
          if (!result.available) {
            status.textContent = result.message || "Windows Defender status is unavailable.";
            return;
          }
          const values = [
            ["Antivirus", result.antivirusEnabled],
            ["Real-time protection", result.realTimeProtectionEnabled],
            ["Behavior monitoring", result.behaviorMonitorEnabled],
            ["Antispyware", result.antispywareEnabled]
          ];
          status.replaceChildren();
          for (const [label, enabled] of values) {
            const card = document.createElement("div");
            card.className = "security-status-card";
            const heading = document.createElement("span");
            heading.textContent = label;
            const value = document.createElement("strong");
            value.textContent = enabled ? "Enabled" : "Disabled";
            value.dataset.status = enabled ? "enabled" : "disabled";
            card.append(heading, value);
            status.append(card);
          }
          updated.textContent = result.signatureLastUpdated
            ? "Antivirus signatures last updated: " + new Date(result.signatureLastUpdated).toLocaleString()
            : "Windows did not report a signature update time.";
        } catch {
          status.textContent = "Windows Defender status could not be read.";
          updated.textContent = "Open Windows Security to view the authoritative device status.";
        }
      };
      panel.querySelector("[data-security-refresh]")?.addEventListener("click", () => loadStatus(0));
      panel.querySelector("[data-open-native-security]")?.addEventListener("click", () => {
        if (bridge) bridge.OpenWindowsSecurity();
        else showToast("Windows Security opens from the installed Wippix desktop.");
      });
      await loadStatus(0);
      return;
    }

    const fallbackDescription = isTaskManager
      ? "This section is not connected to Windows yet. The real Windows Task Manager remains available."
      : "This security control is not connected to Wippix yet. Use the real Windows Security app for its current settings.";
    panel.innerHTML = '<div class="system-app-content system-app-coming-soon"><span class="eyebrow">WINDOWS INTEGRATION</span><h3>' + tabs[index] + '</h3><p>' + fallbackDescription + '</p><button type="button" class="system-app-native-action" data-open-native>' + (isTaskManager ? "Open Task Manager" : "Open Windows Security") + '</button></div>';
    panel.querySelector("[data-open-native]")?.addEventListener("click", () => {
      if (!bridge) {
        showToast(isTaskManager ? "Task Manager opens from the installed Wippix desktop." : "Windows Security opens from the installed Wippix desktop.");
        return;
      }
      if (isTaskManager) bridge.OpenTaskManager();
      else bridge.OpenWindowsSecurity();
    });
  };

  const activate = index => {
    tabButtons.forEach((button,i) => {
      const active = i === index;
      button.classList.toggle("is-active",active);
      button.setAttribute("aria-selected",String(active));
      button.tabIndex = active ? 0 : -1;
    });
    panel.setAttribute("aria-labelledby",tabButtons[index].id);
    void renderPanel(index);
  };
  tabButtons.forEach((button,index) => {
    button.addEventListener("click",() => activate(index));
    button.addEventListener("keydown",event => {
      if(!["ArrowLeft","ArrowRight","Home","End"].includes(event.key)) return;
      event.preventDefault();
      const next = event.key === "Home" ? 0 : event.key === "End" ? tabButtons.length-1
        : (index + (event.key === "ArrowRight" ? 1 : -1) + tabButtons.length) % tabButtons.length;
      activate(next);
      tabButtons[next].focus();
    });
  });
  void renderPanel(0);
}

function openApp(name, sourceElement, preserveFilesPath = false) {
  if (name === "Settings") {
    $("#openSettings").click();
    return;
  }
  if (appWindowBusy) return;
  if (appIsMinimized && activeAppName === name) {
    restoreMinimizedApp();
    return;
  }
  if (!appBackdrop.hidden && activeAppName === name) return;

  activeAppName = name;
  appOriginElement = sourceElement || null;
  const settingsAreOpen = !$("#settingsBackdrop")?.hidden;
  appBackdrop.classList.toggle("settings-companion-open", settingsAreOpen);
  $("#settingsBackdrop")?.classList.toggle("settings-companion-open", settingsAreOpen);
  appWindow.style.setProperty("--window-drag-x", "0px");
  appWindow.style.setProperty("--window-drag-y", "0px");
  appIsMinimized = false;
  appTitle.textContent = name;
  playWindowArrival(appOriginElement);

  if (name === "App Library") {
    const cleanApps = list => {
      const seen = new Set();
      return (Array.isArray(list) ? list : [])
        .filter(app => app && typeof app.id === "string" && typeof app.name === "string")
        .map(app => ({ ...app, name: app.name.trim() }))
        .filter(app => app.name && !/^unknown(?: app)?$/i.test(app.name) && !app.name.includes("??"))
        .sort((a,b) => a.name.localeCompare(b.name, undefined, {sensitivity:"base"}))
        .filter(app => { const key=app.name.toLocaleLowerCase(); if(seen.has(key))return false; seen.add(key); return true; });
    };
    const categoryFor = name => {
      const n=name.toLowerCase();
      if(/chrome|edge|firefox|opera|brave|browser|vivaldi|tor/.test(n))return "Internet";
      if(/photo|paint|camera|gallery|media|music|video|film|spotify|vlc|clipchamp|sound|audio/.test(n))return "Media";
      if(/word|excel|powerpoint|outlook|onenote|notepad|notes|writer|office|teams|zoom|calendar|calculator/.test(n))return "Productivity";
      if(/visual studio|vscode|code editor|git|developer|python|node|android studio|intellij/.test(n))return "Development";
      if(/game|xbox|steam|minecraft|roblox|epic/.test(n))return "Games";
      if(/settings|control panel|task manager|security|defender|windows tools|device|driver|update|powershell|terminal|services|system/.test(n))return "System";
      return "Other";
    };
    const categories=["All","Productivity","Internet","Media","Development","Games","System","Other"];
    let installed=cleanApps(window.WippixWindowsApps?.list?.()||[]);
    let activeFilter="all",activeCategory="All";
    appContent.innerHTML=`
      <section class="windows-app-library">
        <div class="wippix-app-toolbar"><div><strong>Applications</strong><small>Installed on this PC</small></div><span data-library-count>${installed.length} apps</span></div>
        <input class="finder-search windows-app-library-search" type="search" data-library-search placeholder="Search your apps…" aria-label="Search installed apps">
        <div class="windows-app-library-filters" role="group" aria-label="App status">
          <button type="button" data-library-filter="all" class="is-active" aria-pressed="true">All</button>
          <button type="button" data-library-filter="running" aria-pressed="false">Running</button>
          <button type="button" data-library-filter="pinned" aria-pressed="false">Pinned</button>
        </div>
        <nav class="windows-app-library-categories" aria-label="App categories">
          ${categories.map(category=>'<button type="button" data-library-category="'+category+'"'+(category==="All"?' class="is-active" aria-pressed="true"':' aria-pressed="false"')+'>'+category+'</button>').join("")}
        </nav>
        <div class="windows-app-library-groups" data-library-groups></div>
        <p class="wippix-library-empty" data-library-empty hidden>No matching apps.</p>
      </section>`;
    const groups=appContent.querySelector("[data-library-groups]"),empty=appContent.querySelector("[data-library-empty]");
    const search=appContent.querySelector("[data-library-search]"),count=appContent.querySelector("[data-library-count]");
    const statusFilters=[...appContent.querySelectorAll("[data-library-filter]")],categoryFilters=[...appContent.querySelectorAll("[data-library-category]")];
    const fallbackLetter=name=>{const letter=String(name||"").trim().match(/[A-Za-z0-9]/);return letter?letter[0].toUpperCase():"A";};
    const renderCard=(app,running,pinnedDock,pinnedDesktop)=>{
      const card=document.createElement("div");
      card.className="library-app-card"+(running.has(app.id)?" is-running":"");
      card.dataset.windowsAppId=app.id;
      const launch=document.createElement("button");
      launch.type="button";
      launch.className="start-menu-app"+(running.has(app.id)?" is-running":"");
      launch.dataset.launchAppId=app.id;
      launch.title=app.name+(running.has(app.id)?" · Running":"");
      const art=document.createElement("span");
      art.className="start-menu-app-icon";
      if(app.icon){const img=document.createElement("img");img.src=app.icon;img.alt="";img.loading="lazy";img.decoding="async";img.onerror=()=>{img.remove();art.textContent=fallbackLetter(app.name);};art.append(img);}else art.textContent=fallbackLetter(app.name);
      const label=document.createElement("span");
      label.className="windows-app-library-label";
      label.textContent=app.name;
      launch.append(art,label);
      const actions=document.createElement("div");
      actions.className="library-card-actions";
      const dockPin=document.createElement("button");
      dockPin.type="button";
      dockPin.className="library-pin-btn"+(pinnedDock.has(app.id)?" is-pinned":"");
      dockPin.dataset.pinDockId=app.id;
      dockPin.textContent=pinnedDock.has(app.id)?"Docked":"Dock";
      dockPin.title=pinnedDock.has(app.id)?"Remove from dock":"Pin to dock";
      const deskPin=document.createElement("button");
      deskPin.type="button";
      deskPin.className="library-pin-btn"+(pinnedDesktop.has(app.id)?" is-pinned":"");
      deskPin.dataset.pinDesktopId=app.id;
      deskPin.textContent=pinnedDesktop.has(app.id)?"On Desk":"Desktop";
      deskPin.title=pinnedDesktop.has(app.id)?"Remove from desktop":"Pin to desktop";
      actions.append(dockPin,deskPin);
      card.append(launch,actions);
      return card;
    };
    const renderLibrary=query=>{
      const running=new Set(window.WippixWindowsApps?.running?.()||[]);
      const pinnedNow=new Set(window.WippixWindowsApps?.pinned?.()||[]);
      const pinnedDesk=new Set((window.WippixDesktopPins?.list?.()||[]).map(x=>x.id));
      let matches=installed.filter(app=>!query||app.name.toLocaleLowerCase().includes(query));
      if(activeFilter==="running")matches=matches.filter(app=>running.has(app.id));
      if(activeFilter==="pinned")matches=matches.filter(app=>pinnedNow.has(app.id)||pinnedDesk.has(app.id));
      if(activeCategory!=="All")matches=matches.filter(app=>categoryFor(app.name)===activeCategory);
      groups.replaceChildren();
      const grouped=activeCategory==="All"&&!query
        ?categories.slice(1).map(category=>({category,apps:matches.filter(app=>categoryFor(app.name)===category)})).filter(group=>group.apps.length)
        :[{category:activeCategory==="All"?"Search results":activeCategory,apps:matches}];
      grouped.forEach(group=>{const section=document.createElement("section");section.className="windows-app-library-group";const heading=document.createElement("h3");heading.textContent=group.category;const grid=document.createElement("div");grid.className="windows-app-library-grid";group.apps.forEach(app=>grid.append(renderCard(app,running,pinnedNow,pinnedDesk)));section.append(heading,grid);groups.append(section);});
      empty.hidden=matches.length!==0;
      empty.textContent=activeFilter==="running"?"No apps are currently running.":activeFilter==="pinned"?"No apps are pinned yet.":installed.length?"No apps match your search or category.":"No installed apps were found on this Windows account.";
      if(count)count.textContent=installed.length+(installed.length===1?" app":" apps");
    };
    const setStatusFilter=filter=>{activeFilter=filter;statusFilters.forEach(button=>{const active=button.dataset.libraryFilter===filter;button.classList.toggle("is-active",active);button.setAttribute("aria-pressed",String(active));});renderLibrary(search.value.trim().toLocaleLowerCase());};
    const setCategory=category=>{activeCategory=categories.includes(category)?category:"All";categoryFilters.forEach(button=>{const active=button.dataset.libraryCategory===activeCategory;button.classList.toggle("is-active",active);button.setAttribute("aria-pressed",String(active));});renderLibrary(search.value.trim().toLocaleLowerCase());};
    statusFilters.forEach(button=>button.addEventListener("click",()=>setStatusFilter(button.dataset.libraryFilter)));
    categoryFilters.forEach(button=>button.addEventListener("click",()=>setCategory(button.dataset.libraryCategory)));
    renderLibrary("");search.addEventListener("input",event=>renderLibrary(event.target.value.trim().toLocaleLowerCase()));
    window.WippixRefreshAppLibrary=()=>{installed=cleanApps(window.WippixWindowsApps?.list?.()||[]);renderLibrary(search.value.trim().toLocaleLowerCase());};
    window.addEventListener("wippix:apps-running",()=>{if(activeFilter==="running")renderLibrary(search.value.trim().toLocaleLowerCase());else{const running=new Set(window.WippixWindowsApps?.running?.()||[]);groups.querySelectorAll(".library-app-card").forEach(card=>{const isRun=running.has(card.dataset.windowsAppId);card.classList.toggle("is-running",isRun);card.querySelector(".start-menu-app")?.classList.toggle("is-running",isRun);});}});
    groups.addEventListener("click",async event=>{
      const dockPinBtn=event.target.closest("[data-pin-dock-id]");
      if(dockPinBtn){
        const id=dockPinBtn.dataset.pinDockId;
        const pinnedNow=new Set(window.WippixWindowsApps?.pinned?.()||[]);
        if(pinnedNow.has(id)){window.WippixWindowsApps?.unpin?.(id);showToast("Removed from Wippix dock.");}
        else{window.WippixWindowsApps?.pin?.(id);showToast("Pinned to Wippix dock.");}
        renderLibrary(search.value.trim().toLocaleLowerCase());
        return;
      }
      const deskPinBtn=event.target.closest("[data-pin-desktop-id]");
      if(deskPinBtn){
        const id=deskPinBtn.dataset.pinDesktopId;
        const app=installed.find(a=>a.id===id);
        if(app)toggleDesktopPinnedApp(app);
        renderLibrary(search.value.trim().toLocaleLowerCase());
        return;
      }
      const item=event.target.closest("[data-launch-app-id]");
      if(!item)return;
      try{
        const id=item.dataset.launchAppId;
        const launcher=window.WippixWindowsApps?.launch;
        if(typeof launcher==="function")await launcher(id);
        else{const host=getBridge();if(!host)throw new Error("Windows app launching is unavailable.");if(!(typeof host.ActivateInstalledApp==="function"&&await host.ActivateInstalledApp(id)))await host.LaunchInstalledApp(id);}
        dismissAppWindow("close");
      }catch(error){showToast("Could not open app: "+(error?.message||"Windows app unavailable"));}
    });
  } else if (name === "Notes") {
    appContent.innerHTML = `
      <section class="wippix-notes-app">
        <div class="wippix-app-toolbar">
          <strong>Quick note</strong>
          <span id="notesSaveState">Saved locally</span>
        </div>
        <div class="wippix-notes-tools">
          <button type="button" data-note-action="bold"><b>B</b></button>
          <button type="button" data-note-action="italic"><i>I</i></button>
          <button type="button" data-note-action="heading">Heading</button>
          <button type="button" data-note-action="clear">Clear</button>
        </div>
        <textarea class="notes-area" id="notesArea" placeholder="Start writing…"></textarea>
        <footer class="wippix-app-footer"><span id="notesCount">0 words</span><span>Saved on this device</span></footer>
      </section>`;
    const notes = $("#notesArea");
    const state = $("#notesSaveState");
    notes.value = localStorage.getItem("desktop.notes") || "";
    const updateCount = () => { $("#notesCount").textContent = (notes.value.trim() ? notes.value.trim().split(/\s+/).length : 0) + " words"; };
    updateCount();
    notes.addEventListener("input", () => {
      state.textContent = "Saving…";
      localStorage.setItem("desktop.notes", notes.value);
      updateCount();
      state.textContent = "Saved locally";
    });
    appContent.querySelectorAll("[data-note-action]").forEach(button => button.addEventListener("click", () => {
      const action = button.dataset.noteAction, start = notes.selectionStart, end = notes.selectionEnd;
      if (action === "clear") { if (confirm("Clear this note?")) { notes.value = ""; notes.dispatchEvent(new Event("input")); } return; }
      const selected = notes.value.slice(start, end) || (action === "heading" ? "Heading" : "text");
      const wrapped = action === "bold" ? "**" + selected + "**" : action === "italic" ? "_" + selected + "_" : "## " + selected;
      notes.setRangeText(wrapped, start, end, "select"); notes.focus(); notes.dispatchEvent(new Event("input"));
    }));
  } else if (name === "Music") {
    appContent.innerHTML = `
      <section class="wippix-media-app">
        <div class="wippix-media-heading"><div class="app-large-symbol">♫</div><div><h3>Music</h3><p>Your local music library</p></div></div>
        <label class="wippix-file-picker">＋ Add music<input type="file" id="audioFile" accept="audio/*" multiple></label>
        <audio id="audioPlayer" controls></audio>
        <div class="wippix-library-heading"><strong>Up next</strong><span id="musicTrackCount">0 tracks</span></div>
        <div class="wippix-track-list" id="musicTrackList"><p class="wippix-library-empty">Choose audio files to build your library</p></div>
      </section>`;
    const player = $("#audioPlayer"), picker = $("#audioFile"), list = $("#musicTrackList");
    const tracks = []; let currentTrack = -1;
    const playTrack = index => {
      if (!tracks[index]) return;
      currentTrack = index; player.src = tracks[index].url; player.play().catch(() => {});
      list.querySelectorAll("[data-track-index]").forEach(row => row.classList.toggle("is-playing", Number(row.dataset.trackIndex) === index));
    };
    const renderTracks = () => {
      $("#musicTrackCount").textContent = tracks.length + (tracks.length === 1 ? " track" : " tracks");
      list.innerHTML = "";
      if (!tracks.length) { list.innerHTML = '<p class="wippix-library-empty">Choose audio files to build your library</p>'; return; }
      tracks.forEach((track,index) => {
        const row = document.createElement("button"); row.type = "button"; row.className = "wippix-track-row"; row.dataset.trackIndex = String(index);
        const number = document.createElement("span"); number.textContent = String(index + 1).padStart(2,"0");
        const title = document.createElement("strong"); title.textContent = track.name;
        const play = document.createElement("span"); play.textContent = "▶";
        row.append(number,title,play); row.addEventListener("click", () => playTrack(index)); list.append(row);
      });
    };
    picker.addEventListener("change", event => {
      [...event.target.files].filter(file => file.type.startsWith("audio/")).forEach(file => tracks.push({name:file.name,url:URL.createObjectURL(file)}));
      renderTracks(); if (currentTrack < 0 && tracks.length) playTrack(0);
      picker.value = "";
    });
    player.addEventListener("ended", () => { if (currentTrack + 1 < tracks.length) playTrack(currentTrack + 1); });
    renderTracks();
  } else if (name === "Gallery") {
    appContent.innerHTML = `
      <section class="wippix-gallery-app">
        <div class="wippix-gallery-heading"><div><h3>Your Gallery</h3><p>Images stay in this browser session</p></div>
          <label class="wippix-file-picker">＋ Add photos<input type="file" id="imageFile" accept="image/*" multiple></label>
        </div>
        <div class="wippix-gallery-viewer"><img class="gallery-preview" id="galleryPreview" alt="Selected image preview" hidden><p id="galleryEmpty">Choose photos to create your gallery</p></div>
        <div class="wippix-gallery-grid" id="galleryGrid"></div>
      </section>`;
    const picker = $("#imageFile"), preview = $("#galleryPreview"), grid = $("#galleryGrid"), empty = $("#galleryEmpty");
    const photos = []; let selectedPhoto = -1;
    const selectPhoto = index => {
      const photo = photos[index]; if (!photo) return;
      selectedPhoto = index; preview.src = photo.url; preview.hidden = false; empty.hidden = true;
      grid.querySelectorAll("[data-photo-index]").forEach(item => item.classList.toggle("is-selected", Number(item.dataset.photoIndex) === index));
    };
    picker.addEventListener("change", event => {
      [...event.target.files].filter(file => file.type.startsWith("image/")).forEach(file => photos.push({name:file.name,url:URL.createObjectURL(file)}));
      grid.innerHTML = "";
      photos.forEach((photo,index) => {
        const button = document.createElement("button"); button.type = "button"; button.className = "wippix-gallery-thumb"; button.dataset.photoIndex = String(index);
        const img = document.createElement("img"); img.src = photo.url; img.alt = photo.name; img.loading = "lazy";
        const label = document.createElement("span"); label.textContent = photo.name;
        button.append(img,label); button.addEventListener("click", () => selectPhoto(index)); grid.append(button);
      });
      if (selectedPhoto < 0 && photos.length) selectPhoto(0);
      picker.value = "";
    });
  } else if (name === "Browser") {
    appContent.innerHTML = `
      <form class="browser-form" id="browserForm">
        <h3>Open a website</h3>
        <p>Enter a web address to open it in a new tab.</p>
        <input id="websiteAddress" type="text" inputmode="url" autocomplete="url" placeholder="example.com" required>
        <button type="submit">Open website ↗</button>
      </form>`;
    $("#browserForm").addEventListener("submit", event => {
      event.preventDefault();
      let address = $("#websiteAddress").value.trim();
      if (!/^https?:\/\//i.test(address)) address = `https://${address}`;
      try {
        const parsed = new URL(address);
        if (!["http:", "https:"].includes(parsed.protocol)) throw new Error("Unsupported address");
        window.open(parsed.href, "_blank", "noopener,noreferrer");
      } catch {
        showToast("Enter a valid website address.");
      }
    });
  } else if (name === "Task Manager" || name === "Security") {
    renderSystemApp(name);
  } else {
    if (!preserveFilesPath) filesPath = [];
    renderFilesApp();
  }
}

queryAll("[data-open]").forEach(button => {
  button.addEventListener("click", () => openApp(button.dataset.open, button));
});

const pinnedAppsKey = "desktop.pinned-apps.v1";
const appNames = ["App Library", "Files", "Browser", "Gallery", "Music", "Notes", "Settings", "Task Manager", "Security"];
const appIconNames = {
  "App Library": "finder",
  Files: "finder",
  Browser: "safari",
  Gallery: "photos",
  Music: "music",
  Notes: "notes",
  Settings: "system-settings",
  "Task Manager": "system-settings",
  Security: "system-settings"
};
let pinnedApps = [];
try { pinnedApps = JSON.parse(localStorage.getItem(pinnedAppsKey) || "[]").filter(name => appNames.includes(name) && name !== "Files"); }
catch { pinnedApps = []; }
function savePinnedApps() { localStorage.setItem(pinnedAppsKey, JSON.stringify(pinnedApps)); }
function updateDesktopPinHints() {
  queryAll(".dock-app[data-open]").forEach(button => {
    const pinned = pinnedApps.includes(button.dataset.open);
    button.title = `${button.dataset.open} · Right-click or long-press to ${pinned ? "unpin from" : "pin to"} desktop`;
  });
  queryAll(".start-menu [data-start-app]").forEach(button => {
    const name = button.dataset.startApp;
    button.title = name === "Files" ? "Files is already on the desktop" : `${name} · Right-click or long-press to ${pinnedApps.includes(name) ? "unpin from" : "pin to"} desktop`;
  });
}
function renderPinnedApps() {
  queryAll(".pinned-desktop-app", $(".desktop-icons")).forEach(item => item.remove());
  pinnedApps.forEach((name,index) => {
    const button = document.createElement("button");
    button.type = "button"; button.className = "desktop-icon pinned-desktop-app";
    button.dataset.open = name; button.dataset.pinnedApp = name;
    button.style.left = `${Math.max(12, workspace.clientWidth - 100)}px`; button.style.top = `${112 + index * 88}px`; button.style.right = "auto";
    button.title = `${name} · Right-click or long-press to unpin from desktop`;
    button.innerHTML = `<span class="pinned-app-art" aria-hidden="true"><span class="wippix-icon wippix-icon-${appIconNames[name]}"><img class="desktop-app-icon" src="assets/icons/desktop-${appIconNames[name]}.png?v=20261203-desktop-2" alt="" draggable="false"></span></span><span>${name}</span>`;
    button.addEventListener("click", () => openApp(name, button));
    $(".desktop-icons").appendChild(button);
    registerDesktopIconDrag(button);
    const saved = (() => { try { return JSON.parse(localStorage.getItem(desktopIconStorageKey) || "[]"); } catch { return []; } })();
    const savedPosition = saved.find(item => item.id === button.dataset.desktopIcon);
    if (savedPosition && Number.isFinite(savedPosition.x) && Number.isFinite(savedPosition.y)) {
      button.style.left = `${savedPosition.x}px`;
      button.style.top = `${savedPosition.y}px`;
    }
  });
}
function pinApp(name) {
  if (!appNames.includes(name) || name === "Files" || pinnedApps.includes(name)) return;
  pinnedApps.push(name); savePinnedApps(); renderPinnedApps(); updateDesktopPinHints(); showToast(`${name} pinned to desktop.`);
}
function unpinApp(name) {
  if (!pinnedApps.includes(name)) return;
  pinnedApps = pinnedApps.filter(item => item !== name); savePinnedApps(); renderPinnedApps(); updateDesktopPinHints(); showToast(`${name} unpinned.`);
}
renderPinnedApps();

// Restore user-hidden built-in desktop shortcuts without affecting their dock/start-menu apps.
try {
  const hiddenDefaults = JSON.parse(localStorage.getItem("desktop.hidden-default-icons") || "[]");
  if (hiddenDefaults.includes("Files")) document.querySelector('.desktop-icons [data-open="Files"]')?.remove();
  if (hiddenDefaults.includes("Recycling Bin")) $("#recycleBin")?.remove();
} catch {}
if (localStorage.getItem("desktop.icons-hidden") === "true") $(".desktop-icons")?.classList.add("desktop-icons-hidden");

// Desktop folders are backed by the Files app tree and retain their positions.
const desktopFolderStorageKey = "desktop.folder-shortcuts.v1";
let desktopFolderShortcuts = [];
try { desktopFolderShortcuts = JSON.parse(localStorage.getItem(desktopFolderStorageKey) || "[]"); }
catch { desktopFolderShortcuts = []; }
function saveDesktopFolderShortcuts() {
  try { localStorage.setItem(desktopFolderStorageKey, JSON.stringify(desktopFolderShortcuts)); }
  catch (error) { console.warn("Could not save desktop folders.", error); }
}
function renderDesktopFolders() {
  queryAll(".desktop-folder-icon", $(".desktop-icons")).forEach(icon => icon.remove());
  desktopFolderShortcuts.forEach(shortcut => {
    const folder = filesTree.children.find(item => item.name === shortcut.name);
    if (!folder) return;
    const button = document.createElement("button");
    button.type = "button";
    button.className = "desktop-icon desktop-folder-icon";
    button.dataset.folderName = folder.name;
    button.dataset.desktopIcon = `folder:${folder.name}`;
    let savedIconPositions = [];
    try { savedIconPositions = JSON.parse(localStorage.getItem(desktopIconStorageKey) || "[]"); } catch {}
    const savedIconPosition = savedIconPositions.find(item => item.id === button.dataset.desktopIcon);
    button.style.left = `${Number.isFinite(savedIconPosition?.x) ? savedIconPosition.x : Number.isFinite(shortcut.x) ? shortcut.x : 112}px`;
    button.style.top = `${Number.isFinite(savedIconPosition?.y) ? savedIconPosition.y : Number.isFinite(shortcut.y) ? shortcut.y : 20}px`;
    button.style.right = "auto";
    button.innerHTML = `<span class="folder-icon" aria-hidden="true"><svg class="desktop-folder-svg" viewBox="0 0 64 52" aria-hidden="true"><path d="M4 10a5 5 0 0 1 5-5h17l7 7h22a5 5 0 0 1 5 5v27a5 5 0 0 1-5 5H9a5 5 0 0 1-5-5Z" fill="url(#wippixFolderFill)" stroke="rgba(255,255,255,.78)" stroke-width="1.4"/><path d="M5 20h54l-5 23a5 5 0 0 1-5 4H10a5 5 0 0 1-5-5Z" fill="rgba(255,255,255,.22)"/><defs><linearGradient id="wippixFolderFill" x1="0" y1="0" x2="1" y2="1"><stop stop-color="#b8dcff"/><stop offset="1" stop-color="#568ed1"/></linearGradient></defs></svg></span><span class="desktop-folder-label" title="Click to rename"></span>`;
    const label = button.querySelector(".desktop-folder-label");
    label.textContent = folder.name;
    label.addEventListener("click", event => { event.stopPropagation(); beginDesktopFolderRename(button, label); });
    button.addEventListener("click", event => { if (!event.target.closest(".desktop-folder-label")) openDesktopFolder(folder.name, button); });
    $(".desktop-icons").appendChild(button);
    registerDesktopIconDrag(button);
  });
}
function beginDesktopFolderRename(button, label) {
  if (!button || !label || label.isContentEditable) return;
  const original = button.dataset.folderName || label.textContent;
  label.contentEditable = "true";
  label.spellcheck = false;
  label.classList.add("is-renaming");
  label.focus();
  const range = document.createRange(); range.selectNodeContents(label);
  const selection = window.getSelection(); selection.removeAllRanges(); selection.addRange(range);
  const finish = commit => {
    if (!label.isContentEditable) return;
    label.contentEditable = "false";
    label.classList.remove("is-renaming");
    const requested = label.textContent.trim().slice(0, 40);
    if (!commit || !requested) { label.textContent = original; return; }
    const folder = filesTree.children.find(item => item.name === original);
    if (!folder) { label.textContent = original; return; }
    if (filesTree.children.some(item => item !== folder && item.name.toLowerCase() === requested.toLowerCase())) {
      label.textContent = original; showToast("A folder with that name already exists."); return;
    }
    folder.name = requested;
    desktopFolderShortcuts.forEach(item => { if (item.name === original) item.name = requested; });
    saveFilesTree(); saveDesktopFolderShortcuts(); renderDesktopFolders(); showToast("Folder renamed.");
  };
  label.onkeydown = event => {
    if (event.key === "Enter") { event.preventDefault(); finish(true); }
    if (event.key === "Escape") { event.preventDefault(); finish(false); }
  };
  label.onblur = () => finish(true);
}
function openDesktopFolder(name, sourceElement = null) {
  filesPath = [name];
  if (!appBackdrop.hidden && activeAppName === "Files") {
    renderFilesApp();
    return;
  }
  openApp("Files", sourceElement || $(".desktop-folder-icon[data-folder-name]"), true);
}
function renameDesktopFolder(folder) {
  const nextName = prompt("Rename folder:", folder.name);
  if (!nextName || !nextName.trim()) return;
  const clean = nextName.trim().slice(0, 40);
  if (filesTree.children.some(item => item !== folder && item.name.toLowerCase() === clean.toLowerCase())) {
    showToast("A folder with that name already exists.");
    return;
  }
  const previous = folder.name;
  folder.name = clean;
  desktopFolderShortcuts.forEach(item => { if (item.name === previous) item.name = clean; });
  saveFilesTree();
  saveDesktopFolderShortcuts();
  renderDesktopFolders();
  showToast("Folder renamed.");
}
function removeDesktopFolderShortcut(folder) {
  desktopFolderShortcuts = desktopFolderShortcuts.filter(item => item.name !== folder.name);
  saveDesktopFolderShortcuts();
  renderDesktopFolders();
  showToast("Folder removed from Desktop. Its contents remain in Files.");
}
function createDesktopFolder() {
  const base = "Unnamed Folder";
  let clean = base, suffix = 2;
  while (filesTree.children.some(item => item.name.toLowerCase() === clean.toLowerCase())) clean = `${base} ${suffix++}`;
  filesTree.children.push({ name: clean, children: [] });
  const count = desktopFolderShortcuts.length;
  desktopFolderShortcuts.push({ name: clean, x: Math.max(12, workspace.clientWidth - 112), y: 112 + count * 92 });
  saveFilesTree();
  saveDesktopFolderShortcuts();
  renderDesktopFolders();
  const created = $(".desktop-folder-icon[data-folder-name]");
  const target = [...queryAll(".desktop-folder-icon", $(".desktop-icons"))].find(item => item.dataset.folderName === clean);
  if (target) {
    const label = target.querySelector(".desktop-folder-label");
    beginDesktopFolderRename(target, label);
  }
  showToast("Folder created. Click its name to rename it.");
}
function desktopActionIcon(label) {
  const paths = {
    "New Folder": '<path d="M3 7a2 2 0 0 1 2-2h6l2 2h6a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2Z"/><path d="M12 10v6m-3-3h6"/>',
    "Arrange Icons": '<rect x="4" y="4" width="6" height="6" rx="1"/><rect x="14" y="4" width="6" height="6" rx="1"/><rect x="4" y="14" width="6" height="6" rx="1"/><rect x="14" y="14" width="6" height="6" rx="1"/>',
    "Hide Desktop Icons": '<rect x="3" y="5" width="18" height="14" rx="2"/><path d="m4 4 16 16"/>',
    "Show Desktop Icons": '<rect x="3" y="5" width="18" height="14" rx="2"/><path d="M8 10h.01M12 10h.01M16 10h.01M8 14h.01M12 14h.01M16 14h.01"/>',
    "Open": '<path d="M14 3h7v7m0-7-9 9"/><path d="M19 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h6"/>',
    "Open folder": '<path d="M3 7a2 2 0 0 1 2-2h6l2 2h6a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2Z"/>',
    "Rename": '<path d="m15 5 4 4M4 20l4-.8L19 8a2.1 2.1 0 0 0-3-3L5 16Z"/>',
    "Remove from Desktop": '<path d="M4 7h16M10 11v6m4-6v6M6 7l1 13h10l1-13M9 7V4h6v3"/>',
    "Pin to Desktop": '<path d="M12 3v18m-9-9h18"/>',
    "Unpin from Desktop": '<path d="M5 12h14"/>',
    "Refresh Desktop": '<path d="M20 7v5h-5M4 17v-5h5"/><path d="M5.5 9a7 7 0 0 1 12-2L20 12M4 12l2.5 5a7 7 0 0 0 12-2"/>',
    "Show Widgets": '<rect x="3" y="3" width="8" height="8" rx="2"/><rect x="13" y="3" width="8" height="8" rx="2"/><rect x="3" y="13" width="8" height="8" rx="2"/><rect x="13" y="13" width="8" height="8" rx="2"/>',
    "Open Settings": '<circle cx="12" cy="12" r="3"/><path d="m19.4 15 .1.1 1.4 1.1-1.4 2.4-1.7-.7a8 8 0 0 1-1.6.9l-.3 1.8h-2.8l-.3-1.8a8 8 0 0 1-1.6-.9l-1.7.7-1.4-2.4 1.4-1.1A8 8 0 0 1 7.5 13l-1.8-.3V9.9l1.8-.3a8 8 0 0 1 .8-1.7L7.6 6.2l2.4-1.4 1.1 1.4a8 8 0 0 1 1.8-.1l.3-1.8H16l.3 1.8a8 8 0 0 1 1.7.8l1.7-.7 1.4 2.4-1.4 1.1a8 8 0 0 1 .1 1.8l1.8.3v2.8l-1.8.3"/>'
  };
  const path = paths[label] || '<circle cx="12" cy="12" r="8"/><path d="M12 8v8m-4-4h8"/>';
  return `<svg viewBox="0 0 24 24" aria-hidden="true" focusable="false">${path}</svg>`;
}
function showDesktopContextMenu(event) {
  event.preventDefault();
  playUISound("open");
  hideIconContextMenu();
  iconContextMenu = document.createElement("div");
  iconContextMenu.className = "icon-context-menu glass-panel";
  const addAction = (label, callback) => {
    const button = document.createElement("button");
    button.type = "button";
    button.innerHTML = `<span class="context-action-icon">${desktopActionIcon(label)}</span><span>${label}</span>`;
    button.addEventListener("click", () => { hideIconContextMenu(); callback(); });
    iconContextMenu.appendChild(button);
  };
  addAction("New Folder", createDesktopFolder);
  addAction("Customize Lock Screen…", () => window.WippixWindowsSync?.openLockCustomizer?.());
  addAction(localStorage.getItem("desktop.icon-snap") === "off" ? "Enable Icon Snapping" : "Disable Icon Snapping", () => { const enabled = localStorage.getItem("desktop.icon-snap") !== "off"; localStorage.setItem("desktop.icon-snap", enabled ? "off" : "on"); showToast(enabled ? "Icon snapping disabled." : "Icon snapping enabled."); });
  addAction("Arrange Icons", () => {
    if (window.WippixWindowsSync?.getDesktopItems?.().length) {
      window.WippixWindowsSync.arrangeDesktopIcons();
      return;
    }
    const placement = localStorage.getItem("desktop.icon-placement.v1") || "left";
    const icons = getDesktopIcons().filter(icon => getComputedStyle(icon).display !== "none");
    const bounds = workspace.getBoundingClientRect();
    const cellW = 102;
    const cellH = 104;
    const usableH = Math.max(320, bounds.height - 116);
    const rowsPerCol = Math.max(3, Math.floor(usableH / cellH));
    icons.forEach((icon, index) => {
      const col = Math.floor(index / rowsPerCol);
      const row = index % rowsPerCol;
      const left = placement === "right"
        ? Math.max(12, bounds.width - 18 - (col + 1) * cellW + 10)
        : Math.min(Math.max(12, bounds.width - 96), 16 + col * cellW);
      icon.style.left = `${left}px`;
      icon.style.top = `${16 + row * cellH}px`;
      icon.style.right = "auto";
      icon.style.bottom = "auto";
      icon.style.transform = "none";
    });
    saveDesktopIcons();
    showToast("Desktop icons arranged in a clean grid.");
  });
  const iconsHidden = localStorage.getItem("desktop.icons-hidden") === "true";
  addAction(iconsHidden ? "Show Desktop Icons" : "Hide Desktop Icons", () => {
    const hidden = !document.querySelector(".desktop-icons").classList.contains("desktop-icons-hidden");
    document.querySelector(".desktop-icons").classList.toggle("desktop-icons-hidden", hidden);
    localStorage.setItem("desktop.icons-hidden", String(hidden));
    showToast(hidden ? "Desktop icons hidden." : "Desktop icons restored.");
  });
  addAction("Refresh Desktop", () => {
    window.dispatchEvent(new Event("resize"));
    window.dispatchEvent(new CustomEvent("comet:glass-refresh"));
    showToast("Desktop refreshed.");
  });
  addAction("Show Widgets", () => {
    const button = document.querySelector("#showWidgetsButton, #mobileWidgetsButton");
    button?.click();
  });
  addAction("Open Settings", () => document.querySelector("#openSettings")?.click());
  document.body.appendChild(iconContextMenu);
  iconContextMenu.style.left = `${Math.max(8, Math.min(event.clientX, innerWidth - 205))}px`;
  iconContextMenu.style.top = `${Math.max(8, Math.min(event.clientY, innerHeight - 270))}px`;
}
renderDesktopFolders();

let iconContextMenu = null;
function hideIconContextMenu() { iconContextMenu?.remove(); iconContextMenu = null; }
function showIconContextMenu(event, name, pinned, folder = null) {
  event.preventDefault();
  event.stopPropagation();
  playUISound("open");
  hideIconContextMenu();
  iconContextMenu = document.createElement("div");
  iconContextMenu.className = "icon-context-menu glass-panel";
  const addAction = (label, callback) => {
    const button = document.createElement("button");
    button.type = "button";
    button.innerHTML = `<span class="context-action-icon">${desktopActionIcon(label)}</span><span>${label}</span>`;
    button.addEventListener("click", () => { hideIconContextMenu(); callback(); });
    iconContextMenu.appendChild(button);
  };
  if (folder) {
    addAction("Open folder", () => openDesktopFolder(folder.name));
    addAction("Rename", () => {
      const node = [...queryAll(".desktop-folder-icon", $(".desktop-icons"))].find(item => item.dataset.folderName === folder.name);
      if (node) beginDesktopFolderRename(node, node.querySelector(".desktop-folder-label"));
    });
    addAction("Remove from Desktop", () => removeDesktopFolderShortcut(folder));
  } else {
    const sourceIcon = event.target.closest(".desktop-icon");
    if (sourceIcon && (sourceIcon.dataset.open === "Files" || sourceIcon.id === "recycleBin")) {
      addAction("Open", () => name === "Recycling Bin" ? openRecycleBin({ currentTarget: $("#recycleBin") }) : openApp(name, sourceIcon));
      addAction("Unpin from Desktop", () => {
        sourceIcon.remove();
        const key = "desktop.hidden-default-icons";
        let hidden = []; try { hidden = JSON.parse(localStorage.getItem(key) || "[]"); } catch {}
        if (!hidden.includes(name)) hidden.push(name);
        localStorage.setItem(key, JSON.stringify(hidden));
        showToast(`${name} removed from Desktop.`);
      });
    } else {
      addAction("Open", () => name === "Recycling Bin" ? openRecycleBin({ currentTarget: $("#recycleBin") }) : openApp(name, event.target.closest(".desktop-icon, .dock-app")));
      if (name !== "Files" && name !== "Recycling Bin" && appNames.includes(name)) {
        addAction(pinned ? "Unpin from Desktop" : "Pin to Desktop", () => pinned ? unpinApp(name) : pinApp(name));
      }
    }
  }
  document.body.appendChild(iconContextMenu);
  const x = Math.min(event.clientX, innerWidth - 205), y = Math.min(event.clientY, innerHeight - 150);
  iconContextMenu.style.left = `${Math.max(8,x)}px`;
  iconContextMenu.style.top = `${Math.max(8,y)}px`;
}
workspace.addEventListener("contextmenu", event => {
  const folderIcon = event.target.closest(".desktop-folder-icon");
  if (folderIcon) {
    const folder = filesTree.children.find(item => item.name === folderIcon.dataset.folderName);
    if (folder) showIconContextMenu(event, folder.name, false, folder);
    return;
  }
  const icon = event.target.closest(".desktop-icon");
  if (icon) {
    const name = icon.dataset.open || (icon.id === "recycleBin" ? "Recycling Bin" : "");
    if (name) showIconContextMenu(event, name, Boolean(icon.dataset.pinnedApp));
    return;
  }
  if (event.target.closest(".dock-app[data-open]")) return;
  showDesktopContextMenu(event);
});
queryAll(".dock-app[data-open]").forEach(button => button.addEventListener("contextmenu", event => showIconContextMenu(event, button.dataset.open, pinnedApps.includes(button.dataset.open))));
updateDesktopPinHints();
document.addEventListener("click", event => { if (iconContextMenu && !iconContextMenu.contains(event.target)) hideIconContextMenu(); });
document.addEventListener("keydown", event => { if (event.key === "Escape") hideIconContextMenu(); });


// Start Menu
const startMenuButton = $("#startMenuButton");
let startMenuPanel = null;
let startMenuClosing = false;

function closeStartMenu() {
  if (!startMenuPanel || startMenuClosing) return;
  playUISound("close");
  startMenuClosing = true;
  const closingPanel = startMenuPanel;
  startMenuPanel = null;
  startMenuButton.setAttribute("aria-expanded", "false");
  closingPanel.classList.remove("is-open");
  closingPanel.classList.add("is-closing");
  const finishClosing = () => {
    closingPanel.remove();
    startMenuClosing = false;
  };
  closingPanel.addEventListener("transitionend", event => {
    if (event.target === closingPanel && event.propertyName === "transform") finishClosing();
  }, { once: true });
  window.setTimeout(finishClosing, 420);
}

function openStartMenu() {
  if (startMenuPanel || startMenuClosing) return;
  playUISound("open");
  startMenuPanel = document.createElement("section");
  startMenuPanel.className = "start-menu glass-panel";
  startMenuPanel.setAttribute("aria-label", "Start Menu");
  startMenuPanel.innerHTML = `
    <div class="start-menu-heading">
      <div>
        <span class="start-menu-eyebrow">WIPPIX DESKTOP</span>
        <h2>Welcome back</h2>
      </div>
      <span class="start-menu-orb" aria-hidden="true">✦</span>
    </div>
    <label class="start-menu-search">
      <span aria-hidden="true">⌕</span>
      <input id="startMenuSearch" type="search" placeholder="Search apps" autocomplete="off">
    </label>
    <div class="start-menu-section-title"><strong>Apps</strong><span>Windows</span></div>
    <div class="start-menu-apps">
      <button class="start-menu-app" type="button" data-start-item data-start-app="App Library" data-search="app library all installed windows apps">
        <span class="start-menu-app-icon" aria-hidden="true">▦</span><span>App Library</span>
      </button>
      <button class="start-menu-app" type="button" data-start-item data-start-action="settings" data-start-app="Settings" data-search="settings preferences">
        <span class="start-menu-app-icon wippix-icon wippix-icon-system-settings" aria-hidden="true"></span><span>Settings</span>
      </button>
    </div>
    <p class="start-menu-empty" hidden>No apps found</p>
    <div class="start-menu-footer">
      <span><span class="start-menu-user-dot"></span> Local user</span>
      <span>Local profile</span>
    </div>
  `;
  document.body.appendChild(startMenuPanel);
  // Installed Windows apps are opened from App Library; no demo app shortcuts are injected here.
  // Commit the hidden starting styles before applying the open state.
  void startMenuPanel.offsetWidth;
  startMenuButton.setAttribute("aria-expanded", "true");
  startMenuPanel.addEventListener("contextmenu", event => {
    const item = event.target.closest("[data-start-app]");
    if (!item || item.dataset.startApp === "Files") return;
    showIconContextMenu(event, item.dataset.startApp, pinnedApps.includes(item.dataset.startApp));
  });
  startMenuPanel.addEventListener("click", event => {
    const windowsApp = event.target.closest("[data-windows-app-id]");
    if (windowsApp) { closeStartMenu(); window.chrome?.webview?.hostObjects?.wippixSystem?.LaunchInstalledApp(windowsApp.dataset.windowsAppId); return; }
    const item = event.target.closest("[data-start-app], [data-start-action]");
    if (!item) return;
    closeStartMenu();
    if (item.dataset.startAction === "settings") {
      $("#openSettings").click();
    } else if (item.dataset.startApp) {
      openApp(item.dataset.startApp, item);
    }
  });
  const search = $("#startMenuSearch", startMenuPanel);
  const items = queryAll("[data-start-item]", startMenuPanel);
  const emptyState = $(".start-menu-empty", startMenuPanel);
  search.addEventListener("input", () => {
    const query = search.value.trim().toLowerCase();
    let visibleCount = 0;
    items.forEach(item => {
      const matches = !query || item.dataset.search.includes(query) || item.textContent.toLowerCase().includes(query);
      item.hidden = !matches;
      if (matches) visibleCount++;
    });
    emptyState.hidden = visibleCount !== 0;
  });
  requestAnimationFrame(() => {
    startMenuPanel?.classList.add("is-open");
    search.focus();
  });
}

window.addEventListener("wippix:apps-ready", () => window.WippixRefreshAppLibrary?.());

startMenuButton.addEventListener("click", event => {
  event.stopPropagation();
  openApp("Files", startMenuButton);
});

document.addEventListener("click", event => {
  if (startMenuPanel && !startMenuPanel.contains(event.target) && event.target !== startMenuButton) {
    closeStartMenu();
  }
});

document.addEventListener("keydown", event => {
  if (event.key === "Escape") closeStartMenu();
});


function dismissAppWindow(mode = "close") {
  if (appBackdrop.hidden || appWindowBusy) return;
  appWindowBusy = true;

  // Remove fullscreen before measuring the window's flight back to its icon.
  appWindow.classList.remove("is-maximized", "is-snapped", "is-origin-opening", "is-opening", "is-closing", "is-minimizing");
  delete appWindow.dataset.snap;
  delete appWindow.dataset.snapPreview;
  appWindow.style.removeProperty("--window-snap");
  appWindow.style.removeProperty("left");
  appWindow.style.removeProperty("top");
  appWindow.style.removeProperty("width");
  appWindow.style.removeProperty("height");
  appBackdrop.classList.remove("is-maximized", "is-closing", "is-minimizing");
  void appWindow.offsetWidth;

  if (mode === "minimize") {
    playUISound("close");
    setWindowOrigin(appOriginElement);
    void appWindow.offsetWidth;
    appIsMinimized = true;
    appWindow.classList.add("is-minimizing");

    // Keep the backdrop fully visible; fading it would hide the actual Genie motion.
    window.setTimeout(() => {
      appWindow.classList.remove("is-minimizing");
      appBackdrop.hidden = true;
      appWindow.style.setProperty("--window-drag-x","0px");
      appWindow.style.setProperty("--window-drag-y","0px");
      appWindow.style.removeProperty("--window-snap");
      delete appWindow.dataset.snap;
      delete appWindow.dataset.snapPreview;
      appWindowBusy = false;
    }, 620);
  } else {
    playUISound("close");
    appIsMinimized = false;
    appWindow.classList.add("is-closing");
    window.setTimeout(() => {
      appWindow.classList.remove("is-closing");
      appBackdrop.hidden = true;
      appBackdrop.classList.remove("settings-companion-open");
      $("#settingsBackdrop")?.classList.remove("settings-companion-open");
      activeAppName = null;
      appOriginElement = null;
      appWindowBusy = false;
    }, 360);
  }
}

$(".window-lights").addEventListener("click", event => {
  const control = event.target.closest("[data-window-action]");
  if (!control) return;
  const action = control.dataset.windowAction;
  if (action === "close") dismissAppWindow("close");
  if (action === "minimize") dismissAppWindow("minimize");
  if (action === "maximize") {
    setAppWindowMaximized(!appWindow.classList.contains("is-maximized"));
  }
});

appBackdrop.addEventListener("click", event => {
  if (event.target === appBackdrop) dismissAppWindow("close");
});

// Desktop system menu — static HTML, delegated click handling.
const brandButton = document.getElementById("brandButton");
const systemMenu = document.getElementById("cometSystemMenu");

function openCreditsPage() {
  playUISound("open");
  const screen = $("#creditsScreen");
  screen.classList.remove("is-closing");
  screen.classList.add("is-open");
  screen.setAttribute("aria-hidden", "false");
  document.body.classList.add("credits-open");
  $("#closeCreditsScreen").focus();
}

function closeCreditsPage() {
  const screen = $("#creditsScreen");
  if (!screen.classList.contains("is-open")) return;
  playUISound("close");
  screen.classList.remove("is-open");
  screen.classList.add("is-closing");
  screen.setAttribute("aria-hidden", "true");
  document.body.classList.remove("credits-open");
  window.setTimeout(() => screen.classList.remove("is-closing"), 420);
}

const creditsMarkup = `
  <p><strong>Coder, developer, and maker:</strong> Dnl24x</p>
`;
$("#creditsPageContent").innerHTML = creditsMarkup;
$("#settingsCreditsToggle").addEventListener("click", openCreditsPage);
$("#closeCreditsScreen").addEventListener("click", closeCreditsPage);
$("#creditsScreen").addEventListener("click", event => {
  if (event.target.id === "creditsScreen") closeCreditsPage();
});

function setCometMenuOpen(open, fromLockScreen = false) {
  if (!brandButton || !systemMenu) return;
  systemMenu.hidden = !open;
  systemMenu.classList.toggle("is-open", open);
  systemMenu.classList.toggle("lock-menu-open", open && fromLockScreen);
  systemMenu.dataset.menuContext = open && fromLockScreen ? "lock-screen" : "desktop";
  const menuTitle = systemMenu.querySelector(".system-menu-heading strong");
  const menuSubtitle = systemMenu.querySelector(".system-menu-heading small");
  if (menuTitle) menuTitle.textContent = fromLockScreen && open ? "Power options" : "Wippix Desktop";
  if (menuSubtitle) menuSubtitle.textContent = fromLockScreen && open ? "Lock screen" : "System menu";
  brandButton.setAttribute("aria-expanded", String(open && !fromLockScreen));
  $("#lockPowerButton")?.setAttribute("aria-expanded", String(open && fromLockScreen));
  if (open && fromLockScreen) {
    systemMenu.style.setProperty("top", "auto", "important");
    systemMenu.style.setProperty("left", "auto", "important");
    systemMenu.style.setProperty("right", "22px", "important");
    systemMenu.style.setProperty("bottom", "82px", "important");
    systemMenu.style.setProperty("transform-origin", "bottom right", "important");
  } else {
    ["top", "left", "right", "bottom", "transform-origin"].forEach(property => systemMenu.style.removeProperty(property));
  }
  if (open) {
    playUISound("open");
    const firstItem = systemMenu.querySelector("button");
    firstItem?.focus({ preventScroll: true });
  } else {
    systemMenu.classList.remove("is-open", "lock-menu-open");
  }
}

function closeCometMenu() {
  setCometMenuOpen(false);
}

async function runCometMenuAction(action) {
  closeCometMenu();
  switch (action) {
    case "settings":
      $("#openSettings").click();
      break;
    case "lock-screen":
      openLockScreen();
      break;
    case "credits":
      openCreditsPage();
      break;
    case "sleep":
    case "restart":
    case "shutdown": {
      const actionLabel = action === "sleep" ? "put Windows to sleep" : action === "restart" ? "restart Windows" : "shut down Windows";
      if (!window.confirm("Do you want Wippix to " + actionLabel + "?")) break;
      if (!windowsBridge) {
        showToast("Real Windows power actions are available in the installed Wippix desktop.");
        break;
      }
      try {
        const result = await windowsBridge.ExecutePowerAction(action);
        showToast(result);
      } catch {
        showToast("Windows could not complete that power action.");
      }
      break;
    }
  }
}

// Capture the button click before other UI handlers can swallow it.
document.addEventListener("click", event => {
  const lockPowerButton = event.target.closest("#lockPowerButton");
  if (lockPowerButton) {
    event.preventDefault();
    event.stopPropagation();
    setCometMenuOpen(systemMenu.hidden, true);
    return;
  }

  const button = event.target.closest("#brandButton");
  if (button) {
    event.preventDefault();
    event.stopPropagation();
    setCometMenuOpen(systemMenu.hidden);
    return;
  }

  const menuAction = event.target.closest("#cometSystemMenu [data-comet-action]");
  if (menuAction) {
    event.preventDefault();
    event.stopPropagation();
    runCometMenuAction(menuAction.dataset.cometAction);
    return;
  }

  if (!systemMenu.hidden && !systemMenu.contains(event.target)) closeCometMenu();
}, true);

document.addEventListener("keydown", event => {
  if (event.key === "Escape") {
    closeCreditsPage();
    dismissAppWindow("close");
    if (!$("#settingsBackdrop").hidden) playUISound("close");
    closeSettingsWindow();
    closeCometMenu();
  }
});

// Settings
const settingsBackdrop = $("#settingsBackdrop");

const iconGlassStyles = document.createElement("style");
iconGlassStyles.textContent = `
  .dock-app {
    position: relative;
    isolation: auto;
    overflow: visible;
    border: 0 !important;
    background: transparent !important;
    box-shadow: none !important;
    -webkit-backdrop-filter: none !important;
    backdrop-filter: none !important;
  }
  .dock-app::before { display: none !important; }
  .dock-app svg,
  .dock-app img {
    position: relative;
    z-index: 1;
    display: block;
    width: 60px;
    height: 60px;
    filter: drop-shadow(0 5px 7px rgba(0,0,0,.24));
  }
  body:not(.liquid-icons-off) .desktop-icon .folder-icon,
  body:not(.liquid-icons-off) .desktop-icon .bin-icon {
    position: relative;
    display: grid;
    place-items: center;
    width: 76px;
    height: 68px;
    overflow: hidden;
    border: 1px solid rgba(255,255,255,.38);
    border-radius: 21px;
    background:
      radial-gradient(130% 110% at 15% 0%, rgba(255,255,255,.34), transparent 52%),
      linear-gradient(145deg, rgba(255,255,255,.20), rgba(255,255,255,.035) 60%, rgba(106,178,255,.12)),
      rgba(18,34,54,.25);
    box-shadow:
      0 9px 22px rgba(0,0,0,.22),
      inset 0 1px 0 rgba(255,255,255,.56),
      inset 0 -1px 0 rgba(0,0,0,.16);
    -webkit-backdrop-filter: blur(18px) saturate(210%);
    backdrop-filter: blur(18px) saturate(210%);
  }
  body:not(.liquid-icons-off) .desktop-icon .folder-icon::before,
  body:not(.liquid-icons-off) .desktop-icon .bin-icon::before {
    content: "";
    position: absolute;
    inset: 1px;
    border-radius: inherit;
    pointer-events: none;
    background: linear-gradient(120deg, rgba(255,255,255,.26), transparent 45%, rgba(135,198,255,.10));
  }
  body:not(.liquid-icons-off) .desktop-icon .folder-icon svg,
  body:not(.liquid-icons-off) .desktop-icon .bin-icon svg {
    position: relative;
    z-index: 1;
  }
  body.liquid-icons-off .dock-app {
    border-color: transparent !important;
    background: transparent !important;
    -webkit-backdrop-filter: none !important;
    backdrop-filter: none !important;
    box-shadow: none !important;
  }
  body.liquid-icons-off .desktop-icon .folder-icon,
  body.liquid-icons-off .desktop-icon .bin-icon {
    border-color: transparent !important;
    background: transparent !important;
    box-shadow: none !important;
    -webkit-backdrop-filter: none !important;
    backdrop-filter: none !important;
  }
`;
document.head.appendChild(iconGlassStyles);

const iconGlassSetting = document.createElement("label");
iconGlassSetting.className = "setting-row";
iconGlassSetting.innerHTML = '<span><strong>Liquid Glass icons</strong><small>Glossy glass finish on desktop and dock icons</small></span><input id="liquidIconsToggle" type="checkbox" checked>';
$("#glassSlider").closest(".setting-row").insertAdjacentElement("afterend", iconGlassSetting);
const liquidIconsToggle = $("#liquidIconsToggle");

function setLiquidIcons(enabled) {
  document.body.classList.toggle("liquid-icons-off", !enabled);
}
setLiquidIcons(true);
const soundEffectsSetting = document.createElement("label");
soundEffectsSetting.className = "setting-row sound-effects-setting";
soundEffectsSetting.innerHTML = '<span><strong>UI sound effects</strong><small>Soft sounds for desktop animations</small></span><span class="sound-effects-controls"><input id="soundEffectsToggle" type="checkbox" aria-label="Enable UI sound effects"><input id="soundEffectsVolume" type="range" min="0" max="100" value="42" aria-label="UI sound volume"></span>';
iconGlassSetting.insertAdjacentElement("afterend", soundEffectsSetting);
const soundEffectsToggle = $("#soundEffectsToggle");
const soundEffectsVolume = $("#soundEffectsVolume");
soundEffectsToggle.checked = uiSoundsEnabled;
soundEffectsVolume.value = Math.round(uiSoundVolume * 100);
function setUISoundsEnabled(enabled) {
  uiSoundsEnabled = enabled;
  localStorage.setItem("desktop.ui-sounds", enabled ? "on" : "off");
}
soundEffectsToggle.addEventListener("change", event => {
  setUISoundsEnabled(event.target.checked);
  if (event.target.checked) playUISound("toggle");
});
soundEffectsVolume.addEventListener("input", event => {
  uiSoundVolume = Number(event.target.value) / 100;
  localStorage.setItem("desktop.ui-sound-volume", String(event.target.value));
  if (uiSoundsEnabled && uiSoundVolume > 0) playUISound("click");
});
const soundEffectsStyle = document.createElement("style");
soundEffectsStyle.textContent = '.sound-effects-controls{display:flex;align-items:center;gap:10px}.sound-effects-controls input[type="checkbox"]{width:17px;height:17px;accent-color:#d9efff}.sound-effects-controls input[type="range"]{width:88px;accent-color:white}';
document.head.appendChild(soundEffectsStyle);


$("#openSettings").addEventListener("click", () => {
  playUISound("open");
  settingsBackdrop.hidden = false;
  $("#closeSettings").focus();
});

function closeSettingsWindow() {
  settingsBackdrop.hidden = true;
  settingsBackdrop.classList.remove("settings-companion-open");
  appBackdrop.classList.remove("settings-companion-open");
}
$("#closeSettings").addEventListener("click", () => {
  playUISound("close");
  closeSettingsWindow();
});

settingsBackdrop.addEventListener("click", event => {
  if (event.target === settingsBackdrop) {
    playUISound("close");
    closeSettingsWindow();
  }
});

$("#glassSlider").addEventListener("input", event => {
  const value = Number(event.target.value) / 100;
  document.documentElement.style.setProperty("--glass-power", value);
  document.documentElement.style.setProperty("--glass-blur", `${10 + value * 14}px`);
  window.dispatchEvent(new CustomEvent("comet:glass-power", { detail: value }));
});

$("#motionToggle").addEventListener("change", event => {
  document.body.classList.toggle("reduce-motion", event.target.checked);
});

$("#wallpaperSelect").addEventListener("change", event => {
  if (event.target.value === "custom") {
    if (desktopWallpaperImage) {
      if (typeof window.setDesktopWallpaperImage === "function") window.setDesktopWallpaperImage(desktopWallpaperImage);
    } else {
      $("#desktopWallpaperUpload").click();
    }
    return;
  }
  // Selecting a built-in wallpaper returns from any uploaded photo to the shader background.
  desktopWallpaperImage = "";
  if (typeof window.setDesktopWallpaperImage === "function") window.setDesktopWallpaperImage("");
  const midnight = event.target.value === "midnight";
  document.body.classList.toggle("midnight", midnight);
  window.dispatchEvent(new CustomEvent("comet:wallpaper", { detail: event.target.value }));
});

// Wippix AI: separate floating assistant, launched from the menu bar.
const wippixAIButton = $("#wippixAIButton");
const wippixAIPanel = $("#wippixAIPanel");
const wippixAIForm = $("#wippixAIForm");
const wippixAIInput = $("#wippixAIInput");
const wippixAIMinimise = $("#wippixAIMinimise");
let wippixAIHideTimer = 0;

function openWippixAI() {
  window.clearTimeout(wippixAIHideTimer);
  wippixAIPanel.hidden = false;
  wippixAIPanel.setAttribute("aria-hidden", "false");
  wippixAIButton.setAttribute("aria-expanded", "true");
  requestAnimationFrame(() => {
    wippixAIPanel.classList.add("is-visible");
    requestAnimationFrame(() => wippixAIPanel.classList.add("is-open"));
  });
  window.setTimeout(() => wippixAIInput.focus(), 300);
  playUISound("open");
}

function minimiseWippixAI() {
  if (wippixAIPanel.hidden) return;
  wippixAIPanel.classList.remove("is-open", "is-visible");
  wippixAIPanel.setAttribute("aria-hidden", "true");
  wippixAIButton.setAttribute("aria-expanded", "false");
  wippixAIHideTimer = window.setTimeout(() => {
    wippixAIPanel.hidden = true;
    wippixAIInput.blur();
  }, 260);
  playUISound("close");
}

wippixAIButton.addEventListener("click", () => {
  if (wippixAIPanel.hidden) openWippixAI();
  else minimiseWippixAI();
});
wippixAIMinimise.addEventListener("click", minimiseWippixAI);
wippixAIForm.addEventListener("submit", event => {
  event.preventDefault();
  const prompt = wippixAIInput.value.trim();
  if (!prompt) return;
  // The current prototype has no connected AI service; keep the demo response explicit.
  showToast(`Wippix AI demo: “${prompt}”`);
  wippixAIInput.value = "";
});
document.addEventListener("pointerdown", event => {
  if (wippixAIPanel.hidden) return;
  if (!wippixAIPanel.contains(event.target) && !wippixAIButton.contains(event.target)) {
    minimiseWippixAI();
  }
});
document.addEventListener("keydown", event => {
  if (event.key === "Escape" && !wippixAIPanel.hidden) minimiseWippixAI();
});

// Persist appearance settings between visits
const appearanceStorageKey = "desktop.appearance.v1";
let desktopWallpaperImage = "";

// A dedicated image layer guarantees custom photos remain visible even if the
// WebGL wallpaper texture cannot be uploaded on a particular browser/GPU.
let customWallpaperLayer = null;
function setCustomWallpaperLayer(source) {
  const canvas = $("#wallpaperCanvas");
  if (!customWallpaperLayer) {
    customWallpaperLayer = document.createElement("img");
    customWallpaperLayer.id = "customWallpaperLayer";
    customWallpaperLayer.alt = "";
    customWallpaperLayer.setAttribute("aria-hidden", "true");
    Object.assign(customWallpaperLayer.style, {
      position: "fixed",
      inset: "0",
      width: "100%",
      height: "100%",
      objectFit: "cover",
      objectPosition: "center",
      zIndex: "0",
      pointerEvents: "none",
      display: "none"
    });
    document.body.insertBefore(customWallpaperLayer, document.body.firstChild);
  }
  if (source) {
    customWallpaperLayer.onload = () => {
      customWallpaperLayer.style.display = "block";
      if (canvas) canvas.style.visibility = "hidden";
    };
    customWallpaperLayer.onerror = () => {
      customWallpaperLayer.style.display = "none";
      if (canvas) canvas.style.visibility = "visible";
      showToast("This wallpaper could not be displayed. Try another image.");
    };
    customWallpaperLayer.src = source;
  } else {
    customWallpaperLayer.removeAttribute("src");
    customWallpaperLayer.style.display = "none";
    if (canvas) canvas.style.visibility = "visible";
  }
}
const glassWallpaperRenderer = window.setDesktopWallpaperImage;
window.setDesktopWallpaperImage = source => {
  setCustomWallpaperLayer(source);
  if (typeof glassWallpaperRenderer === "function") glassWallpaperRenderer(source);
};
function saveAppearance() {
  const appearance = {
    glass: $("#glassSlider").value,
    reduceMotion: $("#motionToggle").checked,
    wallpaper: $("#wallpaperSelect").value,
    wallpaperImage: desktopWallpaperImage,
    liquidIcons: liquidIconsToggle.checked,
    desktopIconScale: $("#desktopIconScale").value,
    dockScale: $("#dockScale").value,
    dockMagnification: $("#dockMagnificationToggle").checked
  };
  try {
    localStorage.setItem(appearanceStorageKey, JSON.stringify(appearance));
    return true;
  } catch (error) {
    console.warn("Desktop could not save appearance settings.", error);
    return false;
  }
}
try {
  const savedAppearance = JSON.parse(localStorage.getItem(appearanceStorageKey) || "null");
  if (savedAppearance) {
    if (Number.isFinite(Number(savedAppearance.glass))) {
      $("#glassSlider").value = String(Math.max(0, Math.min(100, Number(savedAppearance.glass))));
      $("#glassSlider").dispatchEvent(new Event("input", { bubbles: true }));
    }
    $("#motionToggle").checked = Boolean(savedAppearance.reduceMotion);
    $("#motionToggle").dispatchEvent(new Event("change", { bubbles: true }));
    liquidIconsToggle.checked = savedAppearance.liquidIcons !== false;
    liquidIconsToggle.dispatchEvent(new Event("change", { bubbles: true }));
    if (Number.isFinite(Number(savedAppearance.desktopIconScale))) $("#desktopIconScale").value = String(Math.max(75, Math.min(125, Number(savedAppearance.desktopIconScale))));
    if (Number.isFinite(Number(savedAppearance.dockScale))) $("#dockScale").value = String(Math.max(80, Math.min(120, Number(savedAppearance.dockScale))));
    $("#dockMagnificationToggle").checked = savedAppearance.dockMagnification !== false;
    applyDesktopSizing();
    if (["silver", "midnight", "custom"].includes(savedAppearance.wallpaper)) {
      $("#wallpaperSelect").value = savedAppearance.wallpaper;
      $("#wallpaperSelect").dispatchEvent(new Event("change", { bubbles: true }));
    }
    desktopWallpaperImage = typeof savedAppearance.wallpaperImage === "string" ? savedAppearance.wallpaperImage : "";
    if (desktopWallpaperImage && typeof window.setDesktopWallpaperImage === "function") {
      window.setDesktopWallpaperImage(desktopWallpaperImage);
    }
  }
} catch (error) {
  console.warn("Desktop appearance settings could not be restored.", error);
}
function applyDesktopSizing() {
  document.documentElement.style.setProperty("--desktop-icon-scale", String(Number($("#desktopIconScale").value || 100) / 100));
  document.documentElement.style.setProperty("--dock-scale", String(Number($("#dockScale").value || 100) / 100));
  document.body.classList.toggle("dock-magnification-off", !$("#dockMagnificationToggle").checked);
}
$("#desktopIconScale").addEventListener("input", () => { applyDesktopSizing(); saveAppearance(); });
$("#dockScale").addEventListener("input", () => { applyDesktopSizing(); saveAppearance(); });
$("#dockMagnificationToggle").addEventListener("change", () => { applyDesktopSizing(); saveAppearance(); });
applyDesktopSizing();

liquidIconsToggle.addEventListener("change", event => {
  setLiquidIcons(event.target.checked);
  saveAppearance();
});
$("#glassSlider").addEventListener("input", saveAppearance);
$("#motionToggle").addEventListener("change", saveAppearance);
$("#wallpaperSelect").addEventListener("change", saveAppearance);

// Custom wallpaper is staged in a live desktop preview and only persisted after Save.
let wallpaperPreview = null;
let wallpaperPreviewBar = null;

function ensureWallpaperPreviewBar() {
  if (wallpaperPreviewBar) return wallpaperPreviewBar;
  const style = document.createElement("style");
  style.id = "wallpaper-preview-styles";
  style.textContent = `
    body.wallpaper-preview-active #settingsBackdrop { display:none !important; }
    .wallpaper-preview-bar {
      position:fixed; z-index:120000; left:50%; bottom:112px; transform:translateX(-50%);
      display:flex; align-items:center; gap:12px; padding:10px 12px;
      border:1px solid rgba(255,255,255,.34); border-radius:24px;
      background:rgba(22,25,32,.48); -webkit-backdrop-filter:blur(24px) saturate(1.45);
      backdrop-filter:blur(24px) saturate(1.45); box-shadow:0 16px 50px rgba(0,0,0,.28);
    }
    .wallpaper-preview-bar[hidden]{display:none!important}
    .wallpaper-preview-label{padding:0 12px;color:rgba(255,255,255,.88);font:600 12px Manrope,system-ui,sans-serif;white-space:nowrap}
    .wallpaper-preview-action{min-width:112px;padding:12px 20px;border:1px solid rgba(255,255,255,.35);border-radius:17px;color:white;font:700 12px Manrope,system-ui,sans-serif;cursor:pointer;transition:transform .18s ease,filter .18s ease}
    .wallpaper-preview-action:hover{transform:translateY(-2px);filter:brightness(1.12)}
    .wallpaper-preview-save{background:linear-gradient(145deg,rgba(91,164,255,.92),rgba(47,105,210,.88));box-shadow:inset 0 1px rgba(255,255,255,.35),0 5px 18px rgba(30,90,190,.25)}
    .wallpaper-preview-cancel{background:linear-gradient(145deg,rgba(255,88,88,.92),rgba(190,39,55,.9));box-shadow:inset 0 1px rgba(255,255,255,.3),0 5px 18px rgba(150,20,35,.24)}
    @media(max-width:600px){.wallpaper-preview-bar{bottom:96px;width:calc(100% - 28px);justify-content:center;gap:8px;padding:9px}.wallpaper-preview-label{display:none}.wallpaper-preview-action{min-width:0;flex:1;padding:13px 12px}}
  `;
  document.head.append(style);
  wallpaperPreviewBar = document.createElement("div");
  wallpaperPreviewBar.className = "wallpaper-preview-bar";
  wallpaperPreviewBar.hidden = true;
  wallpaperPreviewBar.setAttribute("role", "group");
  wallpaperPreviewBar.setAttribute("aria-label", "Wallpaper preview actions");
  wallpaperPreviewBar.innerHTML = '<span class="wallpaper-preview-label">Previewing your desktop</span><button type="button" class="wallpaper-preview-action wallpaper-preview-cancel" id="cancelWallpaperPreview">Cancel</button><button type="button" class="wallpaper-preview-action wallpaper-preview-save" id="saveWallpaperPreview">Save</button>';
  document.body.append(wallpaperPreviewBar);
  $("#cancelWallpaperPreview").addEventListener("click", cancelWallpaperPreview);
  $("#saveWallpaperPreview").addEventListener("click", saveWallpaperPreview);
  return wallpaperPreviewBar;
}

function returnToDesktopWallpaperSettings(message) {
  document.body.classList.remove("wallpaper-preview-active");
  if (wallpaperPreviewBar) wallpaperPreviewBar.hidden = true;
  settingsBackdrop.hidden = false;
  settingsBackdrop.classList.remove("settings-companion-open");
  appBackdrop.classList.remove("settings-companion-open");
  const desktopTab = settingsBackdrop.querySelector('[data-settings-tab="desktop"]');
  if (desktopTab) desktopTab.click();
  showToast(message);
}

function cancelWallpaperPreview() {
  if (!wallpaperPreview) return;
  const previous = wallpaperPreview;
  wallpaperPreview = null;
  // Clear the native file input so the same photo can be selected again.
  $("#desktopWallpaperUpload").value = "";
  if (typeof window.setDesktopWallpaperImage === "function") {
    window.setDesktopWallpaperImage(previous.image);
  }
  document.body.classList.toggle("midnight", previous.midnight);
  $("#wallpaperSelect").value = previous.selection;
  returnToDesktopWallpaperSettings("Wallpaper change cancelled.");
}

function saveWallpaperPreview() {
  if (!wallpaperPreview) return;
  const candidate = wallpaperPreview.candidate;
  const previous = wallpaperPreview;
  desktopWallpaperImage = candidate;
  $("#wallpaperSelect").value = "custom";
  if (!saveAppearance()) {
    desktopWallpaperImage = previous.image;
    if (typeof window.setDesktopWallpaperImage === "function") window.setDesktopWallpaperImage(previous.image);
    document.body.classList.toggle("midnight", previous.midnight);
    showToast("Could not save this wallpaper. Try a smaller photo.");
    return;
  }
  wallpaperPreview = null;
  if (typeof window.setDesktopWallpaperImage === "function") window.setDesktopWallpaperImage(candidate);
  document.body.classList.remove("midnight");
  returnToDesktopWallpaperSettings("Wallpaper applied.");
}

function beginWallpaperPreview(candidate) {
  wallpaperPreview = {
    candidate,
    image: desktopWallpaperImage,
    selection: $("#wallpaperSelect").value,
    midnight: document.body.classList.contains("midnight")
  };
  if (typeof window.setDesktopWallpaperImage === "function") window.setDesktopWallpaperImage(candidate);
  document.body.classList.remove("midnight");
  closeSettingsWindow();
  document.body.classList.add("wallpaper-preview-active");
  ensureWallpaperPreviewBar().hidden = false;
}

$("#desktopWallpaperUpload").addEventListener("change", event => {
  const file = event.target.files?.[0];
  if (!file) return;
  if (!file.type.startsWith("image/")) {
    showToast("Choose an image file for the home-screen wallpaper.");
    event.target.value = "";
    return;
  }
  const reader = new FileReader();
  reader.onerror = () => showToast("That wallpaper photo could not be read.");
  reader.onload = () => {
    const image = new Image();
    image.onload = () => {
      const scale = Math.min(1, 1600 / image.width, 1000 / image.height);
      const photo = document.createElement("canvas");
      photo.width = Math.max(1, Math.round(image.width * scale));
      photo.height = Math.max(1, Math.round(image.height * scale));
      const context = photo.getContext("2d");
      if (!context) {
        showToast("This browser could not prepare that wallpaper photo.");
        return;
      }
      context.drawImage(image, 0, 0, photo.width, photo.height);
      const candidate = photo.toDataURL("image/jpeg", .82);
      beginWallpaperPreview(candidate);
    };
    image.onerror = () => showToast("That wallpaper photo could not be opened.");
    image.src = reader.result;
  };
  reader.readAsDataURL(file);
});

$("#clearDesktopWallpaper").addEventListener("click", () => {
  desktopWallpaperImage = "";
  $("#desktopWallpaperUpload").value = "";
  $("#wallpaperSelect").value = "silver";
  $("#wallpaperSelect").dispatchEvent(new Event("change", { bubbles: true }));
  saveAppearance();
  showToast("Default home-screen wallpaper restored.");
});

// Desktop lock screen: visual lock, optional local demo PIN, and personalisation.
const lockScreen = $("#lockScreen");
lockScreen.inert = true;
const lockPinPanel = $("#lockPinPanel");
const lockPinEntry = $("#lockPinEntry");
const lockPinKey = "desktop.lock-pin.v1";
const lockPrefsKey = "desktop.lock-screen.v1";
const lockAccountsKey = "desktop.lock-accounts.v1";
let lockQuickRecording = false;
let lockQuickMessageActive = false;
let lockUnlockTimer = null;

function readLockPrefs() {
  try {
    const saved = JSON.parse(localStorage.getItem(lockPrefsKey) || "{}");
    return saved && typeof saved === "object" && !Array.isArray(saved) ? saved : {};
  } catch { return {}; }
}
function saveLockPrefs() {
  const previous = readLockPrefs();
  const prefs = {
    ...previous,
    depth: $("#lockDepthToggle").checked,
    widgets: $("#lockWidgetsToggle").checked,
    notifications: $("#lockNotificationsToggle").checked,
    wallpaper: $("#lockWallpaperSelect").value,
    backgroundImage: previous.backgroundImage || "",
    greeting: $("#lockGreetingInput").value.trim() || "Welcome back"
  };
  localStorage.setItem(lockPrefsKey, JSON.stringify(prefs));
  applyLockPrefs(prefs);
}
function applyLockPrefs(prefs = readLockPrefs()) {
  const wallpaperMode = !prefs.wallpaper || prefs.wallpaper === "comet" ? "desktop" : prefs.wallpaper;
  lockScreen.classList.toggle("lock-depth-off", prefs.depth === false);
  const clockStyle = ["classic","soft","outline","glass","minimal"].includes(prefs.clockStyle) ? prefs.clockStyle : "glass";
  lockScreen.classList.remove("lock-clock-style-classic","lock-clock-style-soft","lock-clock-style-outline","lock-clock-style-glass","lock-clock-style-minimal");
  lockScreen.classList.add("lock-clock-style-" + clockStyle);
  lockScreen.style.setProperty("--lock-wallpaper-dim", String(Math.max(0,Math.min(65,Number(prefs.wallpaperDim ?? 18))) / 100));
  lockScreen.style.setProperty("--lock-glass-strength", String(Math.max(35,Math.min(100,Number(prefs.glassStrength ?? 82))) / 100));
  $("#lockAccountButton").parentElement.hidden = prefs.showAccount === false;
  $("#lockStatusBar").hidden = prefs.showStatusBar === false;
  ["desktop", "comet", "moonlit", "midnight", "aurora", "blue"].forEach(name => lockScreen.classList.toggle("lock-wallpaper-" + name, wallpaperMode === name));
  const wallpaper = $(".lock-screen-wallpaper");
  let desktopWallpaper = "";
  if (!prefs.backgroundImage && wallpaperMode === "desktop") {
    const desktopCanvas = document.getElementById("wallpaperCanvas");
    try { desktopWallpaper = window.getWippixDesktopWallpaperSnapshot?.() || (desktopCanvas ? desktopCanvas.toDataURL("image/jpeg", .88) : ""); } catch {}
  }
  wallpaper.style.backgroundImage = prefs.backgroundImage
    ? "url('" + prefs.backgroundImage + "')"
    : desktopWallpaper
      ? "url('" + desktopWallpaper + "')"
      : "";
  lockScreen.style.setProperty("--lock-clock-scale", String(Math.max(.65, Math.min(1.8, (Number(prefs.clockSize) || 100) / 100))));
  lockScreen.classList.toggle("lock-animations-off", prefs.animations === false);
  $("#lockQuickBar").hidden = !(lockQuickRecording || lockQuickMessageActive);
  const windowsNetworkConnected = !!(nativeSystemStatus?.wifiConnected || nativeSystemStatus?.ethernetConnected);
  $("#lockWifiToggle").classList.toggle("active", windowsNetworkConnected);
  $("#lockWifiToggle").setAttribute("aria-pressed", String(windowsNetworkConnected));
  $("#lockBluetoothToggle").classList.remove("active");
  $("#lockBluetoothToggle").setAttribute("aria-pressed", "false");
  $("#lockStatusBar").classList.toggle("is-empty", !windowsNetworkConnected);
  $("#lockStatusBar").classList.remove("one-active");
  wallpaper.style.backgroundSize = "cover";
  wallpaper.style.backgroundPosition = "center";
  $("#lockWidgets").hidden = prefs.widgets !== true;
  const lockWidgetCards = $("#lockWidgets .lock-widget");
  [prefs.widgetWeather === true, prefs.widgetNext === true, prefs.widgetCalendar === true].forEach((visible, index) => { if (lockWidgetCards[index]) lockWidgetCards[index].hidden = !visible; });
  $("#lockNotifications").hidden = prefs.notifications === false;
  $("#lockGreeting").textContent = prefs.greeting || "Welcome back";
  // Re-run the 0.5.1 renderer after legacy lock preferences are applied.
  window.WippixLockScreen051?.apply();
}
function updateLockClock() {
  const now = new Date();
  const lockClockPrefs = readLockPrefs();
  const timeOpts = {hour:"2-digit",minute:"2-digit",hour12:lockClockPrefs.clockFormat === "12"};
  if (lockClockPrefs.showSeconds === true) timeOpts.second = "2-digit";
  const timeText = new Intl.DateTimeFormat(undefined, timeOpts).format(now);
  const lockTimeEl = $("#lockTime");
  if (lockTimeEl && lockTimeEl.textContent !== timeText) {
    lockTimeEl.textContent = timeText;
    lockTimeEl.dataset.time = timeText;
  }
  const dateStyle = lockClockPrefs.dateStyle || "full";
  const dateText = dateStyle === "numeric"
    ? new Intl.DateTimeFormat(undefined, {year:"numeric",month:"2-digit",day:"2-digit"}).format(now)
    : dateStyle === "compact"
      ? new Intl.DateTimeFormat(undefined, {weekday:"short",month:"short",day:"numeric"}).format(now)
      : new Intl.DateTimeFormat(undefined, {weekday:"long",month:"long",day:"numeric"}).format(now);
  const lockDateEl = $("#lockDate");
  if (lockDateEl && lockDateEl.textContent !== dateText) lockDateEl.textContent = dateText;
  const legacyLockDate = $("#lockTopDate");
  const legacyDateText = new Intl.DateTimeFormat(undefined, {weekday:"short",month:"short",day:"numeric"}).format(now);
  if (legacyLockDate && legacyLockDate.textContent !== legacyDateText) legacyLockDate.textContent = legacyDateText;
}
updateLockClock();
setInterval(updateLockClock, 1000);
applyLockPrefs();
function refreshLockPinStatus() {
  let credential = null;
  try { credential = JSON.parse(localStorage.getItem(lockPinKey) || "null"); } catch {}
  const hasPin = Boolean(credential && credential.value);
  const label = credential?.type === "password" ? "password" : "PIN";
  $("#lockPinStatus").textContent = hasPin ? `A ${label} is enabled for this browser` : "No PIN or password is set · select your account to continue";
  $("#lockPinEntry").placeholder = hasPin ? `Enter ${label}` : "No code required";
  $("#lockCredentialPrompt").textContent = `Enter your ${label} to unlock`;
  lockPinEntry.inputMode = credential?.type === "password" ? "text" : "numeric";
  lockPinEntry.maxLength = credential?.type === "password" ? 32 : 8;
  lockPinEntry.setAttribute("aria-label", `Enter ${label}`);
}
function syncLockOverlayWithHost(isOpen) {
  let setupPrefs = {};
  try { setupPrefs = JSON.parse(localStorage.getItem("desktop.setup.v1") || "{}") || {}; } catch {}
  const alwaysOn = setupPrefs.lockScreen !== false && setupPrefs.alwaysOnLock !== false;
  window.chrome?.webview?.postMessage({ type: "wippix-lock-state", open: Boolean(isOpen), alwaysOn });
}

function openLockScreen() {
  window.clearTimeout(lockUnlockTimer);
  lockScreen.inert = false;
  lockScreen.classList.remove("is-unlocking");
  try { closeCometMenu(); } catch (error) { console.warn("Could not close the system menu before locking.", error); }
  try { applyLockPrefs(); } catch (error) { console.error("Some lock-screen preferences could not be applied.", error); }
  // Reveal the lock screen even if a saved preference or optional control fails.
  lockScreen.classList.add("is-visible");
  lockScreen.setAttribute("aria-hidden", "false");
  syncLockOverlayWithHost(true);
  try {
    lockPinPanel.hidden = true;
    lockPinEntry.value = "";
    $("#lockPinError").textContent = "";
    refreshLockPinStatus();
    updateLockClock();
    playUISound("lock");
  } catch (error) {
    console.error("The lock screen opened with limited controls.", error);
  }
}
function closeLockScreen() {
  if (!lockScreen.classList.contains("is-visible")) return;
  lockScreen.inert = true;
  lockScreen.classList.add("is-unlocking");
  lockPinPanel.hidden = true;
  lockPinEntry.value = "";
  playUISound("unlock");
  syncLockOverlayWithHost(false);
  window.playWippixDesktopEntrance?.(true);
  window.clearTimeout(lockUnlockTimer);
  lockUnlockTimer = window.setTimeout(() => {
    lockScreen.classList.remove("is-visible", "is-unlocking");
    lockScreen.setAttribute("aria-hidden", "true");
  }, 820);
}
function requestUnlock() {
  if (localStorage.getItem(lockPinKey)) {
    lockPinPanel.hidden = false;
    lockPinEntry.value = "";
    $("#lockPinError").textContent = "";
    setTimeout(() => lockPinEntry.focus(), 80);
  } else {
    closeLockScreen();
  }
}

$("#lockPinBack").addEventListener("click", () => { lockPinPanel.hidden = true; });
function submitLockPin() {
  let credential = null;
  try { credential = JSON.parse(localStorage.getItem(lockPinKey) || "null"); } catch {}
  if (!credential?.value) { closeLockScreen(); return; }
  if (lockPinEntry.value === credential.value) {
    closeLockScreen();
  } else {
    $("#lockPinError").textContent = "That entry doesn't match. Try again.";
    lockPinEntry.value = "";
    lockPinEntry.focus();
  }
}
$("#lockPinSubmit").addEventListener("click", submitLockPin);
lockPinEntry.addEventListener("keydown", event => { if (event.key === "Enter") submitLockPin(); });
function syncLockCustomizePanel() {
  const prefs = readLockPrefs();
  $("#lockScreenWidgetsToggle").checked = prefs.widgets === true;
  $("#lockWidgetWeather").checked = prefs.widgetWeather === true;
  $("#lockWidgetNext").checked = prefs.widgetNext === true;
  $("#lockWidgetCalendar").checked = prefs.widgetCalendar === true;
  $("#lockScreenNotificationsToggle").checked = prefs.notifications !== false;
  $("#lockScreenDepthToggle").checked = prefs.depth !== false;
  $("#lockScreenGreetingInput").value = prefs.greeting || "Welcome back";
  $("#lockScreenClockFormat").value = prefs.clockFormat === "12" ? "12" : "24";
  $("#lockScreenClockSize").min = "65";
  $("#lockScreenClockSize").max = "180";
  $("#lockScreenClockSize").step = "5";
  $("#lockScreenClockSize").value = String(Math.max(65, Math.min(180, Number(prefs.clockSize) || 100)));
  $("#lockScreenAnimationsToggle").checked = prefs.animations !== false;
  $("#lockScreenQuickActionsToggle").checked = prefs.quickActions !== false;
  $("#lockScreenClockStyle").value = ["classic","soft","outline","glass","minimal"].includes(prefs.clockStyle) ? prefs.clockStyle : "glass";
  $("#lockScreenWallpaperDim").value = String(Math.max(0,Math.min(65,Number(prefs.wallpaperDim ?? 18))));
  $("#lockScreenGlassStrength").value = String(Math.max(35,Math.min(100,Number(prefs.glassStrength ?? 82))));
  $("#lockScreenAccountToggle").checked = prefs.showAccount !== false;
  $("#lockScreenStatusToggle").checked = prefs.showStatusBar !== false;
  queryAll("[data-lock-wallpaper]").forEach(button => button.classList.toggle("selected", button.dataset.lockWallpaper === (!prefs.wallpaper || prefs.wallpaper === "comet" ? "desktop" : prefs.wallpaper)));
}
function saveLockCustomizePanel() {
  const prefs = readLockPrefs();
  prefs.widgets = $("#lockScreenWidgetsToggle").checked;
  prefs.widgetWeather = $("#lockWidgetWeather").checked;
  prefs.widgetNext = $("#lockWidgetNext").checked;
  prefs.widgetCalendar = $("#lockWidgetCalendar").checked;
  prefs.notifications = $("#lockScreenNotificationsToggle").checked;
  prefs.depth = $("#lockScreenDepthToggle").checked;
  prefs.greeting = $("#lockScreenGreetingInput").value.trim() || "Welcome back";
  prefs.clockFormat = $("#lockScreenClockFormat").value;
  prefs.clockSize = Number($("#lockScreenClockSize").value);
  prefs.animations = $("#lockScreenAnimationsToggle").checked;
  prefs.quickActions = $("#lockScreenQuickActionsToggle").checked;
  prefs.clockStyle = $("#lockScreenClockStyle").value;
  prefs.wallpaperDim = Number($("#lockScreenWallpaperDim").value);
  prefs.glassStrength = Number($("#lockScreenGlassStrength").value);
  prefs.showAccount = $("#lockScreenAccountToggle").checked;
  prefs.showStatusBar = $("#lockScreenStatusToggle").checked;
  localStorage.setItem(lockPrefsKey, JSON.stringify(prefs));
  applyLockPrefs(prefs);
  $("#lockWidgetsToggle").checked = prefs.widgets === true;
  $("#lockNotificationsToggle").checked = prefs.notifications;
  $("#lockDepthToggle").checked = prefs.depth;
  $("#lockGreetingInput").value = prefs.greeting;
}
let lockCustomizeCloseTimer = null;
function openLockCustomizePanel() {
  const panel = $("#lockCustomizePanel");
  if (panel?.classList.contains("lock-customize-settings-inline")) return;
  window.clearTimeout(lockCustomizeCloseTimer);
  syncLockCustomizePanel();
  panel.hidden = false;
  requestAnimationFrame(() => panel.classList.add("is-open"));
}
function closeLockCustomizePanel() {
  const panel = $("#lockCustomizePanel");
  if (!panel || panel.hidden || panel.classList.contains("lock-customize-settings-inline")) return;
  panel.classList.remove("is-open");
  window.clearTimeout(lockCustomizeCloseTimer);
  lockCustomizeCloseTimer = window.setTimeout(() => { panel.hidden = true; }, 300);
}
window.closeWippixLockCustomizePanel = closeLockCustomizePanel;
$("#lockQuickSettings")?.addEventListener("click", event => {
  event.preventDefault(); event.stopPropagation();
  const panel = $("#lockCustomizePanel");
  if (panel.hidden) openLockCustomizePanel();
  else closeLockCustomizePanel();
});
$("#closeLockCustomize")?.addEventListener("click", closeLockCustomizePanel);
$("#lockCustomizeDone").addEventListener("click", () => {
  saveLockCustomizePanel();
  showToast("Lock-screen settings saved.");
});
["lockScreenWidgetsToggle","lockWidgetWeather","lockWidgetNext","lockWidgetCalendar","lockScreenNotificationsToggle","lockScreenDepthToggle","lockScreenGreetingInput","lockScreenClockFormat","lockScreenClockSize","lockScreenAnimationsToggle","lockScreenQuickActionsToggle","lockScreenClockStyle","lockScreenWallpaperDim","lockScreenGlassStrength","lockScreenAccountToggle","lockScreenStatusToggle"].forEach(id => {
  $("#"+id).addEventListener("change", saveLockCustomizePanel);
});
queryAll("[data-lock-wallpaper]").forEach(button => button.addEventListener("click", () => {
  const prefs = readLockPrefs();
  prefs.wallpaper = button.dataset.lockWallpaper;
  prefs.backgroundImage = "";
  localStorage.setItem(lockPrefsKey, JSON.stringify(prefs));
  $("#lockWallpaperSelect").value = prefs.wallpaper;
  $("#lockWallpaperUpload").value = "";
  applyLockPrefs(prefs);
  syncLockCustomizePanel();
}));
$("#lockScreenPhotoInput").addEventListener("change", event => {
  const file = event.target.files?.[0];
  if (!file || !file.type.startsWith("image/")) return;
  const reader = new FileReader();
  reader.onload = () => {
    const image = new Image();
    image.onload = () => {
      const scale = Math.min(1,1600/image.width,1000/image.height);
      const canvas = document.createElement("canvas");
      canvas.width = Math.round(image.width*scale);
      canvas.height = Math.round(image.height*scale);
      canvas.getContext("2d").drawImage(image,0,0,canvas.width,canvas.height);
      const prefs = readLockPrefs();
      prefs.backgroundImage = canvas.toDataURL("image/jpeg",.82);
      prefs.wallpaper = "desktop";
      localStorage.setItem(lockPrefsKey,JSON.stringify(prefs));
      applyLockPrefs(prefs);
      syncLockCustomizePanel();
      showToast("Lock-screen photo applied.");
    };
    image.src = reader.result;
  };
  reader.readAsDataURL(file);
});
// Lock-screen power button opens the same Desktop system menu via delegated handling.
function readLockAccounts() {
  try {
    const saved = JSON.parse(localStorage.getItem(lockAccountsKey) || "null");
    if (Array.isArray(saved) && saved.length) return [...new Set(saved.map(name => String(name).trim()).filter(Boolean))].slice(0, 20);
  } catch {}
  let defaultName = "Daniel";
  try { defaultName = JSON.parse(localStorage.getItem("desktop.setup.v1") || "{}").name || defaultName; } catch {}
  return [defaultName, "Guest"];
}
let lockAccounts = readLockAccounts();
let activeLockAccount = localStorage.getItem("desktop.lock-account.v1") || lockAccounts[0];
if (!lockAccounts.includes(activeLockAccount)) activeLockAccount = lockAccounts[0];
function selectLockAccount(name) {
  if (!lockAccounts.includes(name)) return;
  activeLockAccount = name;
  localStorage.setItem("desktop.lock-account.v1", name);
  $("#lockAccountName").textContent = name;
  $("#lockAvatar").textContent = name.slice(0, 1).toUpperCase();
  $("#lockPinName").textContent = name;
  $("#lockPinAvatar").textContent = name.slice(0, 1).toUpperCase();
  $("#lockAccountMenu").hidden = true;
}
function renderLockAccounts() {
  const menu = $("#lockAccountMenu");
  const list = $("#lockAccountList");
  menu.replaceChildren();
  list.replaceChildren();
  lockAccounts.forEach((name, index) => {
    const choice = document.createElement("button");
    choice.type = "button";
    choice.dataset.account = name;
    choice.textContent = name;
    menu.appendChild(choice);
    const row = document.createElement("div");
    row.className = "lock-account-row";
    const label = document.createElement("span");
    label.textContent = name + (name === activeLockAccount ? " · Current" : "");
    row.appendChild(label);
    if (lockAccounts.length > 1) {
      const remove = document.createElement("button");
      remove.type = "button";
      remove.dataset.removeAccount = String(index);
      remove.textContent = "Remove";
      row.appendChild(remove);
    }
    list.appendChild(row);
  });
  $("#lockAccountStatus").textContent = lockAccounts.length + " of 20 accounts";
  selectLockAccount(activeLockAccount);
}
$("#lockAccountButton").addEventListener("click", requestUnlock);
$("#lockAccountMenu").addEventListener("click", event => {
  const choice = event.target.closest("[data-account]");
  if (choice) selectLockAccount(choice.dataset.account);
});
$("#addLockAccount").addEventListener("click", () => {
  const field = $("#lockAccountInput");
  const name = field.value.trim();
  if (!name) return showToast("Enter an account name.");
  if (lockAccounts.length >= 20) return showToast("You can add up to 20 accounts.");
  if (lockAccounts.some(item => item.toLowerCase() === name.toLowerCase())) return showToast("That account already exists.");
  lockAccounts.push(name);
  localStorage.setItem(lockAccountsKey, JSON.stringify(lockAccounts));
  field.value = "";
  selectLockAccount(name);
  renderLockAccounts();
  showToast("Account added.");
});
$("#lockAccountList").addEventListener("click", event => {
  const remove = event.target.closest("[data-remove-account]");
  if (!remove) return;
  if (lockAccounts.length <= 1) return showToast("Keep at least one account.");
  const index = Number(remove.dataset.removeAccount);
  const removed = lockAccounts[index];
  lockAccounts.splice(index, 1);
  localStorage.setItem(lockAccountsKey, JSON.stringify(lockAccounts));
  if (activeLockAccount === removed) activeLockAccount = lockAccounts[0];
  renderLockAccounts();
  showToast("Account removed.");
});
renderLockAccounts();
function updateLockNotificationSummary() {
  const feed = $("#lockNotificationFeed");
  const count = feed.querySelectorAll(".lock-notification").length;
  const summary = $("#lockNotificationSummary");
  const countBadge = $("#lockNotificationCount");
  const empty = $("#lockNotificationsEmpty");
  const expand = $("#expandLockNotifications");
  if (summary) summary.textContent = count === 0 ? "No new alerts" : count + (count === 1 ? " notification" : " notifications");
  if (countBadge) { countBadge.textContent = String(count); countBadge.hidden = count === 0; }
  if (empty) empty.hidden = count !== 0;
  if (expand) {
    expand.hidden = count <= 1;
    if (count <= 1) setLockNotificationsExpanded(false);
  }
}
function setLockNotificationsExpanded(expanded) {
  const hub = $("#lockNotifications");
  hub.classList.toggle("notifications-expanded", expanded);
  $("#expandLockNotifications").setAttribute("aria-expanded", String(expanded));
  $("#expandLockNotifications").textContent = expanded ? "Show less" : "Show all";
}
$("#expandLockNotifications").addEventListener("click", () => {
  setLockNotificationsExpanded(!$("#lockNotifications").classList.contains("notifications-expanded"));
});
$("#lockNotifications").addEventListener("click", event => {
  const dismiss = event.target.closest("[data-dismiss-notification]");
  if (dismiss) {
    event.preventDefault();
    event.stopPropagation();
    dismiss.closest(".lock-notification")?.remove();
    updateLockNotificationSummary();
    return;
  }
  const hub = $("#lockNotifications");
  const count = $("#lockNotificationFeed")?.querySelectorAll(".lock-notification").length || 0;
  if (count > 1 && event.target.closest("#lockNotificationFeed") && !hub.classList.contains("notifications-expanded")) {
    setLockNotificationsExpanded(true);
  }
});
$("#clearLockNotifications").addEventListener("click", () => {
  queryAll(".lock-notification", $("#lockNotificationFeed")).forEach(item => item.remove());
  setLockNotificationsExpanded(false);
  updateLockNotificationSummary();
});
function addLockNotification(appName, message, glyph = "✦") {
  const feed = $("#lockNotificationFeed");
  const card = document.createElement("article");
  card.className = "lock-notification";
  card.dataset.notificationId = "notification-" + Date.now();
  const icon = document.createElement("span");
  icon.className = "notification-app-icon notification-app-wippix";
  icon.textContent = glyph;
  const content = document.createElement("div");
  content.className = "lock-notification-content";
  const meta = document.createElement("div");
  meta.className = "lock-notification-meta";
  const name = document.createElement("strong");
  name.textContent = appName;
  const time = document.createElement("time");
  time.textContent = "Just now";
  const body = document.createElement("p");
  body.textContent = message;
  const dismiss = document.createElement("button");
  dismiss.className = "lock-notification-dismiss";
  dismiss.type = "button";
  dismiss.dataset.dismissNotification = "";
  dismiss.setAttribute("aria-label", "Dismiss " + appName + " notification");
  dismiss.textContent = "×";
  meta.append(name,time);
  content.append(meta,body);
  card.append(icon,content,dismiss);
  feed.append(card);
  updateLockNotificationSummary();
}
queryAll("[data-lock-quick]", lockScreen).forEach(button => button.addEventListener("click", () => {
  if (button.dataset.lockQuick === "record") {
    lockQuickRecording = !lockQuickRecording;
    button.hidden = !lockQuickRecording;
    $("#lockQuickBar").hidden = !(lockQuickRecording || lockQuickMessageActive);
  } else {
    const message = prompt("Quick message");
    if (message && message.trim()) {
      lockQuickMessageActive = true;
      button.hidden = false;
      $("#lockQuickBar").hidden = false;
      addLockNotification("Quick message", message.trim(), "✉");
      setLockNotificationsExpanded(false);
      button.setAttribute("aria-label", "Quick message sent");
      setTimeout(() => { lockQuickMessageActive = false; button.hidden = true; $("#lockQuickBar").hidden = !lockQuickRecording; }, 3500);
    }
  }
}));


$("#lockDepthToggle").addEventListener("change", saveLockPrefs);
$("#lockWidgetsToggle").addEventListener("change", saveLockPrefs);
$("#lockNotificationsToggle").addEventListener("change", saveLockPrefs);
$("#lockGreetingInput").addEventListener("change", saveLockPrefs);
$("#lockWallpaperSelect").addEventListener("change", saveLockPrefs);
$("#lockCredentialType").addEventListener("change", () => {
  $("#lockPinInput").placeholder = $("#lockCredentialType").value === "password" ? "New password (4–32 characters)" : "New 4–8 digit PIN";
});
const initialLockPrefs = readLockPrefs();
if (!initialLockPrefs.widgetDefaultsMigrated) {
  initialLockPrefs.widgets = false;
  initialLockPrefs.widgetWeather = false;
  initialLockPrefs.widgetNext = false;
  initialLockPrefs.widgetCalendar = false;
  initialLockPrefs.widgetDefaultsMigrated = true;
  try { localStorage.setItem(lockPrefsKey, JSON.stringify(initialLockPrefs)); } catch {}
}
if (!initialLockPrefs.defaultWallpaperMigrated) {
  if (!initialLockPrefs.backgroundImage) initialLockPrefs.wallpaper = "desktop";
  initialLockPrefs.widgets = false;
  initialLockPrefs.widgetWeather = false;
  initialLockPrefs.widgetNext = false;
  initialLockPrefs.widgetCalendar = false;
  initialLockPrefs.defaultWallpaperMigrated = true;
  try { localStorage.setItem(lockPrefsKey, JSON.stringify(initialLockPrefs)); } catch {}
}
$("#lockDepthToggle").checked = initialLockPrefs.depth !== false;
$("#lockWidgetsToggle").checked = initialLockPrefs.widgets === true;
$("#lockNotificationsToggle").checked = initialLockPrefs.notifications !== false;
$("#lockGreetingInput").value = initialLockPrefs.greeting || "Welcome back";
$("#lockWallpaperSelect").value = ["desktop","moonlit","midnight","aurora","blue"].includes(initialLockPrefs.wallpaper) ? initialLockPrefs.wallpaper : "desktop";
applyLockPrefs(initialLockPrefs);

// Custom lock-screen wallpaper: resize before saving so browser storage stays small.
$("#lockWallpaperUpload").addEventListener("change", event => {
  const file = event.target.files?.[0];
  if (!file) return;
  if (!file.type.startsWith("image/")) {
    showToast("Choose an image file.");
    event.target.value = "";
    return;
  }
  const reader = new FileReader();
  reader.onload = () => {
    const image = new Image();
    image.onload = () => {
      const scale = Math.min(1, 1600 / image.width, 1000 / image.height);
      const canvas = document.createElement("canvas");
      canvas.width = Math.round(image.width * scale);
      canvas.height = Math.round(image.height * scale);
      canvas.getContext("2d").drawImage(image, 0, 0, canvas.width, canvas.height);
      const prefs = readLockPrefs();
      prefs.backgroundImage = canvas.toDataURL("image/jpeg", .82);
      localStorage.setItem(lockPrefsKey, JSON.stringify(prefs));
      applyLockPrefs(prefs);
      showToast("Lock-screen wallpaper updated.");
    };
    image.onerror = () => showToast("That image could not be opened.");
    image.src = reader.result;
  };
  reader.readAsDataURL(file);
});
$("#clearLockWallpaper").addEventListener("click", () => {
  const prefs = readLockPrefs();
  prefs.backgroundImage = "";
  localStorage.setItem(lockPrefsKey, JSON.stringify(prefs));
  applyLockPrefs(prefs);
  $("#lockWallpaperUpload").value = "";
  showToast("Default lock-screen wallpaper restored.");
});
$("#saveLockPin").addEventListener("click", () => {
  const code = $("#lockPinInput").value;
  const type = $("#lockCredentialType").value;
  if (type === "pin" && !/^\d{4,8}$/.test(code)) {
    showToast("Choose a PIN with 4–8 digits.");
    return;
  }
  if (type === "password" && (code.length < 4 || code.length > 32)) {
    showToast("Choose a password with 4–32 characters.");
    return;
  }
  localStorage.setItem(lockPinKey, JSON.stringify({ type, value: code }));
  $("#lockPinInput").value = "";
  refreshLockPinStatus();
  showToast(`Lock-screen ${type} set.`);
});
$("#removeLockPin").addEventListener("click", () => {
  localStorage.removeItem(lockPinKey);
  $("#lockPinInput").value = "";
  refreshLockPinStatus();
  showToast("Lock-screen PIN removed.");
});
refreshLockPinStatus();

// Keep the startup & always-on 2nd-layer lock-screen toggles interactive and synced with Windows.
const startupLockToggle = $("#startupLockToggle");
const alwaysOnLockToggle = $("#alwaysOnLockToggle");
let savedSetup = {};
try { savedSetup = JSON.parse(localStorage.getItem("desktop.setup.v1") || "{}") || {}; } catch {}
const saveLockModePrefs = () => {
  try { savedSetup = JSON.parse(localStorage.getItem("desktop.setup.v1") || "{}") || {}; } catch { savedSetup = {}; }
  savedSetup.lockScreen = startupLockToggle ? startupLockToggle.checked : true;
  savedSetup.alwaysOnLock = alwaysOnLockToggle ? (savedSetup.lockScreen && alwaysOnLockToggle.checked) : true;
  if (alwaysOnLockToggle) alwaysOnLockToggle.disabled = !savedSetup.lockScreen;
  try { localStorage.setItem("desktop.setup.v1", JSON.stringify(savedSetup)); } catch {}
  syncLockOverlayWithHost(lockScreen.classList.contains("is-visible"));
};
if (startupLockToggle) {
  startupLockToggle.disabled = false;
  startupLockToggle.checked = savedSetup.lockScreen !== false;
  startupLockToggle.addEventListener("change", () => {
    if (alwaysOnLockToggle && !startupLockToggle.checked) alwaysOnLockToggle.checked = false;
    saveLockModePrefs();
    showToast(startupLockToggle.checked ? "Wippix lock screen enabled on startup." : "Wippix startup lock screen turned off.");
  });
}
if (alwaysOnLockToggle) {
  alwaysOnLockToggle.checked = savedSetup.lockScreen !== false && savedSetup.alwaysOnLock !== false;
  alwaysOnLockToggle.disabled = savedSetup.lockScreen === false;
  alwaysOnLockToggle.addEventListener("change", () => {
    saveLockModePrefs();
    showToast(alwaysOnLockToggle.checked ? "Wippix lock screen will appear after unlocking Windows." : "Always-on 2nd-layer lock screen turned off.");
  });
}
syncLockOverlayWithHost(lockScreen.classList.contains("is-visible"));

window.chrome?.webview?.addEventListener("message", event => {
  if (event?.data?.type === "windows-session-unlocked") {
    let prefs = {};
    try { prefs = JSON.parse(localStorage.getItem("desktop.setup.v1") || "{}") || {}; } catch {}
    if (prefs.lockScreen !== false && prefs.alwaysOnLock !== false) {
      openLockScreen();
    }
  }
});



// Expose the integrated lock screen to the startup/setup flow.
// User-created lock-screen glance cards. These are local demo widgets, saved per browser.
const customLockWidgetsKey="wippix.lock-widgets.custom.v1";
function readCustomLockWidgets(){try{const value=JSON.parse(localStorage.getItem(customLockWidgetsKey)||"[]");return Array.isArray(value)?value.filter(item=>item&&typeof item.text==="string").slice(0,6):[];}catch{return [];}}
function renderCustomLockWidgets(){
  const host=$("#lockWidgets");if(!host)return;
  host.querySelectorAll("[data-custom-lock-widget]").forEach(node=>node.remove());
  readCustomLockWidgets().forEach((item,index)=>{const card=document.createElement("article");card.className="lock-widget glass-panel liquid-surface lock-widget-custom";card.dataset.customLockWidget=String(index);const icon=document.createElement("span");icon.className="lock-widget-icon";icon.textContent="✦";const copy=document.createElement("div");const title=document.createElement("strong");title.textContent=item.title||"My widget";const text=document.createElement("small");text.textContent=item.text;copy.append(title,text);card.append(icon,copy);card.hidden=readLockPrefs().widgets!==true;host.append(card);});
}
function ensureLockWidgetStudio(){
  const panel=$("#lockCustomizePanel");if(!panel||panel.querySelector("#customLockWidgetStudio"))return;
  const section=document.createElement("div");section.className="lock-customize-section";section.id="customLockWidgetStudio";
  section.innerHTML='<strong>Custom glance cards</strong><p class="settings-note">Add up to six personal text cards to your lock screen.</p><div class="custom-lock-widget-list"></div><div class="custom-lock-widget-add"><input id="customLockWidgetTitle" maxlength="24" placeholder="Widget title"><input id="customLockWidgetText" maxlength="90" placeholder="A short note or reminder"><button type="button" id="addCustomLockWidget">Add widget</button></div>';
  const done=$("#lockCustomizeDone");(done?.parentElement||panel).insertBefore(section,done||null);
  const list=section.querySelector(".custom-lock-widget-list");
  const paint=()=>{list.innerHTML="";readCustomLockWidgets().forEach((item,index)=>{const row=document.createElement("div");row.className="custom-lock-widget-row";const label=document.createElement("span");label.textContent=(item.title||"My widget")+" — "+item.text;const remove=document.createElement("button");remove.type="button";remove.textContent="Remove";remove.addEventListener("click",()=>{const items=readCustomLockWidgets();items.splice(index,1);localStorage.setItem(customLockWidgetsKey,JSON.stringify(items));paint();renderCustomLockWidgets();});row.append(label,remove);list.append(row);});};
  section.querySelector("#addCustomLockWidget").addEventListener("click",()=>{const title=section.querySelector("#customLockWidgetTitle").value.trim();const text=section.querySelector("#customLockWidgetText").value.trim();if(!text)return showToast("Add some widget text first.");const items=readCustomLockWidgets();if(items.length>=6)return showToast("You can add up to six custom widgets.");items.push({title:title||"My widget",text});localStorage.setItem(customLockWidgetsKey,JSON.stringify(items));section.querySelector("#customLockWidgetTitle").value="";section.querySelector("#customLockWidgetText").value="";paint();renderCustomLockWidgets();showToast("Lock-screen widget added.");});
  paint();
}
ensureLockWidgetStudio();renderCustomLockWidgets();
const lockWidgetObserver=new MutationObserver(()=>{if(!$("#lockCustomizePanel")?.hidden)ensureLockWidgetStudio();});
lockWidgetObserver.observe($("#lockCustomizePanel"),{attributes:true,attributeFilter:["hidden"]});
updateLockNotificationSummary();
window.openCometLockScreen = openLockScreen;

function initWippixShellControls() {
  const controls = $("#wippixShellControls");
  const isDesktopHost = Boolean(window.chrome?.webview?.hostObjects?.wippixSystem);
  document.documentElement.classList.toggle("wippix-desktop-host", isDesktopHost);
  if (!controls) return;
  if (isDesktopHost) {
    controls.hidden = true;
    return;
  }
  controls.hidden = false;
  const tauriWindow = window.__TAURI__?.window?.getCurrentWindow?.() || null;
  const closeBtn = controls.querySelector('[data-shell-action="close"]');
  const minBtn = controls.querySelector('[data-shell-action="minimize"]');
  const maxBtn = controls.querySelector('[data-shell-action="maximize"]');

  closeBtn?.addEventListener("click", async () => {
    playUISound("close");
    if (tauriWindow?.close) {
      try { await tauriWindow.close(); return; } catch {}
    }
    if (!appBackdrop.hidden) dismissAppWindow("close");
    else openLockScreen?.();
  });

  minBtn?.addEventListener("click", async () => {
    playUISound("close");
    if (tauriWindow?.minimize) {
      try { await tauriWindow.minimize(); return; } catch {}
    }
    if (document.fullscreenElement && document.exitFullscreen) {
      try { await document.exitFullscreen(); } catch {}
    }
    if (!appBackdrop.hidden) dismissAppWindow("minimize");
  });

  maxBtn?.addEventListener("click", async () => {
    if (tauriWindow?.isMaximized && tauriWindow?.toggleMaximize) {
      try {
        const isMax = await tauriWindow.isMaximized();
        await tauriWindow.toggleMaximize();
        playUISound(isMax ? "close" : "open");
        maxBtn.setAttribute("aria-pressed", String(!isMax));
        return;
      } catch {}
    }
    if (document.fullscreenElement && document.exitFullscreen) {
      try {
        await document.exitFullscreen();
        playUISound("close");
        maxBtn.setAttribute("aria-pressed", "false");
        return;
      } catch {}
    } else if (document.documentElement.requestFullscreen) {
      try {
        await document.documentElement.requestFullscreen();
        playUISound("open");
        maxBtn.setAttribute("aria-pressed", "true");
        return;
      } catch {}
    }
    if (!appBackdrop.hidden) {
      const next = setAppWindowMaximized(!appWindow.classList.contains("is-maximized"));
      maxBtn.setAttribute("aria-pressed", String(next));
    }
  });
}
initWippixShellControls();

// Tell the native host that Wippix finished initialising its desktop controls.
window.chrome?.webview?.postMessage({ type: "wippix-ready" });

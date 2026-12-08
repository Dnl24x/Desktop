/* Wippix preferences: Security & Privacy and Windows-style keyboard shortcuts. */
(() => {
  const $ = (selector, root = document) => root.querySelector(selector);
  const modal = $("#settingsBackdrop .settings-modal");
  if (!modal) return;

  const header = $(".settings-header", modal);
  const originalNodes = [...modal.children].filter(node => node !== header);
  const general = document.createElement("section");
  general.className = "preferences-pane is-active";
  general.dataset.preferencesPane = "general";
  const quickTools = document.createElement("div");
  quickTools.className = "preferences-quick-tools";
  quickTools.innerHTML = '<span class="eyebrow">QUICK ACTIONS</span><div class="preferences-quick-actions"><button type="button" id="chooseWallpaperFromSettings">Choose wallpaper</button><button type="button" id="launchTaskManagerFromSettings">Open Task Manager</button></div>';
  general.appendChild(quickTools);
  originalNodes.forEach(node => general.appendChild(node));

  const nav = document.createElement("nav");
  nav.className = "preferences-tabs";
  nav.setAttribute("aria-label", "Settings categories");
  nav.innerHTML = [
    ["general", "General"],
    ["system", "System"],
    ["devices", "Devices"],
    ["personalization", "Personalization"],
    ["security", "Security & Privacy"],
    ["windows", "Windows integration"],
    ["shortcuts", "Keyboard Shortcuts"]
  ].map(([id,label], index) => `<button type="button" class="preferences-tab${index===0?" is-active":""}" data-preferences-tab="${id}" aria-selected="${index===0}">${label}</button>`).join("");

  const makeSettingsPane = (id, eyebrow, title, description, cards) => {
    const pane = document.createElement("section");
    pane.className = "preferences-pane";
    pane.dataset.preferencesPane = id;
    pane.innerHTML = `
      <div class="preferences-section-heading"><span class="eyebrow">${eyebrow}</span><h3>${title}</h3><p>${description}</p></div>
      <div class="preferences-security-grid">${cards.map(card => `
        <button type="button" class="preferences-security-card" ${card.action ? `data-windows-setting="${card.action}"` : card.lock ? 'data-wippix-lock-studio="true"' : card.secureLock ? 'data-wippix-secure-lock="true"' : card.wallpaper ? 'data-wippix-wallpaper="true"' : 'data-windows-setting="about"'}>
          <strong>${card.title}</strong><span>${card.description}</span>
        </button>`).join("")}</div>`;
    return pane;
  };

  const system = makeSettingsPane("system", "WIPPIX SYSTEM", "System", "Open the real Windows controls from the Wippix settings surface.", [
    {title:"Display",description:"Resolution, scaling and multiple displays",action:"display"},
    {title:"Sound",description:"Output, input and audio devices",action:"sound"},
    {title:"Power & battery",description:"Power mode and sleep settings",action:"power"},
    {title:"Storage",description:"Storage usage and cleanup",action:"storage"},
    {title:"About this PC",description:"Device information and Windows version",action:"about"},
    {title:"Windows Update",description:"Check Windows update status",action:"update"}
  ]);
  const devices = makeSettingsPane("devices", "CONNECTED HARDWARE", "Devices", "Manage connected devices through their native Windows controls.", [
    {title:"Bluetooth",description:"Pair and manage Bluetooth devices",action:"bluetooth"},
    {title:"Printers & scanners",description:"Manage printers and connected scanners",action:"printers"},
    {title:"Mouse & touchpad",description:"Pointer, scrolling and touchpad options",action:"mousetouchpad"},
    {title:"Keyboard",description:"Input and keyboard preferences",action:"typing"},
    {title:"Phone link",description:"Connect your phone to Windows",action:"mobile-devices"}
  ]);
  const personalization = makeSettingsPane("personalization", "YOUR WIPPIX EXPERIENCE", "Personalization", "Use Wippix's existing customization tools, with Windows appearance controls available when needed.", [
    {title:"Wippix Lock Screen Studio",description:"Customize the existing Wippix lock screen",lock:true},
    {title:"Secure Windows lock",description:"Lock the actual Windows session using Windows sign-in and Windows Hello",secureLock:true},
    {title:"Desktop wallpaper",description:"Choose the Wippix desktop wallpaper",wallpaper:true},
    {title:"Windows lock screen",description:"Open Windows lock-screen appearance settings",action:"lockscreen"},
    {title:"Colors & themes",description:"Windows accent colours and themes",action:"colors"},
    {title:"Taskbar",description:"Windows taskbar appearance and behaviour",action:"taskbar"}
  ]);
  const windowsIntegration = makeSettingsPane("windows", "WINDOWS INTEGRATION", "Windows integration", "Wippix is the preferred visual control surface. Native Windows pages remain available for settings that still require them.", [
    {title:"Network & internet",description:"Wi-Fi, Ethernet and network settings",action:"network"},
    {title:"Notifications",description:"Windows notification permissions",action:"notifications"},
    {title:"Accounts & sign-in",description:"Windows account and sign-in options",action:"accounts"},
    {title:"Privacy & permissions",description:"App permissions and privacy controls",action:"privacy"},
    {title:"Accessibility",description:"Accessibility and ease-of-access settings",action:"accessibility"}
  ]);

  const security = document.createElement("section");
  security.className = "preferences-pane";
  security.dataset.preferencesPane = "security";
  security.innerHTML = `
    <div class="preferences-section-heading"><span class="eyebrow">WIPPIX PROTECTION</span><h3>Security & Privacy</h3><p>Security controls will connect to Windows services in the native Wippix shell.</p></div>
    <div class="preferences-security-grid">
      <button type="button" class="preferences-security-card" data-security-tab="overview"><strong>Security overview</strong><span>Protection status and recommendations</span></button>
      <button type="button" class="preferences-security-card" data-security-tab="device"><strong>Device security</strong><span>Hardware security and core isolation</span></button>
      <button type="button" class="preferences-security-card" data-security-tab="firewall"><strong>Firewall & network</strong><span>Network protection settings</span></button>
      <button type="button" class="preferences-security-card" data-security-tab="apps"><strong>App protection</strong><span>App and browser controls</span></button>
      <button type="button" class="preferences-security-card" data-security-tab="account"><strong>Account security</strong><span>Sign-in and account protection</span></button>
      <button type="button" class="preferences-security-card" data-security-tab="privacy"><strong>Privacy</strong><span>Permissions and personal data</span></button>
    </div>
    <button type="button" class="preferences-primary-action" id="openFullSecurity">Open Security</button>
    <p class="settings-note">These are interface placeholders only. No real protection status is reported by the website.</p>
  `;

  const shortcuts = document.createElement("section");
  shortcuts.className = "preferences-pane";
  shortcuts.dataset.preferencesPane = "shortcuts";
  const shortcutRows = [
    ["Ctrl + Alt + T", "Open Task Manager"],
    ["Ctrl + Alt + W", "Switch between open Wippix apps"],
    ["Ctrl + Alt + S", "Open Security"],
    ["Ctrl + ,", "Open Settings"],
    ["Ctrl + E", "Open Files"],
    ["Ctrl + Shift + B", "Open Browser"],
    ["Ctrl + Shift + N", "Open Notes"],
    ["Ctrl + Shift + P", "Open Photos"],
    ["Ctrl + Shift + M", "Open Music"],
    ["Ctrl + Shift + L", "Lock Wippix"],
    ["Ctrl + W", "Close active window"],
    ["Esc", "Close the active panel or window"]
  ];
  shortcuts.innerHTML = `
    <div class="preferences-section-heading"><span class="eyebrow">PRODUCTIVITY</span><h3>Keyboard Shortcuts</h3><p>Windows-style shortcuts using Ctrl. Shortcuts are active while the Wippix desktop is focused.</p></div>
    <div class="preferences-shortcut-list">${shortcutRows.map(([keys,label]) => `<div class="preferences-shortcut-row"><span>${label}</span><kbd>${keys}</kbd></div>`).join("")}</div>
  `;

  nav.addEventListener("click", event => {
    const button = event.target.closest("[data-preferences-tab]");
    if (!button) return;
    const id = button.dataset.preferencesTab;
    nav.querySelectorAll(".preferences-tab").forEach(item => {
      const active = item === button;
      item.classList.toggle("is-active", active);
      item.setAttribute("aria-selected", String(active));
    });
    modal.querySelectorAll("[data-preferences-pane]").forEach(pane => pane.classList.toggle("is-active", pane.dataset.preferencesPane === id));
  });

  modal.append(nav, general, system, devices, personalization, security, windowsIntegration, shortcuts);

  modal.querySelector('[data-wippix-lock-studio]')?.addEventListener("click", () => {
    if (typeof openLockScreen === "function") openLockScreen();
    else document.querySelector("#lockCustomizeButton, #openLockScreen")?.click();
  });

  // Route every integration card to the native Windows Settings page through
  // the installed host bridge. Keep this delegated so newly added cards work.
  modal.addEventListener("click", event => {
    const card = event.target.closest("[data-windows-setting]");
    if (!card) return;
    const page = card.dataset.windowsSetting;
    if (typeof openWindowsSettingsPage === "function") {
      openWindowsSettingsPage(page);
    } else {
      document.dispatchEvent(new CustomEvent("wippix:open-windows-settings", { detail: { page } }));
    }
  });
  modal.querySelector('[data-wippix-wallpaper]')?.addEventListener("click", () => {
    document.querySelector("#desktopWallpaperUpload")?.click();
  });

  modal.querySelector('[data-wippix-secure-lock]')?.addEventListener("click", async () => {
    const bridge = window.chrome?.webview?.hostObjects?.wippixSystem;
    if (!bridge) {
      if (typeof showToast === "function") showToast("Secure Windows locking is available in the installed Wippix desktop.");
      return;
    }
    try {
      await bridge.ExecutePowerAction("lock");
    } catch {
      if (typeof showToast === "function") showToast("Windows could not lock this session.");
    }
  });
  const securityTabIndex = { overview: 0, device: 1, firewall: 3, apps: 4, account: 5, privacy: 6 };
  const launchSecurity = key => {
    if (typeof openApp === "function") openApp("Security", $("#openSettings"));
    const index = securityTabIndex[key];
    if (Number.isInteger(index)) window.setTimeout(() => appContent?.querySelectorAll("[data-system-tab]")[index]?.click(), 0);
  };
  modal.querySelectorAll("[data-security-tab]").forEach(button => button.addEventListener("click", () => launchSecurity(button.dataset.securityTab)));
  $("#openFullSecurity")?.addEventListener("click", () => launchSecurity("overview"));
  $("#chooseWallpaperFromSettings")?.addEventListener("click", () => {
    $("#desktopWallpaperUpload")?.click();
  });
  $("#launchTaskManagerFromSettings")?.addEventListener("click", () => {
    if (typeof openApp === "function") openApp("Task Manager", $("#openSettings"));
  });

  const appContent = $("#appWindowContent");
  const open = name => {
    if (name === "Settings") { $("#openSettings")?.click(); return; }
    if (typeof openApp === "function") openApp(name, null);
  };
  document.addEventListener("keydown", event => {
    const typing = event.target.closest("input, textarea, select, [contenteditable=\"true\"]");
    if (!document.hasFocus() || document.visibilityState !== "visible" || typing) return;
    if (event.altKey && event.ctrlKey && !event.shiftKey && event.key.toLowerCase() === "s") {
      event.preventDefault(); open("Security"); return;
    }
    if (event.ctrlKey && event.altKey && !event.shiftKey && event.key.toLowerCase() === "t") {
      event.preventDefault(); open("Task Manager"); return;
    }
    if (event.ctrlKey && !event.altKey && !event.shiftKey && event.key === ",") {
      event.preventDefault(); open("Settings"); return;
    }
    if (event.ctrlKey && !event.altKey && !event.shiftKey && event.key.toLowerCase() === "e") {
      event.preventDefault(); open("Files"); return;
    }
    if (event.ctrlKey && event.shiftKey) {
      const key = event.key.toLowerCase();
      const map = { b: "Browser", n: "Notes", p: "Gallery", m: "Music", l: "Lock Screen" };
      if (map[key]) {
        event.preventDefault();
        if (map[key] === "Lock Screen") {
          if (typeof openLockScreen === "function") openLockScreen();
        } else open(map[key]);
        return;
      }
    }
    if (!typing && event.ctrlKey && !event.altKey && !event.shiftKey && event.key.toLowerCase() === "w") {
      if (!$("#appWindowBackdrop")?.hidden) {
        event.preventDefault();
        $("[data-window-action='close']")?.click();
      }
    }
  });
})();

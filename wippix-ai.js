/* =========================================================================
 * Wippix AI — Interactive macOS 27 / Apple Intelligence Assistant
 * Real conversational chat, live PC & Wippix commands, math, timers,
 * web search, and optional Gemini / OpenAI / Local Ollama connection.
 * ========================================================================= */
(() => {
  "use strict";

  const $ = (s, r = document) => r.querySelector(s);
  const bridge = () => window.chrome?.webview?.hostObjects?.wippixSystem || null;
  const CFG_KEY = "desktop.wippix-ai.config.v1";

  const triggerBtn = $("#wippixAIButton");
  const panel = $("#wippixAIPanel");
  if (!triggerBtn || !panel) return;

  // Create full-screen Apple Intelligence luminous edge glow layer
  let edgeGlow = $("#wippixAiEdgeGlow");
  if (!edgeGlow) {
    edgeGlow = document.createElement("div");
    edgeGlow.id = "wippixAiEdgeGlow";
    edgeGlow.className = "wippix-ai-edge-glow";
    edgeGlow.setAttribute("aria-hidden", "true");
    document.body.appendChild(edgeGlow);
  }

  // Upgrade panel DOM into a full Liquid Glass Intelligence Sheet
  panel.innerHTML =
    '<div class="wippix-ai-header">' +
      '<div class="wippix-ai-title">' +
        '<span>Wippix Intelligence</span>' +
        '<span class="wippix-ai-badge" id="wippixAiModeBadge">On-Device</span>' +
      '</div>' +
      '<div class="wippix-ai-head-actions">' +
        '<button type="button" class="wippix-ai-icon-btn" id="wippixAiClearBtn" title="Clear chat" aria-label="Clear chat">↺</button>' +
        '<button type="button" class="wippix-ai-icon-btn" id="wippixAiConfigBtn" title="AI Provider Settings" aria-label="AI Provider Settings">⚙</button>' +
        '<button type="button" class="wippix-ai-icon-btn" id="wippixAIMinimise" title="Close (Esc)" aria-label="Close Wippix AI">×</button>' +
      '</div>' +
    '</div>' +
    '<div class="wippix-ai-thread" id="wippixAiThread" aria-live="polite"></div>' +
    '<div class="wippix-ai-suggestions" id="wippixAiSuggestions">' +
      '<button type="button" class="wippix-ai-suggestion" data-prompt="Check my PC stats">PC Stats</button>' +
      '<button type="button" class="wippix-ai-suggestion" data-prompt="Switch appearance">Toggle Dark/Light</button>' +
      '<button type="button" class="wippix-ai-suggestion" data-prompt="Take a screenshot">Screenshot</button>' +
      '<button type="button" class="wippix-ai-suggestion" data-prompt="Open Settings">Settings</button>' +
      '<button type="button" class="wippix-ai-suggestion" data-prompt="Lock screen">Lock Screen</button>' +
    '</div>' +
    '<div class="wippix-ai-config" id="wippixAiConfig" hidden>' +
      '<div style="opacity:.82;"><strong>Connect an AI Model (optional)</strong> — Commands &amp; PC controls always work offline.</div>' +
      '<div class="wippix-ai-config-row">' +
        '<select id="wippixAiProvider" aria-label="AI Provider">' +
          '<option value="local">On-Device Smart Assistant (No key needed)</option>' +
          '<option value="gemini">Google Gemini (gemini-2.5-flash)</option>' +
          '<option value="openai">OpenAI (gpt-4o-mini)</option>' +
          '<option value="ollama">Local Ollama (http://localhost:11434)</option>' +
        '</select>' +
      '</div>' +
      '<div class="wippix-ai-config-row">' +
        '<input id="wippixAiKeyInput" type="password" placeholder="API Key (or Ollama model name e.g. llama3.2)" autocomplete="off">' +
        '<button type="button" id="wippixAiSaveCfg">Save</button>' +
      '</div>' +
    '</div>' +
    '<div class="wippix-ai-composer">' +
      '<div class="wippix-ai-orb" aria-hidden="true">' +
        '<svg viewBox="0 0 24 24"><path d="m12 2 2.2 7.8L22 12l-7.8 2.2L12 22l-2.2-7.8L2 12l7.8-2.2L12 2Z" fill="currentColor"/></svg>' +
      '</div>' +
      '<form class="wippix-ai-form" id="wippixAIForm">' +
        '<label class="wippix-ai-label" for="wippixAIInput">Ask Wippix AI</label>' +
        '<input id="wippixAIInput" type="text" placeholder="Ask anything or control your PC…" autocomplete="off">' +
        '<button class="wippix-ai-submit" type="submit" aria-label="Send">↑</button>' +
      '</form>' +
    '</div>';

  const form = $("#wippixAIForm", panel);
  const input = $("#wippixAIInput", panel);
  const thread = $("#wippixAiThread", panel);
  const suggestions = $("#wippixAiSuggestions", panel);
  const configDrawer = $("#wippixAiConfig", panel);
  const providerSel = $("#wippixAiProvider", panel);
  const keyInput = $("#wippixAiKeyInput", panel);
  const modeBadge = $("#wippixAiModeBadge", panel);

  let hideTimer = 0;
  let history = [];

  function loadConfig() {
    try {
      const c = JSON.parse(localStorage.getItem(CFG_KEY) || "null");
      return { provider: c?.provider || "local", key: c?.key || "" };
    } catch {
      return { provider: "local", key: "" };
    }
  }

  function syncConfigUI() {
    const cfg = loadConfig();
    if (providerSel) providerSel.value = cfg.provider;
    if (keyInput) keyInput.value = cfg.key;
    const labels = {
      local: "On-Device",
      gemini: cfg.key ? "Gemini Connected" : "On-Device",
      openai: cfg.key ? "OpenAI Connected" : "On-Device",
      ollama: "Local Ollama"
    };
    if (modeBadge) modeBadge.textContent = labels[cfg.provider] || "On-Device";
  }
  syncConfigUI();

  function toast(message) {
    window.dispatchEvent(new CustomEvent("wippix:toast", { detail: { message } }));
  }

  function openWippixAI() {
    window.clearTimeout(hideTimer);
    panel.hidden = false;
    panel.setAttribute("aria-hidden", "false");
    triggerBtn.setAttribute("aria-expanded", "true");
    edgeGlow.classList.add("is-active");
    requestAnimationFrame(() => {
      panel.classList.add("is-visible");
      requestAnimationFrame(() => panel.classList.add("is-open"));
    });
    window.setTimeout(() => input?.focus(), 220);
    window.playWippixSound?.("open");
  }

  function closeWippixAI() {
    if (panel.hidden) return;
    panel.classList.remove("is-open", "is-visible");
    edgeGlow.classList.remove("is-active", "is-thinking");
    panel.setAttribute("aria-hidden", "true");
    triggerBtn.setAttribute("aria-expanded", "false");
    hideTimer = window.setTimeout(() => {
      panel.hidden = true;
      input?.blur();
    }, 280);
    window.playWippixSound?.("close");
  }

  window.openWippixAI = openWippixAI;
  window.closeWippixAI = closeWippixAI;

  function appendMessage(role, text, actionLabel = "") {
    if (suggestions && thread.children.length === 0) {
      suggestions.hidden = true;
    }
    const bubble = document.createElement("div");
    bubble.className = "wippix-ai-msg " + (role === "user" ? "is-user" : "is-assistant");
    bubble.textContent = text;
    if (actionLabel) {
      const chip = document.createElement("div");
      chip.className = "wippix-ai-action-chip";
      chip.textContent = "✓ " + actionLabel;
      bubble.appendChild(chip);
    }
    thread.appendChild(bubble);
    thread.scrollTop = thread.scrollHeight;
    return bubble;
  }

  function showTyping() {
    edgeGlow.classList.add("is-thinking");
    const bubble = document.createElement("div");
    bubble.className = "wippix-ai-msg is-assistant";
    bubble.innerHTML = '<div class="wippix-ai-typing"><span></span><span></span><span></span></div>';
    thread.appendChild(bubble);
    thread.scrollTop = thread.scrollHeight;
    return bubble;
  }

  function safeEvaluateMath(expr) {
    const cleaned = expr
      .replace(/\bpercent\s+of\b/gi, "* 0.01 *")
      .replace(/(\d+(?:\.\d+)?)\s*%\s*of\s*/gi, "($1 * 0.01) * ")
      .replace(/×/g, "*")
      .replace(/÷/g, "/")
      .replace(/\^/g, "**")
      .replace(/\bsqrt\s*\(/gi, "Math.sqrt(")
      .replace(/\bpi\b/gi, "Math.PI")
      .trim();
    if (!/^[\d\s+\-*/().,MathsqrtPI]+$/.test(cleaned)) return null;
    if (!/\d/.test(cleaned) || !/[+\-*/()]/.test(cleaned)) return null;
    try {
      const val = Function('"use strict"; return (' + cleaned + ");")();
      if (typeof val === "number" && Number.isFinite(val)) {
        return Number.isInteger(val) ? String(val) : Number(val.toFixed(6)).toString();
      }
    } catch {}
    return null;
  }

  async function tryLocalCommand(raw) {
    const q = raw.trim();
    const low = q.toLowerCase();
    const host = bridge();

    // 1. Math calculation
    const mathClean = q.replace(/^(what is|calculate|calc|compute|solve)\s+/i, "").replace(/\?+$/, "").trim();
    const mathAns = safeEvaluateMath(mathClean);
    if (mathAns !== null) {
      return { text: `${mathClean} = ${mathAns}`, action: "Calculated" };
    }

    // 2. Time & Date
    if (/^(what('?s| is)? the )?(time|current time)\??$/.test(low)) {
      const now = new Date();
      return { text: `It's currently ${now.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}.` };
    }
    if (/^(what('?s| is)? (the )?(date|day)|what day is (it|today))\??$/.test(low)) {
      const now = new Date();
      return { text: `Today is ${now.toLocaleDateString(undefined, { weekday: "long", month: "long", day: "numeric", year: "numeric" })}.` };
    }

    // 3. Countdown Timer
    const timerMatch = low.match(/(?:set |start )?(?:a )?timer(?: for)?\s+(\d+)\s*(s|sec|secs|second|seconds|m|min|mins|minute|minutes)/);
    if (timerMatch) {
      const amount = Math.max(1, Number(timerMatch[1]));
      const isMin = timerMatch[2].startsWith("m");
      const ms = amount * (isMin ? 60000 : 1000);
      const label = `${amount} ${isMin ? (amount === 1 ? "minute" : "minutes") : (amount === 1 ? "second" : "seconds")}`;
      window.dispatchEvent(new CustomEvent("wippix:timer-start", { detail: { ms, label } }));
      window.setTimeout(() => {
        window.playWippixSound?.("startup");
        toast(`⏰ Timer finished (${label})!`);
      }, ms);
      return { text: `Started a timer for ${label}. I'll notify you as soon as it's done.`, action: `Timer: ${label}` };
    }

    // 4. Live PC Stats
    if (/\b(pc stats|system stats|cpu|ram|memory|battery|wifi|wi-fi|how'?s my pc|system status)\b/.test(low)) {
      let info = [];
      if (host && typeof host.GetSystemStatusJson === "function") {
        try {
          const st = JSON.parse(await host.GetSystemStatusJson()) || {};
          if (Number.isFinite(Number(st.cpuPercent))) info.push(`CPU: ${Math.round(st.cpuPercent)}%`);
          if (Number.isFinite(Number(st.ramPercent))) info.push(`RAM: ${Math.round(st.ramPercent)}%`);
          if (st.hasBattery && Number.isFinite(Number(st.batteryPercent))) {
            info.push(`Battery: ${Math.round(st.batteryPercent)}%${st.isCharging ? " (Charging)" : ""}`);
          }
          if (st.wifiName) info.push(`Wi-Fi: ${st.wifiName}`);
          else if (st.ethernetConnected) info.push("Network: Ethernet Connected");
        } catch {}
      }
      if (!info.length) {
        const statsEl = $("#wippixLiveStatsPill");
        if (statsEl?.textContent) info.push(statsEl.textContent.trim());
      }
      return {
        text: info.length ? `Here's your live PC status:\n${info.join(" · ")}` : "Your PC is running smoothly.",
        action: "Live Telemetry"
      };
    }

    // 5. Theme / Appearance
    if (/\b(light mode|light glass|switch to light)\b/.test(low)) {
      document.body.classList.add("theme-light");
      try { const s = JSON.parse(localStorage.getItem("desktop.setup.v1") || "{}"); s.theme = "light"; localStorage.setItem("desktop.setup.v1", JSON.stringify(s)); } catch {}
      return { text: "Switched your desktop to Light Glass mode.", action: "Light Glass" };
    }
    if (/\b(dark mode|dark glass|switch to dark)\b/.test(low)) {
      document.body.classList.remove("theme-light");
      try { const s = JSON.parse(localStorage.getItem("desktop.setup.v1") || "{}"); s.theme = "dark"; localStorage.setItem("desktop.setup.v1", JSON.stringify(s)); } catch {}
      return { text: "Switched your desktop to Dark Glass mode.", action: "Dark Glass" };
    }
    if (/\b(toggle|switch)\s+(theme|appearance|dark\/light)\b/.test(low)) {
      const isLight = document.body.classList.toggle("theme-light");
      try { const s = JSON.parse(localStorage.getItem("desktop.setup.v1") || "{}"); s.theme = isLight ? "light" : "dark"; localStorage.setItem("desktop.setup.v1", JSON.stringify(s)); } catch {}
      return { text: `Switched to ${isLight ? "Light Glass" : "Dark Glass"}.`, action: isLight ? "Light Glass" : "Dark Glass" };
    }

    // 6. Lock Screen, Settings, Widgets, Mission Control, Screenshot
    if (/\b(lock screen|lock pc|lock my pc|lock computer)\b/.test(low)) {
      window.setTimeout(() => { closeWippixAI(); window.openCometLockScreen?.(); }, 450);
      return { text: "Locking your Wippix Desktop now.", action: "Lock Screen" };
    }
    if (/\b(customize lock|lock studio|lock screen studio)\b/.test(low)) {
      window.setTimeout(() => { closeWippixAI(); window.WippixWindowsSync?.openLockCustomizer?.(); }, 300);
      return { text: "Opening Lock Screen Studio.", action: "Lock Screen Studio" };
    }
    if (/\b(open settings|settings|preferences)\b/.test(low)) {
      const sb = $("#settingsBackdrop");
      if (sb) sb.hidden = false;
      window.setTimeout(closeWippixAI, 350);
      return { text: "Opening Wippix Settings.", action: "Settings" };
    }
    if (/\b(screenshot|capture screen|snip)\b/.test(low)) {
      if (host && typeof host.TriggerScreenshotTool === "function") {
        window.setTimeout(() => { closeWippixAI(); host.TriggerScreenshotTool(); }, 350);
        return { text: "Launching the Windows Snipping Tool.", action: "Screenshot" };
      }
      return { text: "Press Win + Shift + S to capture a screenshot." };
    }
    if (/\b(mission control|all windows|overview)\b/.test(low)) {
      window.setTimeout(() => { closeWippixAI(); window.dispatchEvent(new CustomEvent("wippix:open-mission-control")); }, 300);
      return { text: "Opening Mission Control.", action: "Mission Control" };
    }
    if (/\b(show|open|hide|toggle)\s+widgets\b/.test(low)) {
      const btn = low.includes("hide") ? $("#hideWidgetsButton") : $("#showWidgetsButton");
      btn?.click();
      return { text: low.includes("hide") ? "Hid the Widgets panel." : "Opened the Widgets panel.", action: "Widgets" };
    }
    if (/\b(hide|show)\s+(desktop )?icons\b/.test(low)) {
      const hide = low.includes("hide");
      window.WippixWindowsSync?.setIconPlacement?.(hide ? "hidden" : "left", false);
      return { text: hide ? "Desktop icons hidden." : "Desktop icons are visible again.", action: hide ? "Icons Hidden" : "Icons Shown" };
    }
    if (/\b(arrange|organize|tidy)\s+icons\b/.test(low)) {
      window.WippixWindowsSync?.arrangeDesktopIcons?.();
      return { text: "Arranged your desktop icons into a clean grid.", action: "Icons Arranged" };
    }
    if (/\b(re-?sync|sync)\s+(windows|taskbar|dock)\b/.test(low)) {
      window.WippixWindowsSync?.resyncAll?.();
      return { text: "Re-syncing your Windows 11 desktop icons, pinned taskbar apps, and preferences.", action: "Windows 11 Sync" };
    }

    // 7. Volume, Mute, Brightness, Night Shift, Focus
    const volMatch = low.match(/\bvolume(?:\s+to)?\s+(\d{1,3})\s*%?/);
    if (volMatch) {
      const v = Math.max(0, Math.min(100, Number(volMatch[1])));
      if (host && typeof host.SetSystemVolume === "function") await host.SetSystemVolume(v);
      const sl = $("#volumeSlider"); if (sl) sl.value = String(v);
      return { text: `Set system volume to ${v}%.`, action: `Volume ${v}%` };
    }
    if (/^(mute|unmute|toggle mute)$/.test(low) || /\b(mute audio|mute sound|unmute audio)\b/.test(low)) {
      $("#controlMuteToggle")?.click();
      return { text: low.includes("unmute") ? "Unmuted system audio." : "Toggled system mute.", action: "Audio" };
    }
    const briMatch = low.match(/\bbrightness(?:\s+to)?\s+(\d{1,3})\s*%?/);
    if (briMatch) {
      const b = Math.max(10, Math.min(100, Number(briMatch[1])));
      if (host && typeof host.SetDisplayBrightness === "function") await host.SetDisplayBrightness(b);
      const sl = $("#brightnessSlider"); if (sl) sl.value = String(b);
      return { text: `Adjusted display brightness to ${b}%.`, action: `Brightness ${b}%` };
    }
    if (/\b(night shift|warm screen)\b/.test(low)) {
      $("#controlNightShiftToggle")?.click();
      return { text: "Toggled Night Shift.", action: "Night Shift" };
    }
    if (/\b(focus mode|do not disturb|dnd)\b/.test(low)) {
      $("#controlDndToggle")?.click();
      return { text: "Toggled Focus / Do Not Disturb.", action: "Focus Mode" };
    }

    // 8. Web Search
    const ytMatch = q.match(/^(?:search\s+youtube\s+(?:for\s+)?|youtube\s+)(.+)$/i);
    if (ytMatch) {
      const url = "https://www.youtube.com/results?search_query=" + encodeURIComponent(ytMatch[1].trim());
      if (host && typeof host.OpenExternalUrl === "function") host.OpenExternalUrl(url);
      else window.open(url, "_blank");
      return { text: `Searching YouTube for “${ytMatch[1].trim()}”.`, action: "YouTube Search" };
    }
    const webMatch = q.match(/^(?:google|search(?:\s+the\s+web)?(?:\s+for)?)\s+(.+)$/i);
    if (webMatch) {
      const url = "https://www.google.com/search?q=" + encodeURIComponent(webMatch[1].trim());
      if (host && typeof host.OpenExternalUrl === "function") host.OpenExternalUrl(url);
      else window.open(url, "_blank");
      return { text: `Searching Google for “${webMatch[1].trim()}”.`, action: "Web Search" };
    }

    // 9. Launch any installed Windows app
    const openMatch = q.match(/^(?:open|launch|start|run)\s+(.+)$/i);
    if (openMatch) {
      const appQuery = openMatch[1].trim().toLowerCase();
      const apps = window.WippixWindowsApps?.list?.() || [];
      const exact = apps.find(a => String(a.name || "").toLowerCase() === appQuery);
      const partial = exact || apps.find(a => String(a.name || "").toLowerCase().includes(appQuery));
      if (partial) {
        try {
          await window.WippixWindowsApps.launch(partial.id);
          return { text: `Opening ${partial.name} for you.`, action: `Launched ${partial.name}` };
        } catch {
          return { text: `I found ${partial.name}, but Windows couldn't launch it right now.` };
        }
      }
      return { text: `I couldn't find an installed app matching “${openMatch[1].trim()}”. Try Spotlight (Alt + Space) to browse all apps.` };
    }

    // 10. Friendly greetings & help
    if (/^(hi|hello|hey|yo|sup|good morning|good afternoon|good evening)\b/.test(low)) {
      return { text: "Hey! I'm Wippix Intelligence. Ask me to open any app, check your PC stats, switch to Light/Dark mode, set a timer, do math, or connect Gemini/OpenAI/Ollama via the ⚙ button." };
    }
    if (/\b(help|what can you do|commands)\b/.test(low)) {
      return {
        text: "Here's what I can do right now:\n• Launch apps: \"open chrome\", \"launch spotify\"\n• Control Wippix: \"light mode\", \"lock screen\", \"volume 60%\", \"hide icons\", \"screenshot\"\n• Live utilities: \"check my pc stats\", \"set timer 5 min\", \"245 * 18\", \"google macOS 27\"\n• Full AI chat: Click ⚙ to connect Gemini, OpenAI, or local Ollama."
      };
    }

    return null;
  }

  async function callConnectedLLM(prompt) {
    const cfg = loadConfig();
    if (cfg.provider === "gemini" && cfg.key) {
      const url = `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${encodeURIComponent(cfg.key)}`;
      const contents = history.slice(-8).map(m => ({
        role: m.role === "user" ? "user" : "model",
        parts: [{ text: m.text }]
      }));
      contents.push({ role: "user", parts: [{ text: prompt }] });
      const res = await fetch(url, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          systemInstruction: { parts: [{ text: "You are Wippix Intelligence, a concise, helpful desktop AI assistant built into Wippix Desktop for Windows 11. Keep answers clear and brief." }] },
          contents
        })
      });
      if (!res.ok) throw new Error("Gemini API returned " + res.status);
      const data = await res.json();
      return data?.candidates?.[0]?.content?.parts?.[0]?.text?.trim() || "No response received.";
    }

    if (cfg.provider === "openai" && cfg.key) {
      const messages = [
        { role: "system", content: "You are Wippix Intelligence, a concise, helpful desktop AI assistant built into Wippix Desktop for Windows 11." },
        ...history.slice(-8).map(m => ({ role: m.role, content: m.text })),
        { role: "user", content: prompt }
      ];
      const res = await fetch("https://api.openai.com/v1/chat/completions", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "Authorization": "Bearer " + cfg.key
        },
        body: JSON.stringify({ model: "gpt-4o-mini", messages })
      });
      if (!res.ok) throw new Error("OpenAI API returned " + res.status);
      const data = await res.json();
      return data?.choices?.[0]?.message?.content?.trim() || "No response received.";
    }

    if (cfg.provider === "ollama") {
      const model = cfg.key.trim() || "llama3.2";
      const res = await fetch("http://localhost:11434/api/chat", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          model,
          stream: false,
          messages: [
            { role: "system", content: "You are Wippix Intelligence, a concise desktop AI assistant." },
            ...history.slice(-8).map(m => ({ role: m.role, content: m.text })),
            { role: "user", content: prompt }
          ]
        })
      });
      if (!res.ok) throw new Error("Ollama returned " + res.status);
      const data = await res.json();
      return data?.message?.content?.trim() || "No response received.";
    }

    return null;
  }

  async function handlePrompt(prompt) {
    const clean = String(prompt || "").trim();
    if (!clean) return;
    appendMessage("user", clean);
    history.push({ role: "user", text: clean });
    const typingEl = showTyping();

    try {
      const localResult = await tryLocalCommand(clean);
      if (localResult) {
        await new Promise(r => setTimeout(r, 220));
        typingEl.remove();
        edgeGlow.classList.remove("is-thinking");
        appendMessage("assistant", localResult.text, localResult.action || "");
        history.push({ role: "assistant", text: localResult.text });
        return;
      }

      const llmReply = await callConnectedLLM(clean);
      typingEl.remove();
      edgeGlow.classList.remove("is-thinking");
      if (llmReply) {
        appendMessage("assistant", llmReply);
        history.push({ role: "assistant", text: llmReply });
      } else {
        const fallback = `I didn't recognise “${clean}” as a PC command yet.\n\nTry commands like “open chrome”, “check my pc stats”, “light mode”, “volume 50%”, or click ⚙ above to connect Google Gemini, OpenAI, or local Ollama for full AI chat.`;
        appendMessage("assistant", fallback);
        history.push({ role: "assistant", text: fallback });
      }
    } catch (err) {
      typingEl.remove();
      edgeGlow.classList.remove("is-thinking");
      appendMessage("assistant", `Could not reach the AI provider (${err?.message || "network error"}). Check your API key or Ollama server in ⚙.`);
    }
  }

  // Event listeners
  triggerBtn.addEventListener("click", () => {
    if (panel.hidden) openWippixAI();
    else closeWippixAI();
  });

  $("#wippixAIMinimise", panel)?.addEventListener("click", closeWippixAI);

  $("#wippixAiClearBtn", panel)?.addEventListener("click", () => {
    history = [];
    thread.innerHTML = "";
    if (suggestions) suggestions.hidden = false;
    input?.focus();
  });

  $("#wippixAiConfigBtn", panel)?.addEventListener("click", () => {
    if (configDrawer) configDrawer.hidden = !configDrawer.hidden;
  });

  $("#wippixAiSaveCfg", panel)?.addEventListener("click", () => {
    const next = {
      provider: providerSel?.value || "local",
      key: (keyInput?.value || "").trim()
    };
    try { localStorage.setItem(CFG_KEY, JSON.stringify(next)); } catch {}
    syncConfigUI();
    if (configDrawer) configDrawer.hidden = true;
    toast("Wippix AI settings saved.");
  });

  suggestions?.addEventListener("click", e => {
    const btn = e.target.closest("[data-prompt]");
    if (!btn) return;
    handlePrompt(btn.dataset.prompt);
  });

  form?.addEventListener("submit", event => {
    event.preventDefault();
    const val = input.value.trim();
    if (!val) return;
    input.value = "";
    handlePrompt(val);
  });

  document.addEventListener("pointerdown", event => {
    if (panel.hidden) return;
    if (!panel.contains(event.target) && !triggerBtn.contains(event.target)) {
      closeWippixAI();
    }
  });

  document.addEventListener("keydown", event => {
    if (event.key === "Escape" && !panel.hidden) closeWippixAI();
    if (event.ctrlKey && event.altKey && event.key.toLowerCase() === "a") {
      event.preventDefault();
      if (panel.hidden) openWippixAI();
      else closeWippixAI();
    }
  });
})();

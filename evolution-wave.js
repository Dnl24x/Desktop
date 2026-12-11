/* Wippix Desktop Evolution Wave — workspaces, app library, personalisation and system polish. */
(() => {
  "use strict";
  const $ = (s, r=document) => r.querySelector(s);
  const $$ = (s, r=document) => [...r.querySelectorAll(s)];
  const read = (key, fallback) => { try { return JSON.parse(localStorage.getItem(key)) ?? fallback; } catch { return fallback; } };
  const write = (key, value) => { try { localStorage.setItem(key, JSON.stringify(value)); } catch {} };
  const toast = message => window.dispatchEvent(new CustomEvent("wippix:toast", {detail:{message}}));
  const svg = (name) => {
    const paths = {
      spaces:'<rect x="3" y="4" width="8" height="7" rx="1.5"/><rect x="13" y="4" width="8" height="7" rx="1.5"/><rect x="3" y="13" width="8" height="7" rx="1.5"/><rect x="13" y="13" width="8" height="7" rx="1.5"/>',
      plus:'<path d="M12 5v14M5 12h14"/>', chevron:'<path d="m8 10 4 4 4-4"/>',
      moon:'<path d="M20 15.5A8 8 0 0 1 8.5 4 8.5 8.5 0 1 0 20 15.5Z"/>',
      bell:'<path d="M18 9a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4"/>',
      sun:'<circle cx="12" cy="12" r="4"/><path d="M12 2v2m0 16v2M4.9 4.9l1.4 1.4m11.4 11.4 1.4 1.4M2 12h2m16 0h2M4.9 19.1l1.4-1.4m12.2-12.2 1.4-1.4"/>',
      grid:'<rect x="3" y="3" width="7" height="7" rx="1"/><rect x="14" y="3" width="7" height="7" rx="1"/><rect x="3" y="14" width="7" height="7" rx="1"/><rect x="14" y="14" width="7" height="7" rx="1"/>',
      star:'<path d="m12 3 2.7 5.5 6.1.9-4.4 4.3 1 6.1-5.4-2.9-5.4 2.9 1-6.1-4.4-4.3 6.1-.9Z"/>',
      layout:'<rect x="3" y="4" width="8" height="16" rx="1.5"/><rect x="13" y="4" width="8" height="7" rx="1.5"/><rect x="13" y="13" width="8" height="7" rx="1.5"/>'
    };
    return '<svg viewBox="0 0 24 24" aria-hidden="true" focusable="false">'+(paths[name]||paths.grid)+'</svg>';
  };

  /* 1. Virtual desktops: each workspace remembers its own desktop shortcut layout. */
  function initWorkspaces() {
    const top = $(".top-right-cluster");
    const desktop = $(".desktop-icons");
    if (!top || !desktop || $("#wippixWorkspaceTrigger")) return;
    let state = read("desktop.virtual-workspaces.v1", null);
    if (!state || !Array.isArray(state.items) || !state.items.length) state = {active:"space-1",items:[{id:"space-1",name:"Desktop 1",positions:[]}]};
    const saveCurrent = () => {
      const active = state.items.find(x=>x.id===state.active);
      if (!active) return;
      active.positions = $$(".desktop-icon",desktop).map(icon=>({id:icon.dataset.desktopIcon||icon.dataset.open||icon.id,x:parseFloat(icon.style.left)||0,y:parseFloat(icon.style.top)||0}));
      write("desktop.virtual-workspaces.v1",state);
    };
    const trigger = document.createElement("button");
    trigger.type="button"; trigger.id="wippixWorkspaceTrigger"; trigger.className="top-island glass-panel liquid-surface evolution-trigger";
    trigger.innerHTML=svg("spaces")+'<span>Desktop 1</span>'+svg("chevron"); trigger.setAttribute("aria-expanded","false");
    top.insertBefore(trigger,$("#notificationCentreButton")||$("#controlCentreButton"));
    const panel=document.createElement("section"); panel.id="wippixWorkspacePanel"; panel.className="evolution-popover glass-panel"; panel.hidden=true;
    panel.innerHTML='<header><strong>Workspaces</strong><button type="button" data-space-add aria-label="Add workspace">'+svg("plus")+'</button></header><div class="evolution-workspace-list"></div>';
    document.body.append(panel);
    const list=$(".evolution-workspace-list",panel);
    const render=()=>{
      list.innerHTML="";
      state.items.forEach((item,index)=>{
        const card=document.createElement("button"); card.type="button"; card.className="evolution-workspace-card"+(item.id===state.active?" is-active":"");
        card.innerHTML='<span class="workspace-preview">'+svg("grid")+'</span><span><strong></strong><small>Workspace '+(index+1)+'</small></span><span class="workspace-current">'+(item.id===state.active?"Current":"")+'</span>';
        $("strong",card).textContent=item.name;
        card.addEventListener("click",()=>switchTo(item.id));
        list.append(card);
      });
      const active=state.items.find(x=>x.id===state.active);
      $("span",trigger)?.remove();
      trigger.querySelector("span")?.remove();
      const label=document.createElement("span"); label.textContent=active?.name||"Desktop 1"; trigger.insertBefore(label,trigger.lastElementChild);
      write("desktop.virtual-workspaces.v1",state);
    };
    const switchTo=id=>{
      if(id===state.active)return;
      saveCurrent(); state.active=id;
      const active=state.items.find(x=>x.id===id);
      const positions=active?.positions||[];
      $$(".desktop-icon",desktop).forEach(icon=>{
        const key=icon.dataset.desktopIcon||icon.dataset.open||icon.id;
        const saved=positions.find(x=>x.id===key);
        if(saved){icon.style.left=saved.x+"px";icon.style.top=saved.y+"px";}
        else {const index=$$(".desktop-icon",desktop).indexOf(icon);icon.style.left="12px";icon.style.top=(12+index*96)+"px";}
        icon.style.right="auto"; icon.style.transform="none";
      });
      render(); panel.hidden=true; trigger.setAttribute("aria-expanded","false");
      toast("Switched to "+active.name+".");
    };
    trigger.addEventListener("click",()=>{panel.hidden=!panel.hidden;trigger.setAttribute("aria-expanded",String(!panel.hidden));render();});
    $("[data-space-add]",panel).addEventListener("click",()=>{
      if(state.items.length>=6){toast("You can have up to six workspaces.");return;}
      saveCurrent(); const n=state.items.length+1; const id="space-"+Date.now();
      state.items.push({id,name:"Desktop "+n,positions:[]}); switchTo(id);
    });
    document.addEventListener("pointerdown",e=>{if(!panel.hidden&&!panel.contains(e.target)&&!trigger.contains(e.target)){panel.hidden=true;trigger.setAttribute("aria-expanded","false");}});
    window.addEventListener("beforeunload",saveCurrent);
    render();
  }

  /* 2. Desktop customisation studio — persistent dock scale and glass clarity. */
  function initCustomisation() {
    const modal=$(".settings-modal"), credits=$(".settings-credits",modal);
    if(!modal||!credits||$("#wippixCustomisationStudio"))return;
    const prefs=read("desktop.evolution-customisation.v1",{dockScale:100,glass:78,dockPosition:"bottom",gridSpacing:96});
    const section=document.createElement("section"); section.id="wippixCustomisationStudio"; section.className="evolution-settings-section";
    section.innerHTML='<div class="settings-subheading"><span class="eyebrow">CUSTOMISATION STUDIO</span></div><div class="evolution-setting-card"><label><span><strong>Dock size</strong><small>Scale the dock without changing icon spacing</small></span><input id="evolutionDockScale" type="range" min="80" max="125" step="5"></label><label><span><strong>Dock position</strong><small>Choose where the dock sits on your desktop</small></span><select id="evolutionDockPosition"><option value="bottom">Bottom</option><option value="left">Left</option><option value="right">Right</option></select></label><label><span><strong>Desktop icon spacing</strong><small>Vertical distance used by Arrange Icons</small></span><input id="evolutionGridSpacing" type="range" min="84" max="124" step="4"></label><label><span><strong>Desktop glass clarity</strong><small>Adjust the strength of the desktop icon lens</small></span><input id="evolutionGlass" type="range" min="35" max="100" step="5"></label><div class="evolution-setting-actions"><button type="button" data-evolution-dock-reset>Reset appearance</button></div></div>';
    credits.before(section);
    const dock=$("#evolutionDockScale",section), glass=$("#evolutionGlass",section), position=$("#evolutionDockPosition",section), spacing=$("#evolutionGridSpacing",section);
    dock.value=prefs.dockScale; glass.value=prefs.glass; position.value=prefs.dockPosition||"bottom"; spacing.value=prefs.gridSpacing||96;
    const apply=()=>{document.documentElement.style.setProperty("--dock-scale",String(Number(dock.value)/100));document.documentElement.style.setProperty("--desktop-glass-opacity",String(Number(glass.value)/100));document.documentElement.style.setProperty("--desktop-icon-grid-y",spacing.value+"px");document.body.classList.remove("dock-left","dock-right");if(position.value!=="bottom")document.body.classList.add("dock-"+position.value);write("desktop.evolution-customisation.v1",{dockScale:Number(dock.value),glass:Number(glass.value),dockPosition:position.value,gridSpacing:Number(spacing.value)});};
    dock.addEventListener("input",apply);glass.addEventListener("input",apply);position.addEventListener("change",apply);spacing.addEventListener("input",apply);
    $("[data-evolution-dock-reset]",section).addEventListener("click",()=>{dock.value=100;glass.value=78;position.value="bottom";spacing.value=96;apply();toast("Desktop appearance reset.");});
    apply();
  }

  /* 3. Window management: quick snap layouts beside the existing window controls. */
  function initSnapLayouts() {
    const header=$(".app-window-header");
    if(!header||$("#evolutionSnapButton"))return;
    const button=document.createElement("button");button.type="button";button.id="evolutionSnapButton";button.className="evolution-snap-trigger";button.title="Window layouts";button.setAttribute("aria-label","Window layouts");button.innerHTML=svg("layout");
    const panel=document.createElement("div");panel.className="evolution-snap-panel glass-panel";panel.hidden=true;
    panel.innerHTML='<button type="button" data-snap="left">Left half</button><button type="button" data-snap="right">Right half</button><button type="button" data-snap="full">Full screen</button><button type="button" data-snap="restore">Restore</button>';
    header.append(button,panel);
    button.addEventListener("click",()=>panel.hidden=!panel.hidden);
    panel.addEventListener("click",e=>{
      const action=e.target.closest("[data-snap]")?.dataset.snap;if(!action)return;
      const win=$(".app-window"), backdrop=$("#appWindowBackdrop");if(!win)return;
      if(action==="full"){
        if(typeof window.WippixSetWindowMaximized==="function") window.WippixSetWindowMaximized(true);
        else { win.classList.remove("is-snapped"); win.classList.add("is-maximized"); backdrop?.classList.add("is-maximized"); }
      } else if(action==="restore"){
        if(typeof window.WippixSetWindowMaximized==="function") window.WippixSetWindowMaximized(false);
        else { win.classList.remove("is-maximized","is-snapped"); backdrop?.classList.remove("is-maximized"); }
      } else if(action==="left"||action==="right"){
        if(typeof window.WippixSetWindowMaximized==="function") window.WippixSetWindowMaximized(false, true);
        win.classList.remove("is-maximized"); backdrop?.classList.remove("is-maximized");
        win.classList.add("is-snapped"); win.dataset.snap=action;
        win.style.removeProperty("--window-drag-x"); win.style.removeProperty("--window-drag-y");
        win.style.removeProperty("left"); win.style.removeProperty("top"); win.style.removeProperty("width"); win.style.removeProperty("height");
      }
      panel.hidden=true;
    });
    document.addEventListener("pointerdown",e=>{if(!panel.hidden&&!panel.contains(e.target)&&!button.contains(e.target))panel.hidden=true;});
  }

  /* 4. App Library: searchable categories and persistent favourites in Start. */
  function enhanceAppLibrary() {
    const menu=$(".start-menu");if(!menu||$("#evolutionAppCategories"))return;
    const apps=$$(".start-menu-app",menu);if(!apps.length)return;
    const categories=document.createElement("nav");categories.id="evolutionAppCategories";categories.className="evolution-app-categories";
    categories.innerHTML='<button type="button" data-category="all" class="is-active">All</button><button type="button" data-category="productivity">Productivity</button><button type="button" data-category="media">Media</button><button type="button" data-category="system">System</button>';
    $(".start-menu-section-title",menu)?.after(categories);
    const favourites=read("desktop.app-favourites.v1",[]);
    apps.forEach(app=>{
      const name=app.dataset.startApp;
      app.dataset.category=["Files","Notes"].includes(name)?"productivity":["Gallery","Music","Browser"].includes(name)?"media":"system";
      const star=document.createElement("button");star.type="button";star.className="evolution-app-favourite";star.setAttribute("aria-label","Toggle favourite");star.innerHTML=svg("star");star.classList.toggle("is-favourite",favourites.includes(name));
      star.addEventListener("click",e=>{e.stopPropagation();const next=read("desktop.app-favourites.v1",[]);const index=next.indexOf(name);if(index>=0)next.splice(index,1);else next.push(name);write("desktop.app-favourites.v1",next);star.classList.toggle("is-favourite",next.includes(name));});
      app.append(star);
    });
    const filter=category=>{
      $$("[data-category]",categories).forEach(b=>b.classList.toggle("is-active",b.dataset.category===category));
      apps.forEach(app=>app.hidden=category!=="all"&&app.dataset.category!==category);
    };
    categories.addEventListener("click",e=>{const b=e.target.closest("[data-category]");if(b)filter(b.dataset.category);});
    const search=$("#startMenuSearch",menu);
    search?.addEventListener("input",()=>{const q=search.value.trim().toLowerCase();apps.forEach(app=>{const match=(app.textContent+" "+app.dataset.search).toLowerCase().includes(q);app.hidden=!match;});});
  }

  /* 5. Widget Studio 2.0: live theme switcher for placed widgets and tray. */
  function initWidgetThemes() {
    const key="desktop.widget-theme.v1";const theme=localStorage.getItem(key)||"glass";
    const apply=()=>{$$(".placed-widget").forEach(w=>{w.dataset.evolutionTheme=theme;});document.body.dataset.widgetTheme=theme;};
    apply();
    const observer=new MutationObserver(apply);observer.observe($("#placedWidgets")||document.body,{childList:true,subtree:true});
    const tray=$("#widgetTray");
    if(tray&&!$("#evolutionWidgetTheme")) {
      const wrap=document.createElement("div");wrap.id="evolutionWidgetTheme";wrap.className="evolution-widget-theme";
      wrap.innerHTML='<label for="evolutionWidgetThemeSelect">Widget style</label><select id="evolutionWidgetThemeSelect"><option value="glass">Liquid Glass</option><option value="midnight">Midnight</option><option value="clear">Clear</option></select>';
      tray.before(wrap);const select=$("#evolutionWidgetThemeSelect");select.value=theme;
      select.addEventListener("change",()=>{localStorage.setItem(key,select.value);apply();toast("Widget style updated.");});
    }
  }

  /* 6. Control Centre 2.0: Night Light and Do Not Disturb quick controls. */
  function initControlCentre() {
    const grid=$(".control-tiles");if(!grid)return;
    const add=(id,label,icon,cls)=>{
      if($("#"+id))return;
      const b=document.createElement("button");b.type="button";b.id=id;b.className="control-tile";b.innerHTML='<span>'+svg(icon)+'</span><strong>'+label+'</strong><small>Off</small>';
      b.addEventListener("click",()=>{const on=!b.classList.contains("active");b.classList.toggle("active",on);b.setAttribute("aria-pressed",String(on));$("small",b).textContent=on?"On":"Off";document.body.classList.toggle(cls,on);localStorage.setItem("desktop."+id,on?"on":"off");if(id==="evolutionDndToggle")window.WippixNotificationsQuiet=on;});
      const on=localStorage.getItem("desktop."+id)==="on";b.classList.toggle("active",on);b.setAttribute("aria-pressed",String(on));$("small",b).textContent=on?"On":"Off";document.body.classList.toggle(cls,on);
      if(id==="evolutionDndToggle")window.WippixNotificationsQuiet=on;
      grid.append(b);
    };
    add("evolutionNightLightToggle","Night Light","sun","wippix-night-light");
    add("evolutionDndToggle","Do Not Disturb","moon","wippix-focus-mode");
  }

  /* 7. Notifications: DND suppresses incoming toast cards; notification history stays available. */
  function initNotifications() {
    if(!window.__wippixDndToastGuard) {
      window.__wippixDndToastGuard=true;
      window.addEventListener("wippix:toast",event=>{if(window.WippixNotificationsQuiet)event.stopImmediatePropagation();},true);
    }
    const existing=window.WippixNotifications;
    if(existing?.add&&!existing.add.__evolutionWrapped) {
      const original=existing.add.bind(existing);
      const wrapped=(message,title="Wippix")=>{
        const muted=read("desktop.notifications.muted.v1",[]);
        if(window.WippixNotificationsQuiet||muted.includes(String(title)))return;
        return original(message,title);
      };
      wrapped.__evolutionWrapped=true;existing.add=wrapped;
    }
    const panel=$("#notificationCentrePanel");
    if(!panel||panel.dataset.evolutionNotificationsReady==="true")return;
    panel.dataset.evolutionNotificationsReady="true";
    const hint=$("#evolutionDndHint")||document.createElement("p");
    if(!hint.id){hint.id="evolutionDndHint";hint.className="evolution-dnd-hint";hint.textContent="Do Not Disturb is on";hint.hidden=true;$("header",panel)?.after(hint);}
    const sync=()=>{hint.hidden=!window.WippixNotificationsQuiet;};
    sync();
    if(!$("#evolutionNotificationTools")) {
      const tools=document.createElement("div");tools.id="evolutionNotificationTools";tools.className="evolution-notification-tools";
      tools.innerHTML='<label>Show <select id="evolutionNotificationFilter"><option value="all">All apps</option></select></label><button type="button" id="evolutionManageNotifications">Manage apps</button>';
      hint.after(tools);
      const settings=document.createElement("section");settings.id="evolutionNotificationSettings";settings.className="evolution-notification-settings";settings.hidden=true;
      settings.innerHTML='<strong>App notifications</strong><p>Choose which apps can add notifications.</p><div class="evolution-notification-apps"></div>';
      tools.after(settings);
      const filter=$("#evolutionNotificationFilter",tools), appList=$(".evolution-notification-apps",settings);
      const list=$(".notification-centre-list",panel);
      const updateCards=()=>{
        const titles=[...new Set(read("desktop.notifications.v1",[]).map(item=>item.title||"Wippix"))];
        const current=filter.value;
        filter.innerHTML='<option value="all">All apps</option>'+titles.map(title=>'<option></option>').join("");
        [...filter.options].forEach((option,index)=>{if(index)option.value=option.textContent=titles[index-1];});
        if(titles.includes(current))filter.value=current;
        $$(".notification-centre-item",list||panel).forEach(card=>{
          const title=$("strong",card)?.textContent||"Wippix";card.dataset.notificationApp=title;
          card.hidden=filter.value!=="all"&&filter.value!==title;
        });
        appList.innerHTML="";
        const muted=read("desktop.notifications.muted.v1",[]);
        titles.forEach(title=>{
          const label=document.createElement("label");label.className="evolution-notification-app";
          const copy=document.createElement("span");copy.textContent=title;
          const checkbox=document.createElement("input");checkbox.type="checkbox";checkbox.checked=!muted.includes(title);
          checkbox.addEventListener("change",()=>{const next=read("desktop.notifications.muted.v1",[]).filter(x=>x!==title);if(!checkbox.checked)next.push(title);write("desktop.notifications.muted.v1",next);});
          label.append(copy,checkbox);appList.append(label);
        });
      };
      filter.addEventListener("change",updateCards);
      $("#evolutionManageNotifications",tools).addEventListener("click",()=>{settings.hidden=!settings.hidden;updateCards();});
      if(list){const observer=new MutationObserver(updateCards);observer.observe(list,{childList:true});}
      updateCards();
    }
    document.addEventListener("click",sync);
  }

  /* 8. Shared motion language for menus, panels, widgets and app windows. */
  function initMotion() {
    document.body.classList.add("wippix-evolution-wave");
    const observer=new MutationObserver(()=>{enhanceAppLibrary();initCustomisation();initSnapLayouts();initWidgetThemes();initNotifications();});
    observer.observe(document.body,{childList:true,subtree:true});
  }
  function init() {
    initWorkspaces();initCustomisation();initSnapLayouts();enhanceAppLibrary();initWidgetThemes();initControlCentre();initNotifications();initMotion();
  }
  if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",init,{once:true});else init();
})();
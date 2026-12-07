/* Wippix 0.5.1 — single live preference bridge for Lock Screen Studio. */
(() => {
  "use strict";
  const KEY = "desktop.lock-screen.v1";
  const $ = (selector, root=document) => root.querySelector(selector);
  const screen = $("#lockScreen");
  const panel = $("#lockCustomizePanel");
  // The visual renderer must work even if the optional Studio panel is absent.
  if (!screen) { console.warn("Wippix lock-screen renderer: #lockScreen was not found."); return; }
  const read = () => {
    try { const value=JSON.parse(localStorage.getItem(KEY)||"{}"); return value&&typeof value==="object"&&!Array.isArray(value)?value:{}; }
    catch { return {}; }
  };
  const write = value => { try { localStorage.setItem(KEY,JSON.stringify(value)); } catch(error) { console.warn("Wippix could not save lock-screen preferences.",error); } };
  // One-time 0.5.1 migration: show the existing glance cards by default on
  // profiles that never chose a widget visibility preference.
  try {
    if(localStorage.getItem("wippix.052.macos-lock-defaults")!=="applied"){
      const initial=read();
      if(initial.widgets===undefined) initial.widgets=false;
      if(initial.widgetWeather===undefined) initial.widgetWeather=false;
      if(initial.widgetNext===undefined) initial.widgetNext=false;
      if(initial.widgetCalendar===undefined) initial.widgetCalendar=false;
      write(initial);
      localStorage.setItem("wippix.052.macos-lock-defaults","applied");
    }
    if(localStorage.getItem("wippix.053.liquid-glass-lock")!=="applied"){
      const initial=read();
      if(!initial.clockStyle || initial.clockStyle==="soft") initial.clockStyle="glass";
      if(initial.clockWeight===undefined) initial.clockWeight=600;
      write(initial);
      localStorage.setItem("wippix.053.liquid-glass-lock","applied");
    }
  } catch {}
  const clamp = (value,min,max,fallback) => Math.max(min,Math.min(max,Number.isFinite(Number(value))?Number(value):fallback));
  const fontMap = {
    system:'-apple-system,BlinkMacSystemFont,"SF Pro Display","Manrope",sans-serif',
    rounded:'"SF Pro Rounded","Outfit","Arial Rounded MT Bold",system-ui,sans-serif',
    Manrope:'Manrope,"DM Sans",sans-serif',
    jakarta:'"Plus Jakarta Sans","DM Sans",sans-serif',
    serif:'"Playfair Display",Georgia,"Times New Roman",serif',
    mono:'"JetBrains Mono",ui-monospace,monospace',
    condensed:'"Barlow Condensed","SF Pro Display",sans-serif'
  };
  const controlMap = {
    lockScreenClockFormat:["clockFormat",el=>el.value],
    lockScreenClockSize:["clockSize",el=>Number(el.value)],
    lockScreenClockStyle:["clockStyle",el=>el.value],
    lockScreenWallpaperDim:["wallpaperDim",el=>Number(el.value)],
    lockScreenGlassStrength:["glassStrength",el=>Number(el.value)],
    lockScreenAnimationsToggle:["animations",el=>el.checked],
    lockScreenQuickActionsToggle:["quickActions",el=>el.checked],
    lockScreenWidgetsToggle:["widgets",el=>el.checked],
    lockWidgetWeather:["widgetWeather",el=>el.checked],
    lockWidgetNext:["widgetNext",el=>el.checked],
    lockWidgetCalendar:["widgetCalendar",el=>el.checked],
    lockScreenNotificationsToggle:["notifications",el=>el.checked],
    lockScreenDepthToggle:["depth",el=>el.checked],
    lockScreenGreetingInput:["greeting",el=>el.value.trim()||"Welcome back"],
    lockScreenAccountToggle:["showAccount",el=>el.checked],
    lockScreenStatusToggle:["showStatusBar",el=>el.checked],
    lockWidgetsToggle:["widgets",el=>el.checked],
    lockNotificationsToggle:["notifications",el=>el.checked],
    lockDepthToggle:["depth",el=>el.checked],
    lockWallpaperSelect:["wallpaper",el=>el.value],
    lockGreetingInput:["greeting",el=>el.value.trim()||"Welcome back"],
    lockClockFont:["clockFont",el=>el.value],
    lockClockWeight:["clockWeight",el=>Number(el.value)],
    lockClockSpacing:["clockSpacing",el=>Number(el.value)],
    lockClockColor:["clockColor",el=>el.value],
    lockClockOpacity:["clockOpacity",el=>Number(el.value)],
    lockClockAlign:["clockAlign",el=>el.value],
    lockClockSecondsVisible:["showSeconds",el=>el.checked],
    lockClockDateStyle:["dateStyle",el=>el.value],
    lockClockDateVisible:["showClockDate",el=>el.checked],
    lockClockGreetingVisible:["showClockGreeting",el=>el.checked]
  };
  function apply(){
    const p=read();
    const style=["classic","soft","outline","glass","minimal"].includes(p.clockStyle)?p.clockStyle:"glass";
    screen.classList.add("wippix-lock-screen-051");
    screen.classList.remove("lock-clock-style-classic","lock-clock-style-soft","lock-clock-style-outline","lock-clock-style-glass","lock-clock-style-minimal","wippix-lock-glass-clock","wippix-lock-minimal-clock");
    screen.classList.add("lock-clock-style-"+style);
    screen.classList.toggle("wippix-lock-glass-clock",style==="glass"||style==="soft");
    screen.classList.toggle("wippix-lock-minimal-clock",style==="minimal");
    screen.classList.toggle("lock-animations-off",p.animations===false);
    screen.classList.toggle("lock-depth-off",p.depth===false);
    screen.style.setProperty("--lock-clock-scale",String(clamp(p.clockSize,60,185,100)/100));
    screen.style.setProperty("--lock-wallpaper-dim",String(clamp(p.wallpaperDim,0,65,18)/100));
    screen.style.setProperty("--lock-glass-strength",String(clamp(p.glassStrength,35,100,88)/100));
    screen.style.setProperty("--wippix-lock-glass-blur",String(14+clamp(p.glassStrength,35,100,88)*0.18)+"px");
    screen.style.setProperty("--wippix-clock-font",fontMap[p.clockFont]||fontMap.system);
    screen.style.setProperty("--wippix-clock-weight",String(clamp(p.clockWeight,200,800,600)));
    screen.style.setProperty("--wippix-clock-spacing",(clamp(p.clockSpacing,-12,8,-4)/100)+"em");
    screen.style.setProperty("--wippix-clock-color",/^#[0-9a-f]{6}$/i.test(p.clockColor||"")?p.clockColor:"#ffffff");
    screen.style.setProperty("--wippix-clock-opacity",String(clamp(p.clockOpacity,30,100,100)/100));
    const block=$(".lock-clock-block",screen),time=$("#lockTime"),date=$("#lockDate"),greeting=$("#lockGreeting");
    if(block){const align=["left","center","right"].includes(p.clockAlign)?p.clockAlign:"center";block.style.textAlign=align;block.style.alignItems=align==="left"?"flex-start":align==="right"?"flex-end":"center";}
    if(date){
      date.hidden=p.showClockDate===false;
      const now=new Date();
      const ds=p.dateStyle||"full";
      const dateFormatted=ds==="numeric"
        ? new Intl.DateTimeFormat(undefined,{year:"numeric",month:"2-digit",day:"2-digit"}).format(now)
        : ds==="compact"
          ? new Intl.DateTimeFormat(undefined,{weekday:"short",month:"short",day:"numeric"}).format(now)
          : new Intl.DateTimeFormat(undefined,{weekday:"long",month:"long",day:"numeric"}).format(now);
      if(date.textContent!==dateFormatted) date.textContent=dateFormatted;
    }
    if(greeting){greeting.hidden=p.showClockGreeting===false;greeting.textContent=p.greeting||"Welcome back";}
    if(time){
      const now=new Date();
      const opts={hour:"2-digit",minute:"2-digit",hour12:p.clockFormat==="12"};
      if(p.showSeconds===true) opts.second="2-digit";
      const formatted=new Intl.DateTimeFormat(undefined,opts).format(now);
      if(time.textContent!==formatted){time.textContent=formatted;time.dataset.time=formatted;}
      time.classList.toggle("has-seconds",p.showSeconds===true);
    }
    const widgets=$("#lockWidgets");
    if(widgets){
      widgets.hidden=p.widgets!==true;
      widgets.querySelectorAll(".lock-widget:not([data-custom-lock-widget])").forEach((card,index)=>{
        card.hidden=p.widgets!==true||![p.widgetWeather===true,p.widgetNext===true,p.widgetCalendar===true][index];
      });
      widgets.querySelectorAll("[data-custom-lock-widget]").forEach(card=>card.hidden=p.widgets!==true);
    }
    const account=$(".lock-account-area",screen);if(account)account.hidden=p.showAccount===false;
    const status=$("#lockStatusBar");if(status)status.hidden=p.showStatusBar===false;
    const notifications=$("#lockNotifications");if(notifications)notifications.hidden=p.notifications===false;
    const quick=$("#lockQuickBar");
    if(quick){
      if(p.quickActions===false) quick.hidden=true;
      else quick.hidden=!Array.from(quick.querySelectorAll("[data-lock-quick]")).some(button=>!button.hidden);
    }
    const wallpaper=$(".lock-screen-wallpaper",screen);
    const wallpaperMode=!p.wallpaper||p.wallpaper==="comet"?"desktop":p.wallpaper;
    ["desktop","comet","moonlit","midnight","aurora","blue"].forEach(name=>screen.classList.toggle("lock-wallpaper-"+name,wallpaperMode===name));
    if(wallpaper){
      let desktopImage="";
      if(!p.backgroundImage&&wallpaperMode==="desktop"){try{desktopImage=window.getWippixDesktopWallpaperSnapshot?.()||$("#wallpaperCanvas")?.toDataURL("image/jpeg",.88)||"";}catch{}}
      wallpaper.style.backgroundImage=p.backgroundImage?"url('"+p.backgroundImage+"')":desktopImage?"url('"+desktopImage+"')":"";
      wallpaper.style.setProperty("--lock-wallpaper-dim",String(clamp(p.wallpaperDim,0,65,18)/100));
    }
  }
  function syncControls(){
    const p=read();
    Object.entries(controlMap).forEach(([id,[key]])=>{
      const el=(panel?$("#"+id,panel):null)||$("#"+id);if(!el)return;
      if(p[key]===undefined)return;
      if(el.type==="checkbox")el.checked=Boolean(p[key]);else if(document.activeElement!==el)el.value=String(p[key]);
    });
  }
  const appManagedControls=new Set(["lockScreenClockFormat","lockScreenClockSize","lockScreenClockStyle","lockScreenWallpaperDim","lockScreenGlassStrength","lockScreenAnimationsToggle","lockScreenQuickActionsToggle","lockScreenWidgetsToggle","lockWidgetWeather","lockWidgetNext","lockWidgetCalendar","lockScreenNotificationsToggle","lockScreenDepthToggle","lockScreenGreetingInput","lockScreenAccountToggle","lockScreenStatusToggle","lockWidgetsToggle","lockNotificationsToggle","lockDepthToggle","lockWallpaperSelect","lockGreetingInput"]);
  function saveControl(el){
    if(appManagedControls.has(el.id))return;
    const mapping=controlMap[el.id];if(!mapping)return;
    const p=read();p[mapping[0]]=mapping[1](el);write(p);apply();
  }
  document.addEventListener("input",event=>{if(event.target?.id)saveControl(event.target);});
  document.addEventListener("change",event=>{if(event.target?.id)saveControl(event.target);});
  if(panel){
    panel.addEventListener("click",event=>{
      const choice=event.target.closest("[data-lock-wallpaper]");
      if(choice)window.setTimeout(apply,0);
    });
    const observer=new MutationObserver(()=>{if(!panel.hidden)syncControls();});
    observer.observe(panel,{attributes:true,attributeFilter:["hidden"]});
  }
  const accountMenu=$("#lockAccountMenu",screen);
  const accountMenuToggle=$("#lockAccountMenuToggle",screen);
  const closeAccountMenu=()=>{if(accountMenu){accountMenu.hidden=true;accountMenuToggle?.setAttribute("aria-expanded","false");}};
  accountMenuToggle?.addEventListener("click",event=>{
    event.preventDefault();event.stopPropagation();
    if(!accountMenu)return;
    const open=accountMenu.hidden;
    accountMenu.hidden=!open;
    accountMenuToggle.setAttribute("aria-expanded",String(open));
  });
  accountMenu?.addEventListener("click",event=>{if(event.target.closest("[data-account]"))closeAccountMenu();});
  document.addEventListener("pointerdown",event=>{if(!event.target.closest(".lock-account-area"))closeAccountMenu();});
  screen.addEventListener("keydown",event=>{if(event.key==="Escape"){closeAccountMenu();window.closeWippixLockCustomizePanel?.();}});
  let lightFrame=0;
  screen.addEventListener("pointermove",event=>{
    if(screen.classList.contains("lock-animations-off")||window.matchMedia("(prefers-reduced-motion: reduce)").matches)return;
    if(lightFrame)return;
    const {clientX,clientY}=event;
    lightFrame=requestAnimationFrame(()=>{
      lightFrame=0;
      const w=window.innerWidth||1,h=window.innerHeight||1;
      const x=Math.max(5,Math.min(95,(clientX/w)*100));
      const y=Math.max(5,Math.min(95,(clientY/h)*100));
      screen.style.setProperty("--lock-light-x",x.toFixed(1)+"%");
      screen.style.setProperty("--lock-light-y",y.toFixed(1)+"%");
    });
  },{passive:true});
  window.WippixLockScreen051={apply,sync:syncControls,read,closeAccountMenu};
  apply();
  syncControls();
  // app.js calls apply() whenever the lock screen is shown or legacy preferences change.
  console.info("Wippix 0.5.1 lock-screen renderer connected.");
})();

/* Wippix Widget Studio — personal tray, configurable widgets and saved layouts. */
(() => {
  "use strict";
  const $ = (s, r=document) => r.querySelector(s);
  const tray = $("#widgetTray"), canvas = $("#placedWidgets"), workspace = $("#workspace");
  if (!tray || !canvas || !workspace) return;
  const KEY = "desktop.widget-studio.v1";
  const DEFAULT_TRAY = ["clock","weather","tasks","calendar","focus"];
  const CATALOG = [
    ["clock","Clock","Live digital clock","◷"],["date","Date","Day and date","▦"],
    ["weather","Weather","Your chosen city and conditions","☼"],["tasks","Tasks","Your own checklist","✓"],
    ["notes","Sticky note","A note on your desktop","✎"],["calendar","Calendar","Monthly calendar","▦"],
    ["focus","Focus timer","Custom focus countdown","◉"],["links","Quick links","Your favourite websites","↗"]
  ];
  let state = { tray: DEFAULT_TRAY, widgets: [] };
  let hasStudioState = false;
  try { const raw=localStorage.getItem(KEY); hasStudioState=raw!==null; state = {...state, ...(JSON.parse(raw||"{}")||{})}; } catch {}
  if (!Array.isArray(state.tray)) state.tray = [...DEFAULT_TRAY];
  if (!Array.isArray(state.widgets)) state.widgets = [];
  const persist = () => { try { localStorage.setItem(KEY, JSON.stringify(state)); } catch { toast("Widget storage is full. Remove a photo or widget and try again."); } };
  const toast = message => window.dispatchEvent(new CustomEvent("wippix:toast",{detail:{message}}));
  const catalog = id => CATALOG.find(item=>item[0]===id);
  const esc = value => String(value??"").replace(/[&<>"']/g,ch=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[ch]));
  const uid = () => "studio-"+Date.now().toString(36)+"-"+Math.random().toString(36).slice(2,7);
  const defaultData = type => ({
    clock:{format:"24"},date:{},weather:{city:"Chișinău",condition:"Partly cloudy",temperature:"18°"},
    tasks:{items:[{text:"Plan the day",done:false},{text:"Finish a project",done:false},{text:"Take a break",done:false}]},
    notes:{text:"Double-click Edit to write something…"},
    calendar:{},focus:{minutes:25,label:"Focus session"},
    links:{items:[{label:"Wikipedia",url:"https://wikipedia.org"},{label:"YouTube",url:"https://youtube.com"}]}
  }[type]||{});
  if (!hasStudioState) {
    try {
      const legacy=JSON.parse(localStorage.getItem("desktop.widgets.v1")||"[]");
      state.widgets=legacy.filter(x=>["focus","tasks","schedule"].includes(x.kind)).map(x=>({
        id:uid(),type:x.kind==="schedule"?"calendar":x.kind,x:x.x||16,y:x.y||16,size:"medium",
        data:x.kind==="tasks"?{items:["Buy groceries","Walk the dog","Watch Netflix"].map((text,i)=>({text,done:!!x.tasks?.[i]}))}:defaultData(x.kind==="schedule"?"calendar":x.kind)
      }));
    } catch {}
  }
  canvas.querySelectorAll(".placed-widget:not(.studio-widget)").forEach(card=>{if(card._focusInterval)clearInterval(card._focusInterval);card.remove();});
  try { localStorage.removeItem("desktop.widgets.v1"); } catch {}
  state.layouts = state.layouts && typeof state.layouts==="object" ? state.layouts : {};
  function snapshotLayout(){return state.widgets.map(item=>({id:item.id,type:item.type,x:item.x,y:item.y,width:item.width||null,height:item.height||null,size:item.size||"medium",data:item.data||defaultData(item.type)}));}
  function saveLayout(){
    const name=(window.prompt("Name this widget layout:","My layout")||"").trim().slice(0,32);
    if(!name)return;
    state.layouts[name]=snapshotLayout();persist();renderTray();toast("Layout saved: "+name);
  }
  function loadLayout(name){
    const layout=state.layouts?.[name];if(!Array.isArray(layout))return;
    canvas.querySelectorAll(".studio-widget").forEach(card=>card.remove());
    state.widgets=JSON.parse(JSON.stringify(layout));persist();
    state.widgets.forEach(item=>add(item.type,item.data,item));toast("Layout loaded: "+name);
  }
  const WIDGET_SVGS = {
    clock: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3.5 2"/></svg>',
    date: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><rect x="3" y="5" width="18" height="16" rx="3"/><path d="M8 3v4M16 3v4M3 10h18"/></svg>',
    weather: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="4"/><path d="M12 3v2M12 19v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M3 12h2M19 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/></svg>',
    tasks: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 11l3 3 8-8"/><path d="M20 12v6a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h9"/></svg>',
    notes: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M14 3H6a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V9z"/><path d="M14 3v6h6M8 13h8M8 17h5"/></svg>',
    calendar: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><rect x="3" y="4" width="18" height="17" rx="3"/><path d="M3 10h18M8 2v4M16 2v4"/></svg>',
    focus: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="4"/><circle cx="12" cy="12" r="1" fill="currentColor"/></svg>',
    links: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"/><path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"/></svg>'
  };

  function renderTray() {
    tray.innerHTML = "";
    tray.classList.add("widget-studio-tray");
    const toolbar = document.createElement("div"); toolbar.className="widget-studio-toolbar";
    toolbar.innerHTML='<span>GALLERY</span><div class="widget-studio-toolbar-actions"><button type="button" id="widgetStudioSaveLayout" title="Save current widget layout">Save</button><button type="button" id="widgetStudioManage" title="Customize widgets">Edit</button></div>';
    tray.append(toolbar);
    const grid = document.createElement("div");
    grid.className = "widget-studio-grid";
    state.tray.forEach(type=>{
      const meta=catalog(type); if(!meta)return;
      const card=document.createElement("button"); card.type="button"; card.className="tray-card glass-card widget-studio-item widget-tile-" + type;
      card.dataset.studioAdd=type;card.draggable=true;
      card.addEventListener("dragstart",event=>{event.dataTransfer.setData("wippix-widget-type",type);event.dataTransfer.effectAllowed="copy";});
      const iconHtml = WIDGET_SVGS[type] || meta[3];
      card.innerHTML='<div class="widget-tile-top"><span class="tray-icon widget-badge-'+type+'">'+iconHtml+'</span><span class="drag-grip" aria-hidden="true">+</span></div><div class="widget-tile-copy"><strong>'+esc(meta[1])+'</strong><small>'+esc(meta[2])+'</small></div>';
      card.addEventListener("click",()=>add(type));
      grid.append(card);
    });
    tray.append(grid);
    if (!state.tray.length) {
      const empty=document.createElement("p"); empty.className="widget-studio-empty"; empty.textContent="Your tray is empty. Choose Edit to add widgets."; tray.append(empty);
    }
    $("#widgetStudioManage")?.addEventListener("click",openManager);
    $("#widgetStudioSaveLayout")?.addEventListener("click",saveLayout);
    const savedNames = Object.keys(state.layouts||{});
    if (savedNames.length) {
      const layoutSelect=document.createElement("select");layoutSelect.id="widgetStudioLayoutSelect";layoutSelect.setAttribute("aria-label","Load saved widget layout");
      layoutSelect.innerHTML='<option value="">Layouts</option>'+savedNames.map(name=>'<option value="'+esc(name)+'">'+esc(name)+'</option>').join("");
      layoutSelect.addEventListener("change",()=>{if(layoutSelect.value)loadLayout(layoutSelect.value);layoutSelect.value="";});
      toolbar.querySelector(".widget-studio-toolbar-actions")?.prepend(layoutSelect);
    }
    const hint=$("#trayHint"); if(hint) hint.textContent="Click or drag onto desktop";
  }
  function openManager() {
    if ($("#widgetStudioManager")) { $("#widgetStudioManager").remove(); return; }
    const panel=document.createElement("section"); panel.id="widgetStudioManager"; panel.className="widget-studio-manager glass-panel";
    panel.innerHTML='<div class="widget-studio-manager-head"><div><span class="eyebrow">PERSONALISE</span><h3>Widget library</h3><p>Choose what appears in your tray</p></div><button type="button" aria-label="Close">×</button></div><div class="widget-studio-catalog"></div><div class="widget-studio-manager-foot"><span>Changes save automatically</span><button type="button" data-reset-tray>Reset tray</button></div>';
    document.body.append(panel);
    panel.querySelector(".widget-studio-manager-head button").addEventListener("click",()=>panel.remove());
    const list=$(".widget-studio-catalog",panel);
    CATALOG.forEach(([id,name,desc,icon])=>{
      const active=state.tray.includes(id);
      const row=document.createElement("div"); row.className="widget-studio-catalog-row";
      row.innerHTML='<span class="widget-studio-catalog-icon">'+icon+'</span><span class="widget-studio-catalog-copy"><strong>'+name+'</strong><small>'+desc+'</small></span><button type="button" aria-pressed="'+active+'">'+(active?"In tray":"Add")+'</button>';
      row.querySelector("button").addEventListener("click",()=>{
        if(state.tray.includes(id)) state.tray=state.tray.filter(x=>x!==id);
        else state.tray.push(id);
        persist(); renderTray(); panel.remove(); openManager();
      });
      list.append(row);
    });
    $("[data-reset-tray]",panel).addEventListener("click",()=>{state.tray=[...DEFAULT_TRAY];persist();renderTray();panel.remove();openManager();});
  }
  function createContent(type,data,body,card) {
    if(type==="clock"){
      body.innerHTML='<div class="studio-clock-time">--:--</div><div class="studio-clock-date"></div>';
      const paint=()=>{const now=new Date();body.querySelector(".studio-clock-time").textContent=now.toLocaleTimeString([], {hour:"2-digit",minute:"2-digit",hour12:data.format!=="24"});body.querySelector(".studio-clock-date").textContent=now.toLocaleDateString([], {weekday:"long",month:"long",day:"numeric"});};
      paint(); const timer=setInterval(()=>{if(!body.isConnected){clearInterval(timer);return;}paint();},1000);
    } else if(type==="date"){
      const now=new Date();body.innerHTML='<div class="studio-date-day">'+now.getDate()+'</div><div class="studio-date-month">'+esc(now.toLocaleDateString([], {weekday:"long",month:"long",year:"numeric"}))+'</div>';
    } else if(type==="weather"){
      body.innerHTML='<div class="studio-weather-temp">'+esc(data.temperature||"18°")+'</div><div class="studio-weather-condition">'+esc(data.condition||"Partly cloudy")+'</div><div class="studio-weather-city">'+esc(data.city||"Your city")+'</div><small class="studio-widget-disclaimer">Manually configured · Demo data</small>';
    } else if(type==="tasks"){
      const items=Array.isArray(data.items)?data.items:[];
      body.innerHTML='<div class="studio-task-list"></div><form class="studio-add-row"><input maxlength="90" placeholder="Add a task…" aria-label="New task"><button type="submit">＋</button></form>';
      const list=body.querySelector(".studio-task-list");
      const paint=()=>{list.innerHTML="";items.forEach((item,i)=>{const row=document.createElement("label");row.className="studio-task";const cb=document.createElement("input");cb.type="checkbox";cb.checked=!!item.done;const text=document.createElement("span");text.textContent=item.text; text.className=item.done?"is-done":"";const del=document.createElement("button");del.type="button";del.textContent="×";del.setAttribute("aria-label","Remove task");cb.addEventListener("change",()=>{item.done=cb.checked;text.classList.toggle("is-done",cb.checked);saveWidget(card);});del.addEventListener("click",()=>{items.splice(i,1);data.items=items;paint();saveWidget(card);});row.append(cb,text,del);list.append(row);});};
      paint();body.querySelector("form").addEventListener("submit",e=>{e.preventDefault();const input=e.currentTarget.querySelector("input");if(!input.value.trim())return;items.push({text:input.value.trim(),done:false});data.items=items;input.value="";paint();saveWidget(card);});
    } else if(type==="notes"){
      const area=document.createElement("textarea");area.className="studio-note-area";area.maxLength=2000;area.placeholder="Write a note…";area.value=data.text||"";area.addEventListener("input",()=>{data.text=area.value;saveWidget(card);});body.append(area);
    } else if(type==="calendar"){
      const now=new Date(), year=now.getFullYear(), month=now.getMonth();
      const first=new Date(year,month,1).getDay(), days=new Date(year,month+1,0).getDate();
      body.innerHTML='<div class="studio-calendar-title">'+esc(now.toLocaleDateString([], {month:"long",year:"numeric"}))+'</div><div class="studio-calendar-grid"></div>';
      const grid=body.querySelector(".studio-calendar-grid");
      ["S","M","T","W","T","F","S"].forEach(day=>{const el=document.createElement("span");el.className="studio-calendar-weekday";el.textContent=day;grid.append(el);});
      for(let i=0;i<first;i++){const el=document.createElement("span");grid.append(el);}
      for(let d=1;d<=days;d++){const el=document.createElement("span");el.textContent=d;if(d===now.getDate())el.className="is-today";grid.append(el);}
    } else if(type==="focus"){
      const mins=Math.max(1,Math.min(180,Number(data.minutes)||25));let remaining=mins*60, interval=0;
      body.innerHTML='<div class="studio-focus-time">'+String(mins).padStart(2,"0")+':00</div><div class="studio-focus-actions"><button type="button" data-start>Start</button><button type="button" data-reset>Reset</button></div>';
      const display=body.querySelector(".studio-focus-time"),start=body.querySelector("[data-start]");
      const paint=()=>display.textContent=String(Math.floor(remaining/60)).padStart(2,"0")+":"+String(remaining%60).padStart(2,"0");
      start.addEventListener("click",()=>{if(interval){clearInterval(interval);interval=0;start.textContent="Resume";return;}start.textContent="Pause";interval=setInterval(()=>{remaining=Math.max(0,remaining-1);paint();if(!remaining){clearInterval(interval);interval=0;start.textContent="Done";toast("Focus session complete.");}},1000);});
      body.querySelector("[data-reset]").addEventListener("click",()=>{clearInterval(interval);interval=0;remaining=mins*60;paint();start.textContent="Start";});
    } else if(type==="links"){
      body.innerHTML='<div class="studio-links-list"></div><form class="studio-add-row"><input maxlength="50" placeholder="Link name"><input type="url" placeholder="https://…" aria-label="Website URL"><button type="submit">＋</button></form>';
      const list=body.querySelector(".studio-links-list"),items=Array.isArray(data.items)?data.items:[];
      const paint=()=>{list.innerHTML="";items.forEach(item=>{const a=document.createElement("a");a.href=item.url;a.target="_blank";a.rel="noopener noreferrer";a.textContent=item.label;list.append(a);});};
      paint();body.querySelector("form").addEventListener("submit",e=>{e.preventDefault();const [name,url]=e.currentTarget.querySelectorAll("input");try{const parsed=new URL(url.value);if(!["http:","https:"].includes(parsed.protocol))return;items.push({label:name.value.trim()||parsed.hostname,url:parsed.href});data.items=items;name.value="";url.value="";paint();saveWidget(card);}catch{}});
    }
  }
  function saveWidget(card){const item=state.widgets.find(x=>x.id===card.dataset.studioId);if(item){item.data=card._studioData;persist();}}
  function add(type, data=defaultData(type), saved=null) {
    const meta=catalog(type);if(!meta)return;
    const bounds=workspace.getBoundingClientRect(),count=canvas.children.length;
    const item=saved||{id:uid(),type,x:Math.max(12,bounds.width/2-100+(count%4)*18),y:Math.max(12,bounds.height/2-65+(count%4)*18),size:"medium",data};
    const card=document.createElement("article");card.className="placed-widget glass-panel studio-widget";card.dataset.studioId=item.id;card.dataset.studioType=type;card.dataset.size=item.size||"medium";
    card.style.left=(Number.isFinite(Number(item.x))?Number(item.x):12)+"px";card.style.top=(Number.isFinite(Number(item.y))?Number(item.y):12)+"px";if(Number(item.width)>0)card.style.width=Math.max(165,Number(item.width))+"px";if(Number(item.height)>0)card.style.height=Math.max(110,Number(item.height))+"px";
    const head=document.createElement("header");head.className="studio-widget-head";head.innerHTML='<span class="studio-widget-symbol">'+meta[3]+'</span><strong>'+meta[1]+'</strong><div class="studio-widget-actions"><button type="button" data-size title="Change size" aria-label="Change size">↗</button><button type="button" data-edit title="Edit widget" aria-label="Edit widget">⋯</button><button type="button" data-remove title="Remove widget" aria-label="Remove widget">×</button></div>';
    const body=document.createElement("div");body.className="studio-widget-body";
    card._studioData=item.data||defaultData(type);createContent(type,card._studioData,body,card);
    const resize=document.createElement("button");resize.type="button";resize.className="studio-widget-resize";resize.title="Drag to resize";resize.setAttribute("aria-label","Resize widget");resize.textContent="⌟";
    card.append(head,body,resize);canvas.append(card);
    head.querySelector("[data-remove]").addEventListener("click",()=>{card.remove();state.widgets=state.widgets.filter(x=>x.id!==item.id);persist();});
    head.querySelector("[data-size]").addEventListener("click",()=>{const sizes=["small","medium","wide"];card.dataset.size=sizes[(sizes.indexOf(card.dataset.size)+1)%sizes.length];const r=card.getBoundingClientRect(),b=workspace.getBoundingClientRect();item.size=card.dataset.size;item.x=Math.min(r.left-b.left,b.width-card.offsetWidth-8);persist();});
    head.querySelector("[data-edit]").addEventListener("click",()=>editWidget(card));
    let drag=null;
    head.addEventListener("pointerdown",e=>{if(e.button!==0||e.target.closest("button"))return;const r=card.getBoundingClientRect(),b=workspace.getBoundingClientRect();drag={id:e.pointerId,x:e.clientX,y:e.clientY,left:r.left-b.left,top:r.top-b.top,moved:false};head.setPointerCapture(e.pointerId);});
    head.addEventListener("pointermove",e=>{if(!drag||drag.id!==e.pointerId)return;const dx=e.clientX-drag.x,dy=e.clientY-drag.y;if(!drag.moved&&Math.hypot(dx,dy)<3)return;drag.moved=true;const b=workspace.getBoundingClientRect();card.style.left=Math.max(6,Math.min(b.width-card.offsetWidth-6,drag.left+dx))+"px";card.style.top=Math.max(6,Math.min(b.height-card.offsetHeight-6,drag.top+dy))+"px";});
    const finish=e=>{if(!drag||drag.id!==e.pointerId)return;if(drag.moved){item.x=parseFloat(card.style.left);item.y=parseFloat(card.style.top);if(localStorage.getItem("desktop.widget-snap")!=="off"){const grid=16;item.x=Math.round(item.x/grid)*grid;item.y=Math.round(item.y/grid)*grid;card.style.left=item.x+"px";card.style.top=item.y+"px";}persist();}drag=null;};
    head.addEventListener("pointerup",finish);head.addEventListener("pointercancel",finish);
    let sizing=null;
    resize.addEventListener("pointerdown",e=>{if(e.button!==0)return;const r=card.getBoundingClientRect();sizing={id:e.pointerId,x:e.clientX,y:e.clientY,w:r.width,h:r.height};resize.setPointerCapture(e.pointerId);e.preventDefault();});
    resize.addEventListener("pointermove",e=>{if(!sizing||sizing.id!==e.pointerId)return;const b=workspace.getBoundingClientRect();card.style.width=Math.max(165,Math.min(b.width-12-parseFloat(card.style.left),sizing.w+e.clientX-sizing.x))+"px";card.style.height=Math.max(110,Math.min(b.height-12-parseFloat(card.style.top),sizing.h+e.clientY-sizing.y))+"px";});
    const finishSize=e=>{if(!sizing||sizing.id!==e.pointerId)return;item.width=card.offsetWidth;item.height=card.offsetHeight;item.x=parseFloat(card.style.left)||0;item.y=parseFloat(card.style.top)||0;if(localStorage.getItem("desktop.widget-snap")!=="off"){const grid=16;item.width=Math.max(165,Math.round(item.width/grid)*grid);item.height=Math.max(110,Math.round(item.height/grid)*grid);card.style.width=item.width+"px";card.style.height=item.height+"px";}persist();sizing=null;};
    resize.addEventListener("pointerup",finishSize);resize.addEventListener("pointercancel",finishSize);
    if(!state.widgets.some(x=>x.id===item.id))state.widgets.push(item);
    persist();window.dispatchEvent(new CustomEvent("wippix:widget-added"));return card;
  }
  workspace.addEventListener("dragover",event=>{if(event.dataTransfer?.types?.includes("wippix-widget-type"))event.preventDefault();});
  workspace.addEventListener("drop",event=>{
    const type=event.dataTransfer?.getData("wippix-widget-type");
    if(!type||!catalog(type))return;
    event.preventDefault();
    const bounds=workspace.getBoundingClientRect();
    const x=Math.max(8,Math.min(event.clientX-bounds.left-100,bounds.width-190));
    const y=Math.max(8,Math.min(event.clientY-bounds.top-35,bounds.height-110));
    add(type,defaultData(type),{id:uid(),type,x,y,size:"medium",data:defaultData(type)});
  });
  function editWidget(card){
    const type=card.dataset.studioType,data=card._studioData;
    const labels={weather:[["city","City"],["temperature","Temperature"],["condition","Conditions"]],clock:[["format","Time format"]],focus:[["minutes","Duration in minutes"]],notes:[["text","Note text"]]};
    const fields=labels[type]||[];
    if(!fields.length){toast("Edit this widget using its controls.");return;}
    const panel=document.createElement("section");panel.className="widget-studio-edit glass-panel";
    panel.innerHTML='<div class="widget-studio-manager-head"><div><span class="eyebrow">WIDGET SETTINGS</span><h3>Edit '+esc(catalog(type)[1])+'</h3></div><button type="button">×</button></div><form></form>';
    const form=$("form",panel);
    fields.forEach(([key,label])=>{const wrap=document.createElement("label");wrap.textContent=label;const input=key==="text"?document.createElement("textarea"):document.createElement("input");input.value=data[key]??(key==="format"?"24":key==="minutes"?"25":"");input.name=key;if(key==="minutes")input.type="number";wrap.append(input);form.append(wrap);});
    const save=document.createElement("button");save.type="submit";save.textContent="Save changes";form.append(save);
    panel.querySelector("button").addEventListener("click",()=>panel.remove());
    form.addEventListener("submit",e=>{e.preventDefault();new FormData(form).forEach((v,k)=>{data[k]=k==="minutes"?Math.max(1,Math.min(180,Number(v)||25)):String(v).slice(0,2000);});const item=state.widgets.find(x=>x.id===card.dataset.studioId);if(item)item.data=data;persist();panel.remove();const replacement=add(type,data,{...item,x:parseFloat(card.style.left)||10,y:parseFloat(card.style.top)||10,size:card.dataset.size,width:card.offsetWidth,height:card.offsetHeight});card.remove();toast("Widget updated.");});
    document.body.append(panel);
  }
  state.widgets.forEach(item=>{if(item&&catalog(item.type))add(item.type,item.data,item);});
  renderTray();
})();
(() => {
"use strict";
const CURRENT_VERSION="0.5.9", RELEASE_API="https://api.github.com/repos/Dnl24x/Desktop/releases/latest", RAW="https://raw.githubusercontent.com/Dnl24x/Desktop/main/updates";
const K={installed:"wippix.updates.installed-version.v2",newsVersion:"wippix.updates.whats-new-version.v1",newsUntil:"wippix.updates.whats-new-until.v1",dismissed:"wippix.updates.dismissed-version.v1"};
let latest=null,checking=false,downloading=false,ready=false,modal=null,expiryTimer=null;
const $=(s,r=document)=>r.querySelector(s);
const bridge=()=>{try{return window.chrome?.webview?.hostObjects?.wippixSystem||null}catch{return null}};
const safe=v=>String(v||"").replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
function compare(a,b){const x=String(a||"0").replace(/^v/i,"").split(/[.+-]/).map(n=>parseInt(n,10)||0),y=String(b||"0").replace(/^v/i,"").split(/[.+-]/).map(n=>parseInt(n,10)||0);for(let i=0;i<Math.max(x.length,y.length);i++){const z=(x[i]||0)-(y[i]||0);if(z)return z}return 0}
function status(s){const n=$("#wippixUpdateStatus");if(n)n.textContent=s}
function progress(v,s,show=true){const p=$("#wippixUpdateProgress"),f=$("#wippixUpdateProgressFill"),l=$("#wippixUpdateProgressLabel");if(p)p.hidden=!show;if(f)f.style.width=Math.max(0,Math.min(100,Number(v)||0))+"%";if(l)l.textContent=s||""}
function toast(s){const n=$("#toast");if(n){n.textContent=s;n.classList.add("visible");clearTimeout(toast.timer);toast.timer=setTimeout(()=>n.classList.remove("visible"),3500)}window.dispatchEvent(new CustomEvent("wippix:toast",{detail:{message:s}}))}
async function json(url){const r=await fetch(url,{cache:"no-store",headers:{Accept:"application/vnd.github+json"}});if(!r.ok)throw Error("GitHub returned HTTP "+r.status);return r.json()}
function addMenu(){const m=$("#cometSystemMenu");if(!m||m.querySelector("[data-wippix-update-action='whats-new']"))return;const d=document.createElement("div");d.className="update-menu-divider";d.dataset.wippixUpdateDivider="";d.hidden=true;const n=document.createElement("button");n.type="button";n.setAttribute("role","menuitem");n.dataset.wippixUpdateAction="whats-new";n.hidden=true;n.innerHTML='<span class="update-menu-icon"><svg viewBox="0 0 24 24"><path d="m12 3 2.4 5.6L20 11l-5.6 2.4L12 19l-2.4-5.6L4 11l5.6-2.4Z"/></svg></span><span>What’s New</span><span class="menu-chevron">↗</span>';const u=document.createElement("button");u.type="button";u.setAttribute("role","menuitem");u.dataset.wippixUpdateAction="install";u.hidden=true;u.innerHTML='<span class="update-menu-icon"><svg viewBox="0 0 24 24"><path d="M12 3v12m-5-5 5 5 5-5M4 20h16"/></svg></span><span>Update Wippix</span><span class="update-new-dot"></span>';m.append(d,n,u);syncMenu()}
function syncMenu(){const n=$("[data-wippix-update-action='whats-new']"),u=$("[data-wippix-update-action='install']"),d=$("[data-wippix-update-divider]"),until=Number(localStorage.getItem(K.newsUntil)||0),show=until>Date.now()&&localStorage.getItem(K.newsVersion)===CURRENT_VERSION;if(n)n.hidden=!show;if(u){u.hidden=!latest;if(latest){const label=u.querySelector("span:nth-child(2)");if(label)label.textContent=ready?"Install update & restart":"Update to Wippix "+latest.version}}if(d)d.hidden=!(show||Boolean(latest));if(expiryTimer)clearTimeout(expiryTimer);if(show)expiryTimer=setTimeout(syncMenu,Math.min(60000,Math.max(1000,until-Date.now()+50)))}
function recordVersion(){const old=localStorage.getItem(K.installed)||localStorage.getItem("desktop.updates.last-intro-version.v1");if(old&&compare(CURRENT_VERSION,old)>0){localStorage.setItem(K.newsVersion,CURRENT_VERSION);localStorage.setItem(K.newsUntil,String(Date.now()+86400000))}localStorage.setItem(K.installed,CURRENT_VERSION);const n=$("#wippixInstalledVersion");if(n)n.textContent=CURRENT_VERSION;syncMenu()}
function updateCount(){const f=$("#lockNotificationFeed");if(!f)return;const c=f.querySelectorAll(".lock-notification").length,s=$("#lockNotificationSummary"),b=$("#lockNotificationCount");if(s)s.textContent=c+(c===1?" recent alert":" recent alerts");if(b){b.textContent=String(c);b.hidden=!c}}
function notify(){if(!latest||localStorage.getItem(K.dismissed)===latest.version)return;const f=$("#lockNotificationFeed");if(!f||f.querySelector("[data-wippix-update-notification]"))return;const c=document.createElement("article");c.className="lock-notification wippix-update-notification";c.dataset.wippixUpdateNotification="";c.innerHTML='<span class="notification-app-icon notification-app-wippix" aria-hidden="true">✦</span><div class="lock-notification-content"><div class="lock-notification-meta"><strong>Wippix Update</strong><time>Just now</time></div><p></p><button type="button" class="wippix-update-notification-action" data-wippix-update-action="download">Download update</button></div><button class="lock-notification-dismiss" type="button" data-wippix-update-dismiss aria-label="Dismiss Wippix update notification">×</button>';$("p",c).textContent="Wippix "+latest.version+" is available. Download the verified installer to update your desktop.";f.prepend(c);updateCount();toast("Wippix "+latest.version+" is available")}
async function check(manual=false){
  if(checking)return;
  checking=true;
  if(manual)status("Checking GitHub for the latest stable release…");
  try{
    // Fetch through the browser's asynchronous network stack. Calling the old
    // native GetLatestReleaseJson method blocked the WebView2 host thread while
    // HttpClient waited for GitHub (up to 20 seconds).
    const release=await json(RELEASE_API);
    const version=String(release.tag_name||"").replace(/^v/i,"");
    if(!version||compare(version,CURRENT_VERSION)<=0){
      latest=null;ready=false;
      status("You’re up to date · Wippix "+CURRENT_VERSION);
      const button=$("#wippixInstallUpdate");
      if(button)button.hidden=true;
      syncMenu();
      return;
    }

    const installer=(release.assets||[]).find(asset=>asset.name==="Wippix-Desktop-Setup.exe");
    const manifestAsset=(release.assets||[]).find(asset=>asset.name==="Wippix-Update.json");
    if(!installer?.browser_download_url)throw Error("The latest stable release does not include the Wippix installer.");

    let digest=String(installer.digest||"").replace(/^sha256:/i,"");
    let data;
    if(/^[a-f0-9]{64}$/i.test(digest)){
      data={product:"Wippix Desktop",version,installerUrl:installer.browser_download_url,sha256:digest,notes:release.body||""};
    }else if(manifestAsset?.browser_download_url){
      const manifest=await json(manifestAsset.browser_download_url);
      data={...manifest,version:manifest.version||version};
    }else{
      throw Error("GitHub did not provide a verified installer checksum.");
    }

    const remoteVersion=String(data.version||"");
    if(!remoteVersion||compare(remoteVersion,CURRENT_VERSION)<=0){
      latest=null;ready=false;
      status("You’re up to date · Wippix "+CURRENT_VERSION);
      const button=$("#wippixInstallUpdate");
      if(button)button.hidden=true;
      syncMenu();
      return;
    }
    if(data.product!=="Wippix Desktop"||
      !/^https:\/\/github\.com\/Dnl24x\/Desktop\/releases\/download\/v[\d.]+\/Wippix-Desktop-Setup\.exe$/i.test(data.installerUrl||"")||
      !/^[a-f0-9]{64}$/i.test(data.sha256||"")){
      throw Error("The published update information failed validation.");
    }

    latest={...data,version:remoteVersion};
    status("Update available · Wippix "+remoteVersion);
    const button=$("#wippixInstallUpdate");
    if(button){
      button.hidden=false;
      button.disabled=false;
      button.textContent="Download update "+remoteVersion;
    }
    syncMenu();
    notify();
  }catch(error){
    latest=null;
    syncMenu();
    const message="Could not check for updates · "+error.message;
    status(message);
    if(manual)toast(message);
  }finally{
    checking=false;
  }
}
async function poll(){const n=bridge();if(!n)return;try{const s=JSON.parse(await n.GetUpdateDownloadStatus());progress(s.progress,s.message+(s.state==="downloading"?" · "+s.progress+"%":""),s.state!=="idle");if(s.state==="starting"||s.state==="downloading"){setTimeout(poll,500);return}downloading=false;const b=$("#wippixInstallUpdate");if(b)b.disabled=false;if(s.state==="ready"){ready=true;status("Wippix "+s.version+" downloaded and verified.");if(b)b.textContent="Install update & restart";progress(100,"Verified installer saved · ready to install");syncMenu();toast("Wippix update downloaded and verified")}else{ready=false;status("Update download failed · "+s.message);progress(0,s.message)}}catch(e){downloading=false;status("Could not read update status · "+e.message);const b=$("#wippixInstallUpdate");if(b)b.disabled=false}}
async function download(){if(!latest||downloading)return;const n=bridge();if(!n){status("In-app installation is available in the installed Wippix desktop.");return}downloading=true;status("Preparing Wippix "+latest.version+"…");const b=$("#wippixInstallUpdate");if(b)b.disabled=true;progress(0,"Preparing secure download");try{await n.BeginUpdateDownload(latest.installerUrl,latest.sha256,latest.version);poll()}catch(e){downloading=false;if(b)b.disabled=false;status("Could not start download · "+e.message);progress(0,e.message)}}
async function install(){const n=bridge();if(!n)return;if(!confirm("Wippix will close briefly, install the verified update, and restart. Your settings and original Windows appearance backup will be kept. You will not need to run first-time setup again. Continue?"))return;try{await n.PrepareUpdateInstall();status("Closing Wippix and opening the installer…");setTimeout(()=>{try{n.ExitForUpdate()}catch{}},700)}catch(e){status("Could not start the installer · "+e.message);toast("Could not start the Wippix installer.")}}
function modalShow(title,subtitle,body){if(!modal){modal=document.createElement("section");modal.className="wippix-update-overlay";modal.hidden=true;modal.innerHTML='<div class="wippix-update-dialog" role="dialog" aria-modal="true" aria-labelledby="wippixUpdateTitle"><header class="wippix-update-header"><div><span class="wippix-update-eyebrow">WIPPIX DESKTOP</span><h2 id="wippixUpdateTitle"></h2><p class="wippix-update-subtitle"></p></div><button type="button" class="wippix-update-close" aria-label="Close">×</button></header><div class="wippix-update-body"></div><footer class="wippix-update-footer"><span class="wippix-update-version"></span><button type="button" class="wippix-update-done">Done</button></footer></div>';document.body.append(modal);modal.addEventListener("click",e=>{if(e.target===modal||e.target.closest(".wippix-update-close,.wippix-update-done")){modal.classList.remove("is-visible");setTimeout(()=>{if(modal)modal.hidden=true},220)}})}$("#wippixUpdateTitle",modal).textContent=title;$(".wippix-update-subtitle",modal).textContent=subtitle;$(".wippix-update-body",modal).innerHTML=body;$(".wippix-update-version",modal).textContent="Wippix "+CURRENT_VERSION;modal.hidden=false;requestAnimationFrame(()=>modal.classList.add("is-visible"))}
async function whatsNew(){let list=[];try{list=await json(RAW+"/catalog.json")}catch{}const item=Array.isArray(list)?list.find(x=>x.version===CURRENT_VERSION):null;const body=item?.sections?.length?item.sections.map(s=>'<section class="wippix-release-section"><h3>'+safe(s.title)+'</h3><ul>'+(s.items||[]).map(x=>'<li>'+safe(x)+'</li>').join("")+'</ul></section>').join(""):'<div class="wippix-update-empty"><strong>Wippix has been updated.</strong><p>The latest improvements are installed.</p></div>';modalShow("What’s New","The changes in your newly installed version.",body)}
document.addEventListener("click",e=>{if(e.target.closest("#wippixCheckUpdates")){e.preventDefault();check(true);return}if(e.target.closest("#wippixInstallUpdate")){e.preventDefault();ready?install():download();return}const a=e.target.closest("[data-wippix-update-action]")?.dataset.wippixUpdateAction;if(a==="whats-new"){e.preventDefault();e.stopPropagation();whatsNew()}if(a==="install"||a==="download"){e.preventDefault();e.stopPropagation();ready?install():download()}if(e.target.closest("[data-wippix-update-dismiss]")){if(latest)localStorage.setItem(K.dismissed,latest.version);e.target.closest("[data-wippix-update-notification]")?.remove();updateCount()}},true);
recordVersion();addMenu();updateCount();check(false);setInterval(()=>check(false),6*60*60*1000);document.addEventListener("visibilitychange",()=>{if(!document.hidden)check(false)});
window.WippixUpdates={check:()=>check(true),get installedVersion(){return CURRENT_VERSION},get updateAvailable(){return Boolean(latest)}};
})();
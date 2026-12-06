(() => {
  const canvas = document.getElementById("wallpaperCanvas");
  if (!canvas) return;

  // Detect phones before mobile.js runs: glass.js is loaded first in the page.
  // This keeps the first wallpaper frame from using desktop GPU resolution.
  const isMobileViewport = () => {
    if (document.body?.dataset.device === "mobile") return true;
    if (navigator.userAgentData?.mobile === true) return true;
    if (/Android|iPhone|iPad|iPod|Mobile|Windows Phone|IEMobile/i.test(navigator.userAgent || "")) return true;
    if (window.matchMedia("(max-width: 760px)").matches) return true;
    return window.matchMedia("(pointer: coarse)").matches && window.innerWidth <= 1024;
  };

  const gl = canvas.getContext("webgl2", {
    alpha: false,
    antialias: true,
    powerPreference: "high-performance",
    preserveDrawingBuffer: true
  });

  if (!gl) {
    console.warn("Desktop: WebGL 2 unavailable. Using fallback wallpaper.");
    const ctx = canvas.getContext("2d");
    let fallbackWallpaperPhoto = null;
    let fallbackWallpaperRequest = 0;
    const paintFallback = () => {
      const mobileRender = isMobileViewport();
    const dpr = Math.min(window.devicePixelRatio || 1, mobileRender ? 1.15 : 1.75);
      canvas.width = Math.round(innerWidth * dpr);
      canvas.height = Math.round(innerHeight * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      const gradient = ctx.createLinearGradient(0, 0, innerWidth, innerHeight);
      gradient.addColorStop(0, "#dedede");
      gradient.addColorStop(.5, "#777");
      gradient.addColorStop(1, "#bcbcbc");
      ctx.fillStyle = gradient;
      ctx.fillRect(0, 0, innerWidth, innerHeight);
      if (fallbackWallpaperPhoto) {
        const scale = Math.max(innerWidth / fallbackWallpaperPhoto.width, innerHeight / fallbackWallpaperPhoto.height);
        const width = fallbackWallpaperPhoto.width * scale;
        const height = fallbackWallpaperPhoto.height * scale;
        ctx.drawImage(fallbackWallpaperPhoto, (innerWidth - width) / 2, (innerHeight - height) / 2, width, height);
      }
    };
    window.setDesktopWallpaperImage = source => {
      const request = ++fallbackWallpaperRequest;
      if (!source) {
        fallbackWallpaperPhoto = null;
        paintFallback();
        return;
      }
      const image = new Image();
      image.onload = () => {
        if (request !== fallbackWallpaperRequest) return;
        fallbackWallpaperPhoto = image;
        paintFallback();
      };
      image.onerror = () => console.warn("Desktop: custom wallpaper photo could not be loaded.");
      image.src = source;
    };
    paintFallback();
    window.addEventListener("resize", paintFallback);
    return;
  }

  const useCssWallpaperFallback = () => {
    canvas.style.display = "none";
    document.documentElement.classList.add("wallpaper-renderer-fallback");
    console.warn("Desktop: using CSS wallpaper fallback after WebGL shader failure.");
  };

  canvas.addEventListener("webglcontextlost", event => {
    event.preventDefault();
    useCssWallpaperFallback();
  }, { once: true });

  const vertexSource = `#version 300 es
    out vec2 uv;
    void main() {
      vec2 p = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
      uv = p;
      gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
    }
  `;

  const fragmentSource = `#version 300 es
    precision highp float;
    out vec4 outColor;
    uniform vec2 resolution;
    uniform int midnight;
    uniform sampler2D wallpaperPhoto;
    uniform int photoEnabled;
    uniform vec2 photoResolution;

    float waveField(vec2 p) {
      float a = sin(p.x * 9.0 + sin(p.y * 4.0) * 1.8);
      float b = sin(p.x * 15.0 - p.y * 3.0 + sin(p.y * 6.0));
      float c = sin(p.y * 8.0 + p.x * 3.0);
      return a * .52 + b * .28 + c * .20;
    }

    vec3 wallpaper(vec2 p) {
      if (photoEnabled == 1) {
        float screenAspect = resolution.x / resolution.y;
        float photoAspect = photoResolution.x / photoResolution.y;
        vec2 photoUv = p;
        if (screenAspect > photoAspect) {
          photoUv.y = (p.y - .5) * (photoAspect / screenAspect) + .5;
        } else {
          photoUv.x = (p.x - .5) * (screenAspect / photoAspect) + .5;
        }
        return texture(wallpaperPhoto, clamp(photoUv, 0.0, 1.0)).rgb;
      }
      float wave = waveField(p);
      float bands = smoothstep(-.18, .22, wave);
      float glowA = exp(-distance(p, vec2(.20,.78)) * 3.2);
      float glowB = exp(-distance(p, vec2(.78,.28)) * 3.0);
      float glowC = exp(-distance(p, vec2(.54,.52)) * 4.2);

      vec3 deep = vec3(.012,.030,.065);
      vec3 ocean = vec3(.025,.105,.19);
      vec3 teal = vec3(.035,.34,.39);
      vec3 blue = vec3(.12,.27,.58);
      vec3 violet = vec3(.24,.16,.43);

      vec3 color = mix(deep, ocean, smoothstep(.0,1.0,p.y));
      color = mix(color, blue, bands * .56);
      color = mix(color, teal, smoothstep(.35,.92,wave) * .48);
      color += vec3(.025,.24,.30) * glowA;
      color += vec3(.16,.12,.38) * glowB;
      color += vec3(.08,.16,.31) * glowC;
      if (midnight == 1) color *= .48;
      return clamp(color, 0.0, 1.0);
    }

    void main() {
      vec2 p=gl_FragCoord.xy/resolution;
      outColor=vec4(wallpaper(p),1.0);
    }
  `;

  function compile(type, source) {
    const shader = gl.createShader(type);
    gl.shaderSource(shader, source);
    gl.compileShader(shader);
    if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) {
      console.error("Desktop shader error:", gl.getShaderInfoLog(shader));
      gl.deleteShader(shader);
      return null;
    }
    return shader;
  }

  const vertexShader = compile(gl.VERTEX_SHADER, vertexSource);
  const fragmentShader = compile(gl.FRAGMENT_SHADER, fragmentSource);
  if (!vertexShader || !fragmentShader) { useCssWallpaperFallback(); return; }

  const program = gl.createProgram();
  gl.attachShader(program, vertexShader);
  gl.attachShader(program, fragmentShader);
  gl.linkProgram(program);
  if (!gl.getProgramParameter(program, gl.LINK_STATUS)) {
    console.error("Desktop program error:", gl.getProgramInfoLog(program));
    useCssWallpaperFallback();
    return;
  }

  gl.useProgram(program);
  const uniforms = {
    resolution: gl.getUniformLocation(program, "resolution"),
    midnight: gl.getUniformLocation(program, "midnight"),
    wallpaperPhoto: gl.getUniformLocation(program, "wallpaperPhoto"),
    photoEnabled: gl.getUniformLocation(program, "photoEnabled"),
    photoResolution: gl.getUniformLocation(program, "photoResolution")
  };

  const wallpaperPhotoTexture = gl.createTexture();
  gl.activeTexture(gl.TEXTURE0);
  gl.bindTexture(gl.TEXTURE_2D, wallpaperPhotoTexture);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
  gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, 1, 1, 0, gl.RGBA, gl.UNSIGNED_BYTE, new Uint8Array([0, 0, 0, 255]));
  let wallpaperPhotoEnabled = 0;
  let wallpaperPhotoRequest = 0;
  let wallpaperPhotoWidth = canvas.width || 1;
  let wallpaperPhotoHeight = canvas.height || 1;

  function setDesktopWallpaperImage(source) {
    const request = ++wallpaperPhotoRequest;
    if (!source) {
      wallpaperPhotoEnabled = 0;
      resizeAndDraw();
      return;
    }
    const image = new Image();
    image.onload = () => {
      if (request !== wallpaperPhotoRequest) return;
      gl.activeTexture(gl.TEXTURE0);
      gl.bindTexture(gl.TEXTURE_2D, wallpaperPhotoTexture);
      gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, image);
      gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, false);
      wallpaperPhotoWidth = image.naturalWidth || image.width;
      wallpaperPhotoHeight = image.naturalHeight || image.height;
      wallpaperPhotoEnabled = 1;
      resizeAndDraw();
    };
    image.onerror = () => console.warn("Desktop: custom wallpaper photo could not be loaded.");
    image.src = source;
  }
  window.setDesktopWallpaperImage = setDesktopWallpaperImage;

  let midnight = 0;

  // Render the same rounded-SDF bevel refraction as lens-test.html over the live wallpaper.
  const wallpaperSource = document.getElementById("wallpaperCanvas");
  const controlPanel = document.getElementById("controlCentre");
  const opticalSurfaces = new Map();
  const opticalInstallations = new WeakSet();
  window.addEventListener("comet:glass-refresh", event => {
    const target = event.detail?.surface;
    if (target) {
      const draw = opticalSurfaces.get(target);
      if (draw && target.getBoundingClientRect().width > 1) {
        draw();
      }
      return;
    }
    // Keep existing refresh behavior for non-drag events such as opening a window.
    for (const [surface, draw] of opticalSurfaces) {
      if (surface.closest("#appWindowBackdrop") && surface.getBoundingClientRect().width > 1) draw();
    }
  });
  let glassPower = 0.64;
  const glassVertexSource = `#version 300 es
    out vec2 uv;
    void main() {
      vec2 p=vec2((gl_VertexID<<1)&2,gl_VertexID&2);
      uv=p;
      gl_Position=vec4(p*2.0-1.0,0.0,1.0);
    }`;
  const glassFragmentSource = `#version 300 es
    precision highp float;
    in vec2 uv;
    out vec4 outColor;
    uniform sampler2D backdrop;
    uniform vec2 resolution;
    uniform vec2 origin;
    uniform vec2 viewport;
    uniform float cornerRadius;
    uniform float glassPower;
    uniform float windowGlass;
    uniform float time;

    float roundedBox(vec2 p,vec2 halfSize,float radius) {
      vec2 q=abs(p)-halfSize+radius;
      return length(max(q,0.0))+min(max(q.x,q.y),0.0)-radius;
    }

    void main() {
      vec2 aspectP=(gl_FragCoord.xy-resolution*.5)/resolution.y;
      vec2 halfSize=vec2(resolution.x*.5/resolution.y,.5);
      float d=roundedBox(aspectP,halfSize,cornerRadius/resolution.y);
      float aa=max(fwidth(d)*1.25,.0007);
      float inside=1.0-smoothstep(-aa,aa,d);

      vec2 q=abs(aspectP)-halfSize+cornerRadius/resolution.y;
      vec2 outsideCorner=max(q,vec2(0.0));
      vec2 sdfGradient;
      if(length(outsideCorner)>.00001) {
        sdfGradient=normalize(outsideCorner)*sign(aspectP);
      } else if(q.x>q.y) {
        sdfGradient=vec2(sign(aspectP.x),0.0);
      } else {
        sdfGradient=vec2(0.0,sign(aspectP.y));
      }
      vec2 surfaceNormal=normalize(sdfGradient+vec2(1e-6));

      float bevelDepthPx=max(-d*resolution.y,0.0);
      float bevelProfile=smoothstep(0.0,4.0,bevelDepthPx)
        *(1.0-smoothstep(17.0,24.0,bevelDepthPx))*inside;
      vec2 refractOffset=-surfaceNormal*(.018*glassPower*bevelProfile);

      vec2 screenPixel=origin+vec2(gl_FragCoord.x,resolution.y-gl_FragCoord.y);
      vec2 baseUv=vec2(screenPixel.x/viewport.x,1.0-screenPixel.y/viewport.y);

      // Full-pane lensing plus slow, layered liquid-flow distortion.
      float waveA=sin(aspectP.x*8.5+aspectP.y*3.2+time*.55);
      float waveB=sin(aspectP.y*13.0-aspectP.x*4.5-time*.38);
      float waveC=sin((aspectP.x-aspectP.y)*22.0+time*.24);
      vec2 liquidFlow=vec2(
        sin(aspectP.y*9.0+aspectP.x*4.0+time*.32)*.0042
          +sin(aspectP.y*19.0-aspectP.x*6.0-time*.22)*.0018,
        cos(aspectP.x*8.0-aspectP.y*3.0-time*.28)*.0036
          +cos(aspectP.x*18.0+aspectP.y*5.0+time*.19)*.0017
      );
      vec2 paneOffset=(aspectP*.0085+liquidFlow)*glassPower*windowGlass;
      vec2 paneUv=clamp(baseUv+vec2(paneOffset.x*viewport.y/viewport.x,paneOffset.y),vec2(0.0),vec2(1.0));
      vec2 refractedUv=clamp(baseUv+vec2(refractOffset.x*viewport.y/viewport.x,refractOffset.y),vec2(0.0),vec2(1.0));

      // App-window backdrop is supplied by the browser's real backdrop-filter.
      // Do NOT repaint the wallpaper texture across the whole pane: doing so
      // creates a second, drifting copy of the desktop while the window moves.
      vec3 color;
      if(windowGlass>.5) {
        color=vec3(.16,.165,.175);
        if(bevelProfile>.001) {
          vec3 edgeRefracted=texture(backdrop,refractedUv).rgb;
          color=mix(color,edgeRefracted,bevelProfile*.18);
        }
      } else {
        vec3 background=texture(backdrop,baseUv).rgb;
        vec3 edgeRefracted=texture(backdrop,refractedUv).rgb;
        color=mix(background,edgeRefracted,inside*bevelProfile);
        float bodyAmount=inside*.055;
        color=mix(color,color*vec3(.84,.92,1.045)+vec3(.014,.027,.048),bodyAmount);
      }

      vec2 reflectionP=(q-vec2(-.34,.48))*vec2(1.05,1.15);
      float reflection=exp(-dot(reflectionP,reflectionP)*4.2);
      float paneSweep=exp(-pow((aspectP.x*.72+aspectP.y*.48+.20+sin(time*.18)*.035)/.24,2.0))
        *exp(-pow((aspectP.y-.14)/.58,2.0));
      float liquidRidge=1.0-smoothstep(.08,.72,abs(waveA*.48+waveB*.34+waveC*.18));
      color+=mix(vec3(.62,.76,.88),vec3(.88,.89,.90),windowGlass)*reflection*inside*(.085+windowGlass*.13);
      color+=mix(vec3(.78,.88,1.0),vec3(.94,.94,.95),windowGlass)*paneSweep*inside*windowGlass*.17;
      color+=mix(vec3(.24,.43,.70),vec3(.82,.83,.85),windowGlass)*liquidRidge*inside*windowGlass*.075;

      float rim=(1.0-smoothstep(aa,aa+.0028,abs(d)))*inside;
      float facingLight=max(0.0,dot(normalize(vec2(-.58,.82)),surfaceNormal));
      float upperHighlight=pow(facingLight,7.0)*rim;
      float lowerShade=pow(max(0.0,dot(normalize(vec2(.48,-.88)),surfaceNormal)),5.0)*rim;
      color+=mix(vec3(.82,.94,1.0),vec3(.94,.95,.96),windowGlass)*upperHighlight*(.34+windowGlass*.18);
      color-=mix(vec3(.10,.15,.20),vec3(.12,.12,.13),windowGlass)*lowerShade*.13;

      float innerBevel=exp(-pow((d+.006)/.006,2.0))*inside;
      color+=mix(vec3(.30,.43,.53),vec3(.58,.59,.60),windowGlass)*innerBevel*(.075+windowGlass*.10);

      // Previous pass rendered mostly the edge. App windows now have a visible
      // glass body, optical magnification and broad surface reflections.
      float bodyAlpha=inside*windowGlass*(.09+paneSweep*.12+reflection*.08+liquidRidge*.045);
      float glassAlpha=clamp((bodyAlpha+bevelProfile*.18+rim*.36
        +reflection*inside*.06*(1.0-windowGlass)+innerBevel*.12)*inside,0.0,.62);
      outColor=vec4(color,glassAlpha);
    }`;

  function compileGlassShader(gl, type, source) {
    const shader=gl.createShader(type);
    gl.shaderSource(shader,source);
    gl.compileShader(shader);
    if(!gl.getShaderParameter(shader,gl.COMPILE_STATUS)) {
      console.error("Desktop optical glass shader error:",gl.getShaderInfoLog(shader));
      gl.deleteShader(shader);
      return null;
    }
    return shader;
  }

  function installOpticalGlass(surface, watchTarget=surface, sourceOverride=null) {
    if(!surface||opticalInstallations.has(surface)) return opticalSurfaces.get(surface);
    const backdropSource=sourceOverride||wallpaperSource;
    const isAppWindowSurface=!!surface.closest("#appWindowBackdrop");
    // Mark before inserting the canvas: the body observer also sees that insertion.
    // Failed WebGL setup must not trigger an endless retry/insertion loop.
    opticalInstallations.add(surface);
    const layer=document.createElement("canvas");
    layer.className="comet-optical-glass";
    layer.setAttribute("aria-hidden","true");
    surface.insertBefore(layer,surface.firstChild);
    const glGlass=layer.getContext("webgl2",{
      alpha:true,
      antialias:true,
      powerPreference:isAppWindowSurface?"high-performance":"low-power"
    });
    if(!glGlass) {
      console.warn("Desktop: WebGL 2 unavailable for optical glass; using translucent fallback.");
      return null;
    }
    const vertexShader=compileGlassShader(glGlass,glGlass.VERTEX_SHADER,glassVertexSource);
    const fragmentShader=compileGlassShader(glGlass,glGlass.FRAGMENT_SHADER,glassFragmentSource);
    if(!vertexShader||!fragmentShader) return null;
    const programGlass=glGlass.createProgram();
    glGlass.attachShader(programGlass,vertexShader);
    glGlass.attachShader(programGlass,fragmentShader);
    glGlass.linkProgram(programGlass);
    if(!glGlass.getProgramParameter(programGlass,glGlass.LINK_STATUS)) {
      console.error("Desktop optical glass program error:",glGlass.getProgramInfoLog(programGlass));
      return null;
    }

    const snapshotCanvas=document.createElement("canvas");
    const snapshotContext=snapshotCanvas.getContext("2d");
    const texture=glGlass.createTexture();
    glGlass.bindTexture(glGlass.TEXTURE_2D,texture);
    glGlass.texParameteri(glGlass.TEXTURE_2D,glGlass.TEXTURE_MIN_FILTER,glGlass.LINEAR);
    glGlass.texParameteri(glGlass.TEXTURE_2D,glGlass.TEXTURE_MAG_FILTER,glGlass.LINEAR);
    glGlass.texParameteri(glGlass.TEXTURE_2D,glGlass.TEXTURE_WRAP_S,glGlass.CLAMP_TO_EDGE);
    glGlass.texParameteri(glGlass.TEXTURE_2D,glGlass.TEXTURE_WRAP_T,glGlass.CLAMP_TO_EDGE);
    glGlass.pixelStorei(glGlass.UNPACK_FLIP_Y_WEBGL,true);
    glGlass.enable(glGlass.BLEND);
    if(isAppWindowSurface) {
      glGlass.blendFuncSeparate(glGlass.SRC_ALPHA,glGlass.ONE_MINUS_SRC_ALPHA,glGlass.ONE,glGlass.ONE_MINUS_SRC_ALPHA);
    } else {
      glGlass.blendFunc(glGlass.SRC_ALPHA,glGlass.ONE_MINUS_SRC_ALPHA);
    }
    const locations={
      backdrop:glGlass.getUniformLocation(programGlass,"backdrop"),
      resolution:glGlass.getUniformLocation(programGlass,"resolution"),
      origin:glGlass.getUniformLocation(programGlass,"origin"),
      viewport:glGlass.getUniformLocation(programGlass,"viewport"),
      cornerRadius:glGlass.getUniformLocation(programGlass,"cornerRadius"),
      glassPower:glGlass.getUniformLocation(programGlass,"glassPower"),
      windowGlass:glGlass.getUniformLocation(programGlass,"windowGlass"),
      time:glGlass.getUniformLocation(programGlass,"time")
    };
    let uploadedBackdropWidth = 0, uploadedBackdropHeight = 0;
    const uploadBackdrop = () => {
      if(!backdropSource||!backdropSource.width||!backdropSource.height) return false;
      const sourceWidth=backdropSource.width, sourceHeight=backdropSource.height;
      if(snapshotCanvas.width!==sourceWidth||snapshotCanvas.height!==sourceHeight) { snapshotCanvas.width=sourceWidth; snapshotCanvas.height=sourceHeight; }
      snapshotContext.drawImage(backdropSource,0,0,sourceWidth,sourceHeight);
      glGlass.bindTexture(glGlass.TEXTURE_2D,texture);
      glGlass.texImage2D(glGlass.TEXTURE_2D,0,glGlass.RGBA,glGlass.RGBA,glGlass.UNSIGNED_BYTE,snapshotCanvas);
      uploadedBackdropWidth=sourceWidth; uploadedBackdropHeight=sourceHeight;
      return true;
    };
    const draw=(frameTime=performance.now())=>{
      if(!backdropSource||!backdropSource.width||!backdropSource.height) return;
      const rect=surface.getBoundingClientRect();
      const layoutWidth=surface.offsetWidth, layoutHeight=surface.offsetHeight;
      if(layoutWidth<2||layoutHeight<2) return;
      if(sourceOverride||uploadedBackdropWidth!==backdropSource.width||uploadedBackdropHeight!==backdropSource.height) { if(!uploadBackdrop()) return; }
      // Render at the window's full layout size, not its temporarily scaled animation size.
      // Keep one fixed pixel density during opening, dragging, and resting.
      const dragging=isAppWindowSurface&&!!surface.querySelector(".app-window-header.is-dragging");
      const deviceScale=window.devicePixelRatio||1;
      const mobileRender=isMobileViewport();
      const dpr=Math.min(deviceScale,mobileRender?1.0:(dragging?1.1:1.75));
      const width=Math.max(1,Math.round(layoutWidth*dpr)), height=Math.max(1,Math.round(layoutHeight*dpr));
      if(layer.width!==width||layer.height!==height) { layer.width=width; layer.height=height; }
      glGlass.viewport(0,0,width,height);
      glGlass.clearColor(0,0,0,0); glGlass.clear(glGlass.COLOR_BUFFER_BIT);
      glGlass.useProgram(programGlass); glGlass.activeTexture(glGlass.TEXTURE0); glGlass.bindTexture(glGlass.TEXTURE_2D,texture);
      glGlass.uniform1i(locations.backdrop,0);
      glGlass.uniform2f(locations.resolution,width,height);
      glGlass.uniform2f(locations.origin,rect.left*dpr,rect.top*dpr);
      glGlass.uniform2f(locations.viewport,backdropSource.width,backdropSource.height);
      const cssRadius=Number.parseFloat(getComputedStyle(surface).borderTopLeftRadius)||12;
      glGlass.uniform1f(locations.cornerRadius,Math.min(cssRadius*dpr,width*.48,height*.48));
      glGlass.uniform1f(locations.glassPower,glassPower);
      glGlass.uniform1f(locations.windowGlass,isAppWindowSurface?1:0);
      glGlass.uniform1f(locations.time,frameTime*.00022);
      glGlass.drawArrays(glGlass.TRIANGLES,0,3);
    };

    // Pre-upload the wallpaper and warm the shader on a 1px target before the window opens.
    if(uploadBackdrop()) {
      layer.width=1; layer.height=1; glGlass.viewport(0,0,1,1);
      glGlass.clearColor(0,0,0,0); glGlass.clear(glGlass.COLOR_BUFFER_BIT);
      glGlass.useProgram(programGlass); glGlass.activeTexture(glGlass.TEXTURE0); glGlass.bindTexture(glGlass.TEXTURE_2D,texture);
      glGlass.uniform1i(locations.backdrop,0); glGlass.uniform2f(locations.resolution,1,1);
      glGlass.uniform2f(locations.origin,0,0);
      glGlass.uniform2f(locations.viewport,backdropSource.width,backdropSource.height);
      glGlass.uniform1f(locations.cornerRadius,.02); glGlass.uniform1f(locations.glassPower,glassPower);
      glGlass.uniform1f(locations.windowGlass,isAppWindowSurface?1:0);
      glGlass.uniform1f(locations.time,0.0);
      glGlass.drawArrays(glGlass.TRIANGLES,0,3);
    }
    opticalSurfaces.set(surface,draw);
    let liquidAnimationFrame=0;
    let lastLiquidFrame=0;
    const syncLiquidAnimation=()=>{
      if(!isAppWindowSurface) return;
      const host=surface.closest("#appWindowBackdrop");
      const visible=!!host&&!host.hidden&&!document.hidden&&surface.getBoundingClientRect().width>1;
      if(visible&&!liquidAnimationFrame){
        const animate=now=>{
          const currentHost=surface.closest("#appWindowBackdrop");
          if(!currentHost||currentHost.hidden||document.hidden||surface.getBoundingClientRect().width<2){
            liquidAnimationFrame=0;
            return;
          }
          const dragging=!!surface.querySelector(".app-window-header.is-dragging");
          const mobileRender=isMobileViewport();
          const frameInterval=mobileRender?1000/18:(dragging?1000/60:1000/24);
          if(now-lastLiquidFrame>=frameInterval){
            draw(now);
            lastLiquidFrame=now;
          }
          liquidAnimationFrame=requestAnimationFrame(animate);
        };
        liquidAnimationFrame=requestAnimationFrame(animate);
      }else if(!visible&&liquidAnimationFrame){
        cancelAnimationFrame(liquidAnimationFrame);
        liquidAnimationFrame=0;
      }
    };

    const observer=new ResizeObserver(()=>requestAnimationFrame(()=>draw()));
    observer.observe(surface);
    const observedTarget=isAppWindowSurface?(surface.closest("#appWindowBackdrop")||watchTarget):watchTarget;
    const attrObserver=new MutationObserver(()=>requestAnimationFrame(()=>requestAnimationFrame(()=>{
      draw();
      syncLiquidAnimation();
    })));
    attrObserver.observe(observedTarget,{attributes:true,attributeFilter:["hidden","class"]});
    surface.addEventListener("animationend",()=>requestAnimationFrame(()=>draw()));
    window.addEventListener("resize",()=>requestAnimationFrame(()=>draw()));
    window.addEventListener("comet:wallpaper",()=>{uploadBackdrop();requestAnimationFrame(()=>draw());});
    document.addEventListener("visibilitychange",syncLiquidAnimation);
    requestAnimationFrame(()=>{draw();syncLiquidAnimation();});
    return draw;
  }


  // Build a live backdrop snapshot from the lock-screen wallpaper itself.
  // This keeps refraction aligned when the user chooses a custom lock wallpaper.
  const lockScreen=document.getElementById("lockScreen");
  const lockWallpaper=lockScreen?.querySelector(".lock-screen-wallpaper");
  const lockBackdropCanvas=document.createElement("canvas");
  const lockBackdropContext=lockBackdropCanvas.getContext("2d");
  const lockGlassSurfaces=[];
  let lockBackdropRequest=0;
  const paintLockBackdropFallback=()=>{
    if(!wallpaperSource||!wallpaperSource.width||!wallpaperSource.height) return;
    lockBackdropCanvas.width=wallpaperSource.width;
    lockBackdropCanvas.height=wallpaperSource.height;
    lockBackdropContext.drawImage(wallpaperSource,0,0);
  };
  const updateLockBackdrop=()=>{
    if(!lockWallpaper||!lockBackdropContext){paintLockBackdropFallback();return;}
    const request=++lockBackdropRequest;
    const backgroundImage=getComputedStyle(lockWallpaper).backgroundImage||"";
    const match=backgroundImage.match(/url\((?:"([^"]+)"|'([^']+)'|([^)]*))\)/);
    const imageUrl=match?(match[1]||match[2]||match[3]||"").trim():"";
    if(!imageUrl){paintLockBackdropFallback();}
    else{
      const image=new Image();
      image.onload=()=>{
        if(request!==lockBackdropRequest)return;
        const width=Math.max(1,wallpaperSource?.width||Math.round(innerWidth*(devicePixelRatio||1)));
        const height=Math.max(1,wallpaperSource?.height||Math.round(innerHeight*(devicePixelRatio||1)));
        lockBackdropCanvas.width=width;
        lockBackdropCanvas.height=height;
        lockBackdropContext.fillStyle=getComputedStyle(lockWallpaper).backgroundColor||"#071a35";
        lockBackdropContext.fillRect(0,0,width,height);
        const scale=Math.max(width/image.width,height/image.height);
        const drawWidth=image.width*scale,drawHeight=image.height*scale;
        lockBackdropContext.drawImage(image,(width-drawWidth)/2,(height-drawHeight)/2,drawWidth,drawHeight);
        lockGlassSurfaces.forEach(surface=>opticalSurfaces.get(surface)?.());
      };
      image.onerror=()=>{if(request===lockBackdropRequest)paintLockBackdropFallback();};
      image.src=imageUrl;
    }
    lockGlassSurfaces.forEach(surface=>opticalSurfaces.get(surface)?.());
  };
  paintLockBackdropFallback();

  // Use the shared optical Liquid Glass renderer on a small set of
  // lock-screen parent surfaces. One canvas per major surface keeps the
  // WebGL context count controlled; individual controls remain CSS glass.
  const lockGlassSelectors=[
    "#lockStatusBar .lock-status-toggle",
    "#lockNotifications .lock-notification",
    "#lockAccountButton",
    "#lockAccountMenuToggle",
    ".lock-screen-footer button"
  ];
  lockGlassSelectors.forEach(selector=>{
    document.querySelectorAll(selector).forEach(surface=>{
      surface.classList.add("comet-lock-glass");
      installOpticalGlass(surface,lockScreen||surface,lockBackdropCanvas);
      lockGlassSurfaces.push(surface);
    });
  });
  if(lockScreen&&lockWallpaper){
    const lockWallpaperObserver=new MutationObserver(updateLockBackdrop);
    lockWallpaperObserver.observe(lockScreen,{attributes:true,attributeFilter:["class"]});
    lockWallpaperObserver.observe(lockWallpaper,{attributes:true,attributeFilter:["style"]});
    window.addEventListener("resize",updateLockBackdrop);
  }

  const settingsBackdrop=document.getElementById("settingsBackdrop");
  const settingsSurface=settingsBackdrop?.querySelector(".settings-modal");
  if(controlPanel) installOpticalGlass(controlPanel);

  const dockSurface=document.querySelector(".dock");
  if(dockSurface) installOpticalGlass(dockSurface);
  const installDesktopIconGlass = () => {
    document.querySelectorAll(".desktop-icon .folder-icon, .desktop-icon .bin-icon, .desktop-icon .pinned-app-art").forEach(surface => installOpticalGlass(surface));
  };
  installDesktopIconGlass();
  const desktopIconGlassObserver = new MutationObserver(() => requestAnimationFrame(installDesktopIconGlass));
  desktopIconGlassObserver.observe(document.querySelector(".desktop-icons") || document.body, { childList: true, subtree: true });

  const installWindowMaterials=()=>{
    document.querySelectorAll(".app-window, .settings-modal, .comet-system-menu, .start-menu").forEach(surface=>{
      surface.classList.add("comet-liquid-window");
    });
  };
  const windowMaterialObserver=new MutationObserver(()=>requestAnimationFrame(installWindowMaterials));
  windowMaterialObserver.observe(document.body,{childList:true,subtree:true});
  installWindowMaterials();

  // The app window is a real optical-glass surface, not just a CSS-tinted panel.
  // Install the same WebGL lens renderer used by the other glass surfaces.
  const appWindowSurface=document.querySelector("#appWindowBackdrop .app-window");
  if(appWindowSurface) installOpticalGlass(appWindowSurface);

  window.addEventListener("comet:glass-power",event=>{
    const next=Number(event.detail);
    glassPower=Number.isFinite(next)?Math.max(0,Math.min(1,next)):glassPower;
    for(const draw of opticalSurfaces.values()) requestAnimationFrame(draw);
  });
  const glassStyle=document.createElement("style");
    glassStyle.textContent=`
      .start-menu { isolation:isolate; }
      /* Shared optical material for every app window and the Settings window. */
      #appWindowBackdrop .app-window,
      #settingsBackdrop .settings-modal {
        position:relative;
        isolation:isolate;
        overflow:hidden;
        background:
          radial-gradient(125% 90% at 12% -8%,rgba(255,255,255,.13),transparent 54%),
          linear-gradient(145deg,rgba(255,255,255,.075),transparent 48%,rgba(145,205,255,.035)),
          rgba(18,31,48,.22) !important;
        border:1px solid rgba(238,248,255,.34) !important;
        box-shadow:
          0 28px 76px rgba(0,0,0,.34),
          inset 0 1px 0 rgba(255,255,255,.48),
          inset 0 -1px 0 rgba(0,0,0,.17),
          inset 1px 0 0 rgba(255,255,255,.10) !important;
        -webkit-backdrop-filter:blur(3px) saturate(155%) contrast(1.05) !important;
        backdrop-filter:blur(3px) saturate(155%) contrast(1.05) !important;
      }
      #appWindowBackdrop .app-window > :not(canvas.comet-optical-glass),
      #settingsBackdrop .settings-modal > :not(canvas.comet-optical-glass) {
        position:relative;
        z-index:1;
      }
      /* The dock and lock-screen WebGL canvases are optical overlays, not content. */
      .dock { position:relative; isolation:isolate; }
      .lock-screen .liquid-surface { position:relative; isolation:isolate; }
      .lock-screen .liquid-surface > canvas.comet-optical-glass,
      .lock-screen .comet-lock-glass > canvas.comet-optical-glass {
        position:absolute !important; inset:0; z-index:0 !important;
        display:block; width:100%; height:100%; pointer-events:none;
      }
      .lock-screen .liquid-surface > :not(canvas.comet-optical-glass),
      .lock-screen .comet-lock-glass > :not(canvas.comet-optical-glass) {
        position:relative; z-index:1;
      }
      .lock-screen .comet-lock-glass { position:relative; isolation:isolate; overflow:hidden; }
      .dock > canvas.comet-optical-glass {
        position:absolute;
        inset:0;
        z-index:0;
        display:block;
        width:100%;
        height:100%;
        pointer-events:none;
      }
      .dock > :not(canvas.comet-optical-glass) {
        position:relative;
        z-index:1;
      }
      .start-menu > canvas.comet-optical-glass {
        position:absolute;inset:0;z-index:-1;width:100%;height:100%;display:block;pointer-events:none;
      }
      #controlCentre {
        isolation:isolate;
        overflow:hidden;
        background:
          linear-gradient(145deg,rgba(255,255,255,.055),rgba(255,255,255,.012) 48%,rgba(255,255,255,.035)),
          rgba(255,255,255,.035) !important;
        border:1px solid rgba(248,252,255,.42) !important;
        box-shadow:
          0 24px 56px rgba(0,0,0,.32),
          inset 0 1px 1px rgba(255,255,255,.58),
          inset 0 -1px 1px rgba(0,0,0,.16) !important;
        -webkit-backdrop-filter:blur(1px) saturate(1.12) !important;
        backdrop-filter:blur(1px) saturate(1.12) !important;
      }
      #controlCentre > canvas.comet-optical-glass,
      #appWindowBackdrop .app-window > canvas.comet-optical-glass,
      #settingsBackdrop .settings-modal > canvas.comet-optical-glass,
      .dock-app > canvas.comet-optical-glass,
      .desktop-icon .folder-icon > canvas.comet-optical-glass,
      .desktop-icon .bin-icon > canvas.comet-optical-glass {
        position:absolute;inset:0;z-index:0;width:100%;height:100%;display:block;pointer-events:none;
      }
      #controlCentre::before,
      #controlCentre::after {
        content:"";
        position:absolute;
        inset:0;
        border-radius:inherit;
        pointer-events:none;
      }
      #controlCentre::before {
        z-index:0;
        background:
          radial-gradient(125% 78% at 12% -2%,rgba(255,255,255,.11),transparent 55%),
          linear-gradient(112deg,rgba(255,255,255,.035),transparent 24% 72%,rgba(175,220,255,.03));
        opacity:.72;
        mix-blend-mode:screen;
      }
      #controlCentre::after {
        z-index:3;
        border:0;
        box-shadow:
          inset 0 1px 0 rgba(255,255,255,.30),
          inset 0 -1px 0 rgba(0,0,0,.18),
          inset 1px 0 0 rgba(255,255,255,.10),
          inset -1px 0 0 rgba(175,215,255,.08);
      }
      #controlCentre > * {position:relative;z-index:1}
      #controlCentre > canvas.comet-optical-glass,
      #appWindowBackdrop .app-window > canvas.comet-optical-glass,
      #settingsBackdrop .settings-modal > canvas.comet-optical-glass,
      .dock-app > canvas.comet-optical-glass,
      .desktop-icon .folder-icon > canvas.comet-optical-glass,
      .desktop-icon .bin-icon > canvas.comet-optical-glass {position:absolute;z-index:0}
      body.liquid-icons-off .dock-app > canvas.comet-optical-glass,
      body.liquid-icons-off .desktop-icon .folder-icon > canvas.comet-optical-glass,
      body.liquid-icons-off .desktop-icon .bin-icon > canvas.comet-optical-glass {display:none!important}
      #controlCentre .control-centre-heading strong {text-shadow:0 1px 8px rgba(0,0,0,.22)}
      #controlCentre .control-centre-heading span {color:rgba(245,249,255,.72)}
      #controlCentre .control-tile {
        position:relative;
        overflow:hidden;
        background:
          linear-gradient(145deg,rgba(255,255,255,.09),rgba(255,255,255,.018) 58%,rgba(0,0,0,.025)),
          rgba(255,255,255,.055) !important;
        border:1px solid rgba(250,253,255,.47) !important;
        box-shadow:
          0 5px 14px rgba(0,0,0,.17),
          inset 0 1px 1px rgba(255,255,255,.52),
          inset 0 -1px 1px rgba(0,0,0,.14) !important;
        -webkit-backdrop-filter:none;
        backdrop-filter:none;
        transition:transform .25s cubic-bezier(.22,1.2,.36,1),background .2s ease,border-color .2s ease;
      }
      #controlCentre .control-tile::before {
        content:"";
        position:absolute;
        inset:1px;
        border-radius:inherit;
        pointer-events:none;
        background:linear-gradient(155deg,rgba(255,255,255,.20),transparent 38% 78%,rgba(255,255,255,.07));
      }
      #controlCentre .control-tile > * {position:relative;z-index:1}
      #controlCentre .control-tile.active {
        background:
          radial-gradient(120% 90% at 15% 0%,rgba(255,255,255,.20),transparent 58%),
          linear-gradient(140deg,rgba(119,190,255,.20),rgba(70,139,205,.10) 56%,rgba(255,255,255,.07)),
          rgba(255,255,255,.04) !important;
        border-color:rgba(232,246,255,.62) !important;
        box-shadow:
          0 8px 19px rgba(0,0,0,.20),
          inset 0 1.5px 1px rgba(255,255,255,.90),
          inset 0 -2px 3px rgba(0,0,0,.22),
          0 0 14px rgba(125,193,255,.10) !important;
      }
      #controlCentre .control-tile:hover {transform:translateY(-1px) scale(1.012)}
      #controlCentre .control-slider {
        background:
          linear-gradient(145deg,rgba(255,255,255,.12),rgba(255,255,255,.025) 58%,rgba(0,0,0,.04)),
          rgba(18,31,48,.14) !important;
        border:1px solid rgba(246,251,255,.38);
        box-shadow:
          0 4px 11px rgba(0,0,0,.14),
          inset 0 1px 1px rgba(255,255,255,.70),
          inset 0 -1px 2px rgba(0,0,0,.20) !important;
        -webkit-backdrop-filter:none;
        backdrop-filter:none;
      }
      #controlCentre .control-slider input {accent-color:#e0f2ff}
      #controlCentre input[type="range"],
      #settingsBackdrop input[type="range"] {
        -webkit-appearance:none;
        appearance:none;
        width:100%;
        height:18px;
        margin:8px 0 0;
        border:0;
        border-radius:999px;
        background:linear-gradient(90deg,rgba(248,252,255,.96) var(--range-fill,50%),rgba(10,20,34,.62) var(--range-fill,50%));
        background-size:100% 6px;
        background-position:center;
        background-repeat:no-repeat;
        accent-color:#f1f8ff;
        cursor:pointer;
      }
      #controlCentre input[type="range"]::-webkit-slider-runnable-track,
      #settingsBackdrop input[type="range"]::-webkit-slider-runnable-track {
        height:6px;border:0;border-radius:999px;background:transparent;
      }
      #controlCentre input[type="range"]::-webkit-slider-thumb,
      #settingsBackdrop input[type="range"]::-webkit-slider-thumb {
        -webkit-appearance:none;
        width:16px;height:16px;margin-top:-5px;border:1px solid rgba(255,255,255,.8);border-radius:50%;
        background:linear-gradient(145deg,#fff,#dcecff);
        box-shadow:0 2px 7px rgba(0,0,0,.34),inset 0 1px 1px rgba(255,255,255,.95);
      }
      #controlCentre input[type="range"]::-moz-range-track,
      #settingsBackdrop input[type="range"]::-moz-range-track {height:6px;border:0;border-radius:999px;background:transparent}
      #controlCentre input[type="range"]::-moz-range-thumb,
      #settingsBackdrop input[type="range"]::-moz-range-thumb {
        width:14px;height:14px;border:1px solid rgba(255,255,255,.8);border-radius:50%;
        background:linear-gradient(145deg,#fff,#dcecff);box-shadow:0 2px 7px rgba(0,0,0,.34);
      }
      #controlCentre input[type="range"]:focus-visible,
      #settingsBackdrop input[type="range"]:focus-visible {outline:2px solid rgba(231,246,255,.95);outline-offset:4px}

      /* Keep the full-screen layer neutral: the window itself must sample the live desktop. */
      #appWindowBackdrop {
        background:rgba(4,10,22,.10) !important;
        -webkit-backdrop-filter:none !important;
        backdrop-filter:none !important;
      }
      #appWindowBackdrop .app-window {
        position:relative;
        isolation:isolate;
        overflow:hidden;
        width:min(620px,calc(100vw - 48px)) !important;
        height:min(520px,calc(100vh - 48px)) !important;
        max-height:calc(100vh - 48px) !important;
        color:#f4f8ff;
        background:
          radial-gradient(125% 75% at 12% -4%,rgba(255,255,255,.18),transparent 58%),
          linear-gradient(145deg,rgba(255,255,255,.095),rgba(255,255,255,.025) 52%,rgba(115,174,235,.07)),
          rgba(9,24,44,.36) !important;
        border:1px solid rgba(245,251,255,.38) !important;
        box-shadow:
          0 28px 78px rgba(0,0,0,.36),
          0 4px 16px rgba(0,0,0,.16),
          inset 0 1.3px 0 rgba(255,255,255,.74),
          inset 0 -1px 0 rgba(0,0,0,.20) !important;
        -webkit-backdrop-filter:blur(32px) saturate(190%) contrast(1.08) !important;
        backdrop-filter:blur(30px) saturate(185%) contrast(1.07) !important;
      }
      #appWindowBackdrop .app-window::before,
      #appWindowBackdrop .app-window::after {
        content:"";
        position:absolute;
        inset:0;
        border-radius:inherit;
        pointer-events:none;
      }
      #appWindowBackdrop .app-window::before {
        z-index:0;
        background:
          radial-gradient(130% 80% at 12% -4%,rgba(255,255,255,.24),transparent 55%),
          linear-gradient(112deg,rgba(255,255,255,.10),transparent 25% 72%,rgba(165,215,255,.07));
      }
      #appWindowBackdrop .app-window::after {
        z-index:2;
        box-shadow:inset 0 1px 0 rgba(255,255,255,.24),inset 0 -1px 0 rgba(0,0,0,.16);
      }
      #appWindowBackdrop .app-window > * {position:relative;z-index:1}
      #appWindowBackdrop .app-window-header {
        flex:0 0 54px;
        height:54px;
        background:linear-gradient(180deg,rgba(255,255,255,.065),rgba(255,255,255,.018)) !important;
        border-bottom:1px solid rgba(248,252,255,.22) !important;
      }
      #appWindowBackdrop .app-window-header h2 {font-size:13px;font-weight:650;text-shadow:0 1px 8px rgba(0,0,0,.22)}
      #appWindowBackdrop .app-window-content {
        background:transparent !important;
        scrollbar-color:rgba(225,240,255,.5) rgba(7,18,32,.22);
      }
      #appWindowBackdrop .app-window.is-maximized {
        width:100% !important;height:100% !important;max-height:none !important;
      }
      #appWindowBackdrop .notes-area,
      #appWindowBackdrop .browser-form input {
        color:#f7fbff;
        background:rgba(8,20,36,.28) !important;
        border:1px solid rgba(241,248,255,.24) !important;
        box-shadow:inset 0 1px 2px rgba(0,0,0,.20),inset 0 1px 0 rgba(255,255,255,.12);
        -webkit-backdrop-filter:blur(12px) saturate(150%);
        backdrop-filter:blur(12px) saturate(150%);
      }
      #appWindowBackdrop .browser-form button,
      #appWindowBackdrop input[type="file"]::file-selector-button {
        padding:9px 14px;
        border:1px solid rgba(246,251,255,.38);
        border-radius:999px;
        color:#f7fbff;
        background:linear-gradient(145deg,rgba(255,255,255,.24),rgba(255,255,255,.08)),rgba(28,64,104,.42);
        box-shadow:0 5px 14px rgba(0,0,0,.17),inset 0 1px 0 rgba(255,255,255,.42);
        cursor:pointer;
      }
      #appWindowBackdrop input[type="file"]::file-selector-button {margin-right:10px}
      #appWindowBackdrop audio {color-scheme:dark;accent-color:#e0f2ff}
      #settingsBackdrop {
        background:rgba(4,10,22,.28) !important;
        -webkit-backdrop-filter:none !important;
        backdrop-filter:none !important;
      }
      #settingsBackdrop .settings-modal {
        position:relative;
        isolation:isolate;
        overflow:hidden;
        color:#f5f9ff;
        background:linear-gradient(145deg,rgba(255,255,255,.13),rgba(255,255,255,.035) 55%,rgba(120,180,235,.07)),rgba(12,28,48,.20) !important;
        border:1px solid rgba(245,251,255,.42) !important;
        box-shadow:0 28px 72px rgba(0,0,0,.34),inset 0 1px 0 rgba(255,255,255,.72),inset 0 -1px 0 rgba(0,0,0,.18) !important;
        -webkit-backdrop-filter:blur(28px) saturate(190%) contrast(1.06) !important;
        backdrop-filter:blur(28px) saturate(190%) contrast(1.06) !important;
      }
      #settingsBackdrop .settings-modal::before {
        content:"";
        position:absolute;inset:0;z-index:0;border-radius:inherit;pointer-events:none;
        background:radial-gradient(125% 75% at 12% -4%,rgba(255,255,255,.22),transparent 58%),linear-gradient(110deg,rgba(255,255,255,.08),transparent 40% 75%,rgba(165,215,255,.06));
      }
      #settingsBackdrop .settings-modal > * {position:relative;z-index:1}
      #settingsBackdrop .settings-modal > canvas.comet-optical-glass {position:absolute;inset:0;z-index:0;width:100%;height:100%;display:block;pointer-events:none}
      .dock > canvas.comet-optical-glass {position:absolute;inset:0;z-index:0;width:100%;height:100%;display:block;pointer-events:none}
      .start-menu > canvas.comet-optical-glass {position:absolute;inset:0;z-index:0;width:100%;height:100%;display:block;pointer-events:none}
      .start-menu {isolation:isolate;overflow:hidden}
      .start-menu::after {content:"";position:absolute;inset:0;z-index:2;border-radius:inherit;pointer-events:none;box-shadow:inset 0 1px 0 rgba(255,255,255,.34),inset 0 -1px 0 rgba(0,0,0,.18),inset 1px 0 0 rgba(255,255,255,.10),inset -1px 0 0 rgba(175,215,255,.08)}
      .start-menu > * {position:relative;z-index:1}

      /* Optical Liquid Glass for every real window surface.
         The SVG filter bends the live browser backdrop; the CSS material is a fallback. */
      .comet-liquid-window {
        position:relative !important;
        isolation:isolate !important;
        overflow:hidden !important;
        background:
          radial-gradient(115% 82% at 12% -5%,rgba(255,255,255,.105),transparent 54%),
          linear-gradient(145deg,rgba(255,255,255,.055),transparent 45%,rgba(150,205,255,.025)),
          rgba(220,238,255,.035) !important;
        border:1px solid rgba(245,251,255,.38) !important;
        box-shadow:
          0 26px 76px rgba(0,0,0,.32),
          inset 0 1.2px 0 rgba(255,255,255,.62),
          inset 0 -1px 0 rgba(0,0,0,.18),
          inset 1px 0 0 rgba(255,255,255,.13),
          inset -1px 0 0 rgba(175,220,255,.10) !important;
        -webkit-backdrop-filter:blur(3px) saturate(165%) contrast(1.045) !important;
        backdrop-filter:blur(3px) saturate(165%) contrast(1.045) !important;
        -webkit-backdrop-filter:url(#cometWindowLens) blur(1.2px) saturate(165%) contrast(1.045) !important;
        backdrop-filter:url(#cometWindowLens) blur(1.2px) saturate(165%) contrast(1.045) !important;
      }
      .comet-liquid-window::before,
      .comet-liquid-window::after {
        content:"";
        position:absolute;
        inset:0;
        border-radius:inherit;
        pointer-events:none;
      }
      .comet-liquid-window::before {
        z-index:0;
        background:
          linear-gradient(112deg,rgba(255,255,255,.16),transparent 19% 70%,rgba(175,220,255,.055)),
          radial-gradient(120% 72% at 10% -8%,rgba(255,255,255,.10),transparent 58%);
        opacity:.72;
      }
      .comet-liquid-window::after {
        z-index:2;
        box-shadow:
          inset 0 1.4px 0 rgba(255,255,255,.36),
          inset 0 -1px 0 rgba(0,0,0,.19),
          inset 1px 0 0 rgba(255,255,255,.12),
          inset -1px 0 0 rgba(160,210,255,.10);
      }
      .comet-liquid-window > * {position:relative;z-index:1}
      .comet-liquid-window > canvas.comet-optical-glass {
        position:absolute !important;
        inset:0 !important;
        z-index:0 !important;
        display:block !important;
        width:100% !important;
        height:100% !important;
        pointer-events:none !important;
      }
      #appWindowBackdrop .app-window-header {
        background:linear-gradient(180deg,rgba(255,255,255,.085),rgba(255,255,255,.018)) !important;
        border-bottom:1px solid rgba(248,252,255,.19) !important;
      }
      #appWindowBackdrop .app-window-content {background:transparent !important}
      #appWindowBackdrop .app-window::before {z-index:0}
      #appWindowBackdrop .app-window::after {z-index:2}
      #settingsBackdrop .settings-modal::before {z-index:0}
      #settingsBackdrop .settings-modal::after {
        content:"";
        position:absolute;inset:0;z-index:2;border-radius:inherit;pointer-events:none;
        box-shadow:inset 0 1.4px 0 rgba(255,255,255,.36),inset 0 -1px 0 rgba(0,0,0,.19),inset 1px 0 0 rgba(255,255,255,.12),inset -1px 0 0 rgba(160,210,255,.10);
      }

      @media (max-width:620px) {
        #appWindowBackdrop {padding:12px}
        #appWindowBackdrop .app-window {width:calc(100vw - 24px) !important;height:calc(100vh - 24px) !important;max-height:calc(100vh - 24px) !important}
        #appWindowBackdrop .app-window-content {padding:16px}
        #appWindowBackdrop .app-window.is-maximized {width:100% !important;height:100% !important}
      }
    `;

    /* App windows: clear optical glass, not a frosted blur.
       Keep the live desktop visible and build the lens from a thin body,
       a bright upper rim, and a darker lower/side bevel. */
    glassStyle.textContent += `
      #appWindowBackdrop .app-window {
        background:
          radial-gradient(120% 85% at 12% -8%,rgba(255,255,255,.16),transparent 52%),
          linear-gradient(145deg,rgba(255,255,255,.075),transparent 38% 72%,rgba(150,205,255,.045)),
          rgba(12,25,42,.30) !important;
        border:1px solid rgba(246,252,255,.52) !important;
        box-shadow:
          0 28px 78px rgba(0,0,0,.32),
          0 0 0 1px rgba(255,255,255,.08),
          inset 0 1.5px 0 rgba(255,255,255,.82),
          inset 0 -1.5px 0 rgba(5,14,25,.28),
          inset 1.5px 0 0 rgba(255,255,255,.22),
          inset -1.5px 0 0 rgba(145,195,235,.16) !important;
        -webkit-backdrop-filter:blur(12px) saturate(190%) contrast(1.10) !important;
        backdrop-filter:blur(12px) saturate(190%) contrast(1.10) !important;
      }
      #appWindowBackdrop .app-window-header {
        background:linear-gradient(180deg,rgba(255,255,255,.105),rgba(255,255,255,.025)) !important;
        border-bottom:1px solid rgba(248,252,255,.24) !important;
        box-shadow:inset 0 1px 0 rgba(255,255,255,.18);
      }
      #appWindowBackdrop .app-window-content {background:transparent !important}
    `;

    document.head.appendChild(glassStyle);

    // Build a neutral-centre, edge-weighted displacement map. The centre stays
    // optically clear while the perimeter bends the live backdrop like a lens.
    const lensMapCanvas=document.createElement("canvas");
    lensMapCanvas.width=512;
    lensMapCanvas.height=512;
    const lensMapContext=lensMapCanvas.getContext("2d");
    const lensPixels=lensMapContext.createImageData(512,512);
    for(let y=0;y<512;y++){
      for(let x=0;x<512;x++){
        const nx=(x-255.5)/255.5, ny=(y-255.5)/255.5;
        const radius=Math.min(1,Math.hypot(nx,ny));
        const t=Math.max(0,Math.min(1,(radius-.58)/.42));
        const edge=t*t*(3-2*t);
        const index=(y*512+x)*4;
        lensPixels.data[index]=Math.max(0,Math.min(255,128+nx*edge*74));
        lensPixels.data[index+1]=Math.max(0,Math.min(255,128+ny*edge*74));
        lensPixels.data[index+2]=128;
        lensPixels.data[index+3]=255;
      }
    }
    lensMapContext.putImageData(lensPixels,0,0);
    const lensMapUrl=lensMapCanvas.toDataURL("image/png");
    const lensSvg=document.createElementNS("http://www.w3.org/2000/svg","svg");
    lensSvg.setAttribute("aria-hidden","true");
    lensSvg.setAttribute("width","0");
    lensSvg.setAttribute("height","0");
    lensSvg.style.cssText="position:absolute;width:0;height:0;overflow:hidden";
    lensSvg.innerHTML=`<filter id="cometWindowLens" x="-8%" y="-8%" width="116%" height="116%" color-interpolation-filters="sRGB">
      <feImage href="${lensMapUrl}" x="0" y="0" width="100%" height="100%" preserveAspectRatio="none" result="edgeMap"/>
      <feDisplacementMap in="SourceGraphic" in2="edgeMap" scale="38" xChannelSelector="R" yChannelSelector="G" result="bentGlass"/>
      <feGaussianBlur in="bentGlass" stdDeviation=".18" result="softLens"/>
      <feColorMatrix in="softLens" type="saturate" values="1.18"/>
    </filter>`;
    document.body.appendChild(lensSvg);

    // The previous window styling replaced the lens filter with a 12px blur,
    // while another rule hid the optical canvas. Re-apply the real lens after
    // the SVG filter exists, and keep the contents above the WebGL edge layer.
    glassStyle.textContent += `
      #appWindowBackdrop .app-window.comet-liquid-window {
        background:
          radial-gradient(120% 82% at 12% -8%,rgba(255,255,255,.12),transparent 54%),
          linear-gradient(145deg,rgba(255,255,255,.035),transparent 38% 72%,rgba(150,205,255,.025)),
          rgba(12,25,42,.12) !important;
        -webkit-backdrop-filter:blur(.65px) saturate(190%) contrast(1.12) !important;
        backdrop-filter:blur(.65px) saturate(190%) contrast(1.12) !important;
        -webkit-backdrop-filter:url(#cometWindowLens) blur(4px) saturate(190%) contrast(1.12) !important;
        backdrop-filter:url(#cometWindowLens) blur(4px) saturate(190%) contrast(1.12) !important;
      }
      #appWindowBackdrop .app-window > canvas.comet-optical-glass {
        position:absolute !important;
        inset:0 !important;
        z-index:0 !important;
        display:block !important;
        width:100% !important;
        height:100% !important;
        border-radius:inherit !important;
        pointer-events:none !important;
      }
      #appWindowBackdrop .app-window > :not(canvas.comet-optical-glass) {
        position:relative !important;
        z-index:1 !important;
      }
      #appWindowBackdrop .app-window::before {z-index:0}
      #appWindowBackdrop .app-window::after {z-index:2}
    `;


    // Neutral silver Liquid Glass for app windows: translucent, softly frosted,
    // with moving specular reflections instead of a blue body tint.
    glassStyle.textContent += `
      #appWindowBackdrop .app-window.comet-liquid-window {
        background:
          radial-gradient(130% 150% at 8% 0%,rgba(255,255,255,.25),transparent 48%),
          radial-gradient(110% 130% at 100% 100%,rgba(255,255,255,.055),transparent 58%),
          linear-gradient(155deg,rgba(255,255,255,.14),rgba(255,255,255,.045) 55%,rgba(235,239,245,.075)),
          rgba(226,230,236,.12) !important;
        border:1px solid rgba(248,250,253,.42) !important;
        box-shadow:
          0 24px 66px rgba(0,0,0,.32),
          inset 0 1.2px 0 rgba(255,255,255,.52),
          inset 0 -1px 0 rgba(0,0,0,.14),
          inset 1px 0 0 rgba(255,255,255,.12),
          inset -1px 0 0 rgba(255,255,255,.12) !important;
        -webkit-backdrop-filter:blur(32px) saturate(190%) contrast(1.08) !important;
        backdrop-filter:blur(32px) saturate(190%) contrast(1.08) !important;
      }
      /* Keep the glass visibly frosted while moving, but reduce expensive live
         backdrop sampling until the pointer is released. */
      #appWindowBackdrop .app-window:has(.app-window-header.is-dragging) {
        -webkit-backdrop-filter:blur(18px) saturate(180%) contrast(1.08) !important;
        backdrop-filter:blur(18px) saturate(180%) contrast(1.08) !important;
      }
      #appWindowBackdrop .app-window::before {
        z-index:0;
        background:
          linear-gradient(112deg,rgba(255,255,255,.24),transparent 19% 70%,rgba(255,255,255,.075)),
          radial-gradient(125% 82% at 10% -8%,rgba(255,255,255,.18),transparent 58%);
        opacity:.88;
      }
      #appWindowBackdrop .app-window::after {
        z-index:2;
        box-shadow:
          inset 0 1.4px 0 rgba(255,255,255,.42),
          inset 0 -1px 0 rgba(0,0,0,.16),
          inset 1px 0 0 rgba(255,255,255,.13),
          inset -1px 0 0 rgba(255,255,255,.14);
      }
      #appWindowBackdrop .app-window-header {
        background:linear-gradient(180deg,rgba(255,255,255,.13),rgba(255,255,255,.035)) !important;
        border-bottom:1px solid rgba(248,252,255,.22) !important;
        box-shadow:inset 0 1px 0 rgba(255,255,255,.24);
      }
      #appWindowBackdrop .app-window-content {
        background:linear-gradient(145deg,rgba(255,255,255,.035),transparent 55%,rgba(130,190,245,.035)) !important;
      }
    `;

    const syncRangeFill=input=>{
      const min=Number(input.min||0),max=Number(input.max||100),value=Number(input.value||min);
      const fill=max>min?Math.max(0,Math.min(100,(value-min)/(max-min)*100)):0;
      input.style.setProperty("--range-fill",fill+"%");
    };
    controlPanel.querySelectorAll('input[type="range"]').forEach(input=>{
      syncRangeFill(input);
      input.addEventListener("input",()=>syncRangeFill(input));
    });
    document.querySelectorAll('#settingsBackdrop input[type="range"]').forEach(input=>{
      syncRangeFill(input);
      input.addEventListener("input",()=>syncRangeFill(input));
    });

  function resizeAndDraw() {
    const dpr = Math.min(window.devicePixelRatio || 1, isMobileViewport() ? 1.15 : 1.75);
    const width = Math.round(innerWidth * dpr);
    const height = Math.round(innerHeight * dpr);
    if (canvas.width !== width || canvas.height !== height) {
      canvas.width = width;
      canvas.height = height;
      gl.viewport(0, 0, width, height);
    }
    gl.useProgram(program);
    gl.activeTexture(gl.TEXTURE0);
    gl.bindTexture(gl.TEXTURE_2D, wallpaperPhotoTexture);
    gl.uniform1i(uniforms.wallpaperPhoto, 0);
    gl.uniform1i(uniforms.photoEnabled, wallpaperPhotoEnabled);
    gl.uniform2f(uniforms.photoResolution, wallpaperPhotoWidth, wallpaperPhotoHeight);
    gl.uniform2f(uniforms.resolution, canvas.width, canvas.height);
    gl.uniform1i(uniforms.midnight, midnight);
    gl.drawArrays(gl.TRIANGLES, 0, 3);
  }

  window.addEventListener("resize", resizeAndDraw);
  window.addEventListener("comet:wallpaper", event => {
    midnight = event.detail === "midnight" ? 1 : 0;
    resizeAndDraw();
  });

  resizeAndDraw();
})();

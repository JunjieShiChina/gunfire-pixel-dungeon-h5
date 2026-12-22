import {renderer} from "./renderer.js";

const canvas = document.querySelector("canvas");
const status = document.querySelector("section");
const retry = document.querySelector("button");
retry.onclick = () => location.reload();
let session, stopped = false;
const events = [], keys = new Set(), pointers = new Map();
const emit = (type,x=0,y=0,id=0,button=0) => events.push(type,x,y,id,button);

function closeSession() {
    if (session) navigator.sendBeacon("/stop/"+session, "");
    session = null;
}
function stop(message) {
    stopped = true;
    closeSession();
    status.querySelector("p").textContent = message;
    status.hidden = retry.hidden = false;
    audio.pause();
}

const audio = (() => {
    let context, track, trackId, playing = false;
    const clips = new Map();
    function enable() {
        context ??= new AudioContext();
        if (context.state === "suspended") context.resume();
        if (playing && track.paused) track.play().catch(console.warn);
    }
    window.addEventListener("pointerdown", enable);
    window.addEventListener("keydown", enable);
    return {
        async effect(file, volume, pitch, pan) {
            if (!context || !volume) return;
            try {
                if (!clips.has(file)) clips.set(file, fetch("/"+file)
                    .then(r => r.arrayBuffer()).then(b => context.decodeAudioData(b)));
                const src = context.createBufferSource();
                src.buffer = await clips.get(file);
                src.playbackRate.value = pitch;
                const gain = context.createGain(), stereo = context.createStereoPanner();
                gain.gain.value = volume;
                stereo.pan.value = pan;
                src.connect(gain).connect(stereo).connect(context.destination);
                src.start();
            } catch (error) { console.warn(file,error); }
        },
        music(id, file, play, volume, loop) {
            if (trackId !== id) {
                track?.pause();
                trackId = id;
                track = new Audio("/"+file);
                track.onended = () => emit(9,id);
            }
            track.volume = Math.max(0, Math.min(1,volume));
            track.loop = loop;
            playing = play;
            if (!play) track.pause();
            else if (context && track.paused) track.play().catch(console.warn);
        },
        pause() { playing = false; track?.pause(); }
    };
})();

const codes = {
    ArrowUp:19, ArrowDown:20, ArrowLeft:21, ArrowRight:22, Enter:66, Escape:111,
    Backspace:67, Delete:112, Space:62, Tab:61, ShiftLeft:59, ShiftRight:60,
    ControlLeft:129, ControlRight:130, AltLeft:57, AltRight:58, Minus:69, Equal:70,
    Comma:55, Period:56, Slash:76, BracketLeft:71, BracketRight:72, Backslash:73,
    Semicolon:74, Quote:75, Backquote:68, PageUp:92, PageDown:93, Home:3, End:123,
    NumpadAdd:157, NumpadSubtract:156, NumpadEnter:160
};
for (let k=0;k<26;k++) codes["Key"+String.fromCharCode(65+k)] = 29+k;
for (let k=0;k<10;k++) {
    codes["Digit"+k] = 7+k;
    codes["Numpad"+k] = 144+k;
}
for (let k=1;k<=10;k++) codes["F"+k] = 130+k;
window.addEventListener("keydown", e => {
    const code = codes[e.code];
    if (e.metaKey || e.ctrlKey && ["KeyR","KeyL","KeyW","KeyT"].includes(e.code)) return;
    if (code) {
        e.preventDefault();
        if (!keys.has(code)) emit(6,code);
        keys.add(code);
    }
    if (e.key.length === 1) emit(8,e.key.charCodeAt(0));
    if (e.key === "Backspace") emit(8,8);
    if (e.key === "Enter") emit(8,13);
});
window.addEventListener("keyup", e => {
    const code = codes[e.code];
    if (keys.delete(code)) emit(7,code);
});
canvas.oncontextmenu = e => e.preventDefault();
canvas.onwheel = e => {
    e.preventDefault();
    emit(5, Math.sign(e.deltaX), Math.sign(e.deltaY));
};
function pointer(e, kind) {
    const rect = canvas.getBoundingClientRect();
    const x = Math.round((e.clientX - rect.left)*canvas.width/rect.width);
    const y = Math.round((e.clientY - rect.top)*canvas.height/rect.height);
    if (kind === 1) {
        canvas.focus();
        canvas.setPointerCapture(e.pointerId);
        pointers.set(e.pointerId, [e.button === 1 ? 2 : e.button === 2 ? 1 : e.button, x, y]);
    }
    const point = pointers.get(e.pointerId);
    if (!point) {
        if (kind === 2 && e.pointerType === "mouse") emit(0,x,y);
        return;
    }
    point[1] = x; point[2] = y;
    emit(kind,x,y,e.pointerId,point[0]);
    if (kind >= 3) pointers.delete(e.pointerId);
}
canvas.onpointerdown = e => pointer(e,1);
canvas.onpointermove = e => pointer(e,2);
canvas.onpointerup = e => pointer(e,3);
canvas.onpointercancel = e => pointer(e,4);
window.addEventListener("blur", () => {
    for (const k of keys) emit(7,k);
    for (const [id,[b,x,y]] of pointers) emit(4,x,y,id,b);
    pointers.clear();
    keys.clear();
    emit(10);
});
window.addEventListener("pagehide", closeSession);
window.addEventListener("pageshow", e => { if (e.persisted) location.reload(); });
canvas.addEventListener("webglcontextlost", () => stop("图形上下文已丢失，请重新进入。"));

// Keep aspect ratio, including during resizes. Bound internal resolution for
// high-DPI displays and provide enough logical pixels for the game's menus.
function size() {
    const ratio = Math.min(2.2,Math.max(0.46,innerWidth/Math.max(1,innerHeight)));
    const h = Math.max(1,Math.min(innerHeight, innerWidth/ratio)), w = h*ratio;
    canvas.style.width = w+"px";
    canvas.style.height = h+"px";
    const limit = w < h ? 680/w : 1920/w;
    const scale = Math.min(limit, Math.max(640/Math.min(w,h),devicePixelRatio));
    return [Math.round(w*scale),Math.round(h*scale)];
}

async function start() {
    const params = new URLSearchParams(location.search);
    const gl = canvas.getContext("webgl", {alpha:false, antialias:false, depth:false});
    // The equipment atlas is 512 x 2400. Fall back before uploading on 2K-only GPUs.
    const classic = params.get("art") === "classic" || (gl && gl.getParameter(gl.MAX_TEXTURE_SIZE) < 2400);
    if (!classic) canvas.style.cursor = 'url("/cursor.png") 0 0, auto';
    const lighting = !classic && params.get("light") !== "off";
    const motion = params.get("motion") !== "off" && !matchMedia("(prefers-reduced-motion: reduce)").matches;
    const draw = renderer(canvas,audio,() => stop("已退出游戏。"), lighting, motion);
    const route = classic ? "/start/classic" : lighting ? "/start" : "/start/unlit";
    const response = await fetch(route,{method:"POST"});
    if (!response.ok) throw new Error("无法启动本地引擎。");
    session = await response.text();
    let frames = 0;
    async function tick() {
        if (stopped) return;
        try {
            const [w,h] = size();
            const batch = [w,h,...events.splice(0, 15000)];
            const input = new DataView(new ArrayBuffer(batch.length*4));
            batch.forEach((value,n) => input.setInt32(n*4,value));
            const r = await fetch("/frame/"+session,{method:"POST",body:input});
            if (r.status === 409) throw new Error("游戏已在另一个页面打开。");
            if (!r.ok) throw new Error("引擎已停止，请查看本地服务日志。");
            const frame = await r.arrayBuffer();
            draw(frame,w,h);
            if (++frames === 2) status.hidden = true;
            requestAnimationFrame(tick);
        } catch (error) {
            console.error(error);
            stop(error.message);
        }
    }
    requestAnimationFrame(tick);
}
start().catch(error => stop(error.message));

(() => {
    "use strict";
    const canvas = document.getElementById("canvas");
    const preset = new URLSearchParams(location.search).get("quality");
    window.androidTap = /Android/i.test(navigator.userAgent) && (typeof window.tap === "object" || /(^|\.)ma-h5-[^.]+\.tapimg\.com$/.test(location.hostname));
    const touch = window.androidTap || matchMedia('(pointer: coarse)').matches;
    window.touchViewport = touch;
    window.lowQuality = recoveryMode || preset === "low" || (preset !== "hd" && navigator.deviceMemory <= 2);
    const safe = document.createElement("div");
    safe.style.cssText = "position:fixed;visibility:hidden;pointer-events:none;padding:env(safe-area-inset-top,0px) env(safe-area-inset-right,0px) env(safe-area-inset-bottom,0px) env(safe-area-inset-left,0px)";
    document.body.appendChild(safe);
    function resize() {
        const css = getComputedStyle(safe);
        const pad = side => Math.ceil(parseFloat(css["padding" + side]) || 0);
        let top = pad("Top");
        const left = pad("Left"), right = pad("Right");
        const bottomPad = Math.max(pad("Bottom"), touch ? 8 : 0);
        if (window.androidTap || typeof window.tap?.login === "function") {
            let bottom = 0;
            if (!window.androidTap) try { bottom = Number(window.tap.getMenuButtonBoundingClientRect?.()?.bottom); } catch (_) {}
            top = Math.max(top, bottom > 0 && bottom < innerHeight/3 ? Math.ceil(bottom)+6 : Math.max(68, top + 44));
        }
        const w = Math.max(1, innerWidth - left - right);
        const h = Math.max(1, innerHeight - top - bottomPad);
        // Keep six quick slots accessible across phones without clipping dialogs.
        // WebInput converts client coordinates using the actual canvas size.
        const portrait = w <= h;
        const scale = touch && Math.min(w,h) < 540 ?
            (portrait ? Math.max(360/w,450/h) : Math.max(320/h,480/w)) : 1;
        window.gameViewport = {
            width: Math.round(w * scale),
            height: Math.round(h * scale)
        };
        canvas.style.setProperty("width", w+"px", "important");
        canvas.style.setProperty("height", h+"px", "important");
        overlay.style.inset = [top,right,bottomPad,left].map(px=>px+'px').join(' ');
        canvas.style.setProperty("left", left+"px", "important");
        canvas.style.setProperty("top", top+"px", "important");
        canvas.style.setProperty("position", "absolute", "important");
    }
    resize();
    window.addEventListener("load", resize, true);
    window.addEventListener("resize", resize, true);
    let hostHidden = false;
    function visibility() {
        window.gameHidden = hostHidden || document.hidden;
        watchBoot();
        if (window.Howler) window.Howler.mute(window.gameHidden);
    }
    document.addEventListener("visibilitychange", visibility);
    if (typeof window.tap?.onHide === "function" && typeof window.tap?.onShow === "function") {
        window.tap.onHide(() => { hostHidden = true; visibility(); });
        window.tap.onShow(() => { hostHidden = false; resize(); visibility(); });
    }
    canvas.addEventListener("webglcontextlost", e => {
        e.preventDefault();
        document.body.appendChild(overlay);
        fail("\u56fe\u5f62\u4e0a\u4e0b\u6587\u4e22\u5931\uff0c\u8bf7\u91cd\u65b0\u52a0\u8f7d\u3002");
    });
})();



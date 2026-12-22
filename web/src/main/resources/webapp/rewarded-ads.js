(() => {
    "use strict";
    const adUnitId = document.currentScript.dataset.adUnitId.trim();
    // No ID means no host access, ad requests, listeners or timers.
    if (!adUnitId) return;

    let pending = null;
    let quarantined = false;
    let instance;
    let initialized = false;
    let eligible = false;
    const graceKey = 'gunfire.firstMinuteComplete';
    function gameReady() {
        if (initialized) return;
        initialized = true;
        try { eligible = window.localStorage.getItem(graceKey) === 'yes'; } catch (_) {}
        if (!eligible) setTimeout(() => {
            eligible = true;
            try { window.localStorage.setItem(graceKey, 'yes'); } catch (_) {}
        }, 60000);
    }
    function available() {
        return eligible && !quarantined && typeof window.tap?.createRewardedVideoAd === "function";
    }

    function show(done) {
        if (!available() || pending) return done("unavailable");
        const request = pending = {};
        let video, timer, showing = false;
        const current = () => pending === request;
        function finish(result) {
            if (!current()) return;
            pending = null;
            clearTimeout(timer);
            try { video?.offClose?.(close); } catch (_) {}
            try { video?.offError?.(error); } catch (_) {}
            done(result);
        }
        function close(event) {
            if (showing) finish(event?.isEnded === true ? "completed" : "closed");
        }
        function error() { finish("unavailable"); }
        function play() {
            if (!current()) return;
            showing = true;
            return video.show();
        }
        try {
            if (!instance) instance = window.tap.createRewardedVideoAd({adUnitId, orientation: "portrait"});
            video = instance;
            video.onClose(close);
            video.onError?.(error);
            timer = setTimeout(() => {
                // A late close on a shared host instance must never reward a later request.
                if (showing && current()) quarantined = true;
                error();
            }, 90000);
            Promise.resolve().then(play).catch(() => {
                if (!current()) return;
                showing = false;
                return Promise.resolve(video.load()).then(play);
            }).catch(error);
        } catch (_) { error(); }
    }
    window.gunfireRewarded = {gameReady, available, show};
})();

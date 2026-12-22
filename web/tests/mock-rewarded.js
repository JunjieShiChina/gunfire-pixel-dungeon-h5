// Loaded exclusively by preview_ads.py on an isolated loopback origin.
(() => {
    if (location.hostname !== "127.0.0.1" || window.tap) throw Error("Local preview only");
    window.tap = {
        createRewardedVideoAd({adUnitId}) {
            if (adUnitId !== "local-test") throw Error("Unexpected ad unit");
            let onClose, onError;
            return {
                onClose(fn) { onClose = fn; },
                onError(fn) { onError = fn; },
                show() {
                    const dialog = document.createElement("dialog");
                    dialog.style.cssText = "background:#101d30;color:#ffe0a0;border:2px solid #c58b45;border-radius:8px;width:min(75vw,320px);text-align:center";
                    dialog.innerHTML = '<strong>本地广告模拟</strong><p>仅测试本地存档，不发送广告请求</p>';
                    const finish = code => {
                        if (!dialog.open) return;
                        dialog.close();
                        dialog.remove();
                        if (code === "error") onError();
                        else onClose({isEnded:code === "finished"});
                    };
                    for (const [code,label] of [["finished","完整观看"],["closed","提前关闭"],["error","加载失败"]]) {
                        const button = document.createElement("button");
                        button.textContent = label;
                        button.style.cssText = "display:block;width:100%;min-height:44px;margin-top:8px";
                        button.onclick = () => finish(code);
                        dialog.append(button);
                    }
                    dialog.oncancel = e => { e.preventDefault(); finish("closed"); };
                    document.body.append(dialog);
                    dialog.showModal();
                    return Promise.resolve();
                }
            };
        }
    };
})();

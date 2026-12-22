// TapTap serves each file through the container. Share one bounded request
// across nearby entries, then hand each to libGDX in its original byte format.
(() => {
    const index = /* PACK_INDEX */ {};
    const inflight = new Map();
    const counts = new Map();
    const delivered = new Set();
    // Deliver at most one libGDX download batch per task. Let the host paint
    // and handle input between batches even when a whole pack is cached.
    const pending = [];
    function scheduleFlush() {
        setTimeout(flush, window.androidTap ? 16 : 0);
    }
    function flush() {
        const batch = pending.splice(0, 5);
        if (pending.length) scheduleFlush();
        for (const callback of batch) callback();
    }
    for (const [path] of Object.values(index)) counts.set(path, (counts.get(path) || 0) + 1);

    function download(file, length, attempt = 0) {
        return new Promise((resolve, reject) => {
            const req = new XMLHttpRequest();
            req.open('GET', file, true);
            req.responseType = 'arraybuffer';
            req.timeout = 15000;
            req.onload = () => {
                if (req.status === 200 && req.response?.byteLength === length) resolve(req.response);
                else reject(new Error('Incomplete asset pack ' + file));
            };
            req.onabort = req.onerror = req.ontimeout = () => reject(new Error('Cannot load ' + file));
            req.send();
        }).catch(err => {
            if (attempt >= 2) throw err;
            return download(file, length, attempt + 1);
        });
    }

    window.readAssetPack = (url, receive) => {
        const key = decodeURI(new URL(url, document.baseURI).pathname).split('/assets/').pop();
        const record = index[key];
        if (!record) return false;
        const [file, offset, length, total] = record;
        if (!inflight.has(file)) inflight.set(file, download(file, total));
        inflight.get(file).then(bytes => {
            if (!delivered.has(key)) {
                delivered.add(key);
                counts.set(file, counts.get(file) - 1);
            }
            if (!counts.get(file)) inflight.delete(file);
            pending.push(() => receive(bytes.slice(offset, offset + length)));
            if (pending.length === 1) scheduleFlush();
        }, () => window.fail('游戏资源下载失败，请检查网络后重新加载。'));
        return true;
    };
})();

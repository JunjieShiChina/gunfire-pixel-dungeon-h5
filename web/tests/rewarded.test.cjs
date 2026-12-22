const {test} = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");
const source = fs.readFileSync(__dirname + "/../src/main/resources/webapp/rewarded-ads.js", "utf8");
const tick = () => new Promise(resolve => setImmediate(resolve));

function setup(id = "sandbox", storage = {getItem:()=>"yes"}) {
    const videos = [], results = [];
    let timeout, delay;
    const window = {localStorage:storage, tap: {createRewardedVideoAd({adUnitId,orientation}) {
        assert.equal(adUnitId, id);
        assert.equal(orientation, "portrait");
        const video = {
            onClose(fn) { this.close = fn; },
            onError(fn) { this.fail = fn; },
            show() { this.shown = true; }
        };
        videos.push(video);
        return video;
    }}};
    vm.runInNewContext(source, {
        window, document:{currentScript:{dataset:{adUnitId:id}}},
        setTimeout(fn, ms) { timeout = fn; delay = ms; return 1; },
        clearTimeout() { timeout = undefined; }
    });
    const api = window.gunfireRewarded;
    api?.gameReady();
    return {api, videos, results, window, show:()=>api.show(result => results.push(result)), expire:()=>timeout(), delay:()=>delay};
}

test("first minute is free of video requests and eligibility persists across reloads", () => {
    const saved = new Map();
    const storage = {getItem:k=>saved.get(k), setItem:(k,v)=>saved.set(k,v)};
    const t = setup("sandbox", storage);
    assert.equal(t.delay(), 60000);
    assert.equal(t.api.available(),false);
    t.show();
    assert.equal(t.videos.length,0);
    t.expire();
    assert.equal(t.api.available(),true);
    assert.equal(setup("sandbox", storage).api.available(),true);
});
test("blocked storage and late SDK initialization never skip the grace period", () => {
    const deny = () => { throw Error("storage disabled"); };
    const t = setup("sandbox", {getItem:deny,setItem:deny});
    const tap = t.window.tap;
    delete t.window.tap;
    assert.equal(t.api.available(),false);
    t.expire();
    assert.equal(t.api.available(),false);
    t.window.tap = tap;
    assert.equal(t.api.available(),true);
    assert.equal(t.videos.length,0);
});
test("a reloaded video can reward once, and a new request ignores the old callback", async () => {
    const t = setup();
    t.show();
    const ad = t.videos[0];
    let attempts = 0;
    ad.show = async () => { if (++attempts === 1) throw Error("cold"); };
    ad.load = async () => {};
    await tick();
    assert.equal(attempts,2);
    const firstClose = ad.close;
    firstClose({isEnded:true});
    t.show();
    await tick();
    firstClose({isEnded:true});
    ad.close({isEnded:false});
    assert.equal(t.videos.length,1);
    assert.deepEqual(t.results,["completed","closed"]);
});
test("empty ID and missing SDK cannot start ads", () => {
    const idle = setup("");
    assert.equal(idle.api, undefined);
    assert.equal(idle.videos.length, 0);
    const t = setup();
    delete t.window.tap;
    t.show();
    assert.deepEqual(t.results, ["unavailable"]);
});
test("only one confirmed end earns one reward", async () => {
    const t = setup();
    t.show(); t.show();
    await tick();
    t.videos[0].close({isEnded:true});
    t.videos[0].close({isEnded:true});
    assert.deepEqual(t.results, ["unavailable","completed"]);
    assert.equal(t.videos.length, 1);
});
test("close, missing status, error and late callbacks give no rewards", async () => {
    const t = setup();
    for (const event of [{isEnded:false}, undefined, {isEnded:"true"}]) {
        t.show(); await tick(); t.videos.at(-1).close(event);
    }
    const oldClose = t.videos[0].close;
    t.show(); await tick(); oldClose({isEnded:true}); t.videos.at(-1).fail();
    assert.equal(t.videos.length,1);
    t.show(); await tick(); t.expire(); t.videos.at(-1).close({isEnded:true});
    assert.equal(t.api.available(),false);
    assert.deepEqual(t.results,["closed","closed","closed","unavailable","unavailable"]);
});
test("one retry when not loaded, then report failure", async () => {
    const t = setup();
    t.show();
    let plays = 0, loads = 0;
    t.videos[0].show = () => { plays++; return Promise.reject(); };
    t.videos[0].load = async () => { loads++; };
    await tick();
    assert.equal(plays,2);
    assert.equal(loads,1);
    assert.deepEqual(t.results,["unavailable"]);
});

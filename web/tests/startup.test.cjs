const {test} = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const html = fs.readFileSync(__dirname+'/../src/main/resources/webapp/index.html','utf8');
const scripts = [...html.matchAll(/<script>([\s\S]*?)<\/script>/g)].map(m=>m[1]);

function boot(storage = new Map()) {
    let reloads = 0, starts = 0, next = 0;
    const tasks = new Map(), parts = [], frames = [];
    const button = {hidden:true}, label = {}, bar = {setAttribute(){}, removeAttribute(){}};
    const overlay = {isConnected:true,remove(){this.isConnected=false},
        querySelector(sel){return sel==='button'?button:sel==='p'?label:{}}};
    const elements = {loading:overlay, bar, fill:{style:{}}, canvas:{focus(){}}};
    const ctx = vm.createContext({
        document:{getElementById:id=>elements[id],createElement:()=>({remove(){}}),
            body:{appendChild:part=>parts.push(part)}},
        sessionStorage:{getItem:k=>storage.get(k), setItem:(k,v)=>storage.set(k,v),removeItem:k=>storage.delete(k)},
        location:{reload(){reloads++}},addEventListener(){},main(){starts++},
        requestAnimationFrame:fn=>frames.push(fn),
        clearTimeout:id=>tasks.delete(id),
        setTimeout(fn,ms){tasks.set(++next,{fn,ms});return next}
    });
    ctx.window = ctx;
    for(const code of scripts)vm.runInContext(code,ctx);
    function run(ms){
        for(const [id,task] of [...tasks]) if(task.ms===ms){tasks.delete(id);task.fn()}
    }
    return {ctx,run,parts,frames,label,button,storage,starts:()=>starts,reloads:()=>reloads};
}
test('missing first paint, failed script and late frames start engine only once',()=>{
    const b=boot();
    b.run(350); b.parts[0].onerror(); b.run(300);
    assert.equal(b.parts[1].src,b.parts[0].src);
    b.parts[1].onload(); b.run(0); b.run(350);
    b.frames.forEach(fn=>fn()); b.run(0);
    assert.equal(b.starts(),1);
    b.ctx.gameReady(); b.run(30000);
    assert.equal(b.reloads(),0);
});
test('no background reload, one automatic recovery and then manual retry',()=>{
    const b=boot();
    b.ctx.loadingProgress(1,3);
    assert.match(b.label.textContent,/33\.333%/);
    b.ctx.document.hidden=true; b.run(30000);
    assert.equal(b.reloads(),0);
    b.ctx.document.hidden=false; b.ctx.watchBoot(); b.run(30000);
    assert.equal(b.reloads(),1);
    const second=boot(b.storage);
    second.run(30000);
    assert.equal(second.reloads(),0);
    assert.equal(second.button.hidden,false);
    const manual=boot(b.storage); manual.ctx.gameReady();
    assert.equal(b.storage.size,0);
});
test('when storage is blocked or low quality is active, allow manual retry',()=>{
    for(const lowQuality of [true,false]){
        const b=boot(); b.ctx.lowQuality=lowQuality;
        b.ctx.sessionStorage.setItem=()=>{throw Error('denied')};
        b.run(30000); assert.equal(b.reloads(),0); assert.equal(b.button.hidden,false);
    }
});

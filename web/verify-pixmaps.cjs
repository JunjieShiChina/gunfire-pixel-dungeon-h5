const vm=require("node:vm"),fs=require("node:fs"),assert=require('node:assert/strict');
async function run(compat){
  const ctx={window:null,navigator:{userAgent:compat?"Android TBS/48":""},console,TextDecoder,atob,androidTap:compat,document:{},setTimeout,clearTimeout};
  ctx.window=ctx;
  if(compat)ctx.WebAssembly={instantiate:()=>{throw Error("Unexpected WebAssembly")}};
  vm.runInNewContext(fs.readFileSync('web/build/gdx.min.js','utf8'),ctx);
  for (let n=0; typeof ctx.Gdx==='function' && n<150; n++) await new Promise(resolve=>setTimeout(resolve,10));
  const g=ctx.Gdx,p=g.Gdx.prototype,results=[];
  for(const file of ['hd/interfaces/banners.png','hd/environment/tiles_sewers.png','hd/splashes/warrior.png','hd/sprites/items.png']){
    const data=fs.readFileSync('web/build/dist/webapp/assets/'+file);
    const ptr=g._malloc(data.length);
    g.writeArrayToMemory(data,ptr);
    const img=p.g2d_load(ptr,0,data.length);
    g._free(ptr);
    const w=img.get_width(),h=img.get_height(),pixels=p.g2d_get_pixels(img);
    const size=w*h*p.g2d_bytes_per_pixel(img.get_format());
    assert(size>0); results.push(Buffer.from(g.HEAP8.subarray(pixels,pixels+size)));
    p.g2d_free(img);
    console.log(compat?'JS':'Wasm',file,w,h,size);
  }return results
}
(async()=>{assert.deepStrictEqual(await run(true),await run(false));console.log('Pixel comparison passed')})().catch(e=>{console.log(e.message.slice(0,300));process.exit(1)})

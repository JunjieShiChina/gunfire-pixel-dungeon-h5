"""Package the static TapTap/Web target. No credentials, API calls or uploads."""
import io
import json
import os
import re
import subprocess
import sys
import zipfile
from pathlib import Path
from datetime import date

root = Path(__file__).resolve().parents[1]
os.chdir(root)
build = root/'web/build'
tools = build/'tools'
sys.path.insert(0,str(tools))
import imageio_ffmpeg
ffmpeg = imageio_ffmpeg.get_ffmpeg_exe()
esbuild = tools/'node_modules/.bin'/('esbuild.cmd' if os.name=='nt' else 'esbuild')
src = build/'dist/webapp'
if not (src/'app.js').stat().st_size or not (src/'assets/lang-ko.txt').exists():
    sys.exit('Run gradlew -Ph5Only :web:webBuild first')
audio = build/'audio'
audio.mkdir(exist_ok=True)
for song in sorted((root/'core/src/main/assets/music').glob('*.ogg')):
    target = audio/(song.stem+'.mp3')
    if not target.exists() or target.stat().st_mtime < song.stat().st_mtime:
        tmp = target.with_suffix('.tmp.mp3')
        subprocess.run([ffmpeg,'-y','-loglevel','error','-i',str(song),'-map_metadata','-1',
                        '-codec:a','libmp3lame','-b:a','64k','-ar','32000','-ac','2',str(tmp)],check=True)
        tmp.replace(target)
compact = os.environ.get('GUNFIRE_COMPACT', '1') == '1'

def split_engine():
    # TeaVM emits a single enormous UMD factory. Classic script chunks share
    # lexical top-level declarations without an eval or per-chunk wrapper.
    code=(src/'app.js').read_text(encoding='utf8')
    start='}(function($rt_exports) {\n'
    end='$rt_exports.main = $rt_export_main;\n}));'
    if code.count(start)!=1 or not code.rstrip().endswith(end):
        raise RuntimeError("Unexpected TeaVM entry point")
    code=code.split(start)[1].split(end)[0]+'window.main = $rt_export_main;\n'
    # TeaVM emits monitor state machines along every reachable wait/start path.
    if 'jl_Object_waitImpl' in code or 'jl_Thread_start =' in code:
        raise RuntimeError("Blocking thread operations reached the web build")
    if compact:
        hook='cgxgtbwa_AssetDownloadImpl_loadBinaryInternally = ($this, $async, $url, $listener, $count) => {'
        if code.count(hook)!=1 or 'cgxgtbwa_AssetDownloadImpl_handleTerminalStatus =' not in code:
            raise RuntimeError("Review libGDX download callback after backend update")
        code=code.replace(hook,hook+'''
        if ($async && window.readAssetPack && window.readAssetPack($rt_ustr($url), response =>
            cgxgtbwa_AssetDownloadImpl_handleTerminalStatus($this, $async, $url, $listener, $count,
                {response, readyState: 4, status: 200}))) return;
        ''')
    chunks=build/'engine'
    chunks.mkdir(exist_ok=True)
    if compact:
        # Rename across the entire program before splitting. Independent minifiers
        # must preserve top-level names, including thousands of long Java symbols.
        # Keep external bindings free, and don't allow module-level dead code removal.
        reserved = 'window document self name top parent frames opener location history localStorage sessionStorage navigator screen origin tap Gdx Module Howl Howler bar label fill overlay retry scripts main fail progressStage gameReady loadingProgress loadPart recoveryKey recoveryMode bootTimer starting watchBoot afterPaint'
        # FreeType runs as a classic script after the engine and declares globals
        # such as "out". Reserve its declarations and backend entry points as well.
        external=set(reserved.split())
        for lib in ['scripts/freetype.js','scripts/howler.js','scripts/gdx.wasm.js']:
            external.update(re.findall(r'\b(?:var|function|let|const)\s+([a-zA-Z_$][\w$]*)',
                                       (src/lib).read_text(encoding='utf8')))
        code += '\n'+''.join('typeof '+k+';\n' for k in sorted(external))
        tmp=chunks/'symbols.js'
        tmp.write_text(code,encoding='utf8')
        renamed=chunks/'short.js'
        subprocess.run([str(esbuild),str(tmp),'--format=esm','--minify-identifiers',
                        '--tree-shaking=false','--charset=utf8','--target=es2020',
                        '--outfile='+str(renamed)],check=True)
        code=renamed.read_text(encoding='utf8')
        if 'window.main = ' not in code or re.search(r'^(?:import|export) ',code,re.M):
            raise RuntimeError('Expected classic script declarations only')
        code=code[:code.index(';', code.rindex('window.main = '))+1]+'\n'
    offsets=[0]
    for match in re.finditer(r'^(?:let |function |\$rt_metadata\(\[|\$rt_reflection\(\[)',code,re.M):
        if match.start()-offsets[-1] >= (580_000 if compact else 1_650_000):
            offsets.append(match.start())
    offsets.append(len(code))
    files=[]
    for a,b in zip(offsets,offsets[1:]):
        file=chunks/('part%02d.js'%len(files))
        file.write_text('"use strict";\n'+code[a:b],encoding='utf8')
        files.append(file)
    dest=chunks/'min'
    subprocess.run([str(esbuild),*map(str,files),'--minify','--target=es2020','--legal-comments=inline',
                    '--outdir='+str(dest)],check=True)
    return [dest/file.name for file in files]

def graphics_script():
    # Keep the backend ABI but avoid compiling the pixmap decoder to ARM machine
    # code inside the translated Android TBS renderer. Other hosts retain Wasm.
    code=(src/'scripts/gdx.wasm.js').read_text(encoding='utf8')
    import base64, shutil
    data=re.search('base64,([A-Za-z0-9+/=]{512,})',code)
    if not data or code.count('window.Gdx = await Gdx();') != 1:
        raise RuntimeError('Review gdx-teavm loader for this backend version')
    wasm=build/'pixmap.wasm'
    asm=build/'pixmap.js'
    wasm.write_bytes(base64.b64decode(data[1],validate=True))
    cli=os.environ.get('WASM2JS') or shutil.which('wasm2js')
    cmd=[cli] if cli else ['node',str(tools/'node_modules/binaryen/bin/wasm2js')]
    subprocess.run(cmd+[str(wasm),'-O2','-o',str(asm)],check=True)
    # wasm2js emits an ES module. Embed its factory in the Emscripten
    # instantiateWasm hook; keep the same imports, memory views and exports.
    factory=asm.read_text(encoding='utf8').split('var retasmFunc = asmFunc(')[0]
    if "import * as a from 'a';" not in factory or 'function asmFunc(imports)' not in factory or 'export var' in factory:
        raise RuntimeError('Unexpected wasm2js module format')
    factory=factory.replace("import * as a from 'a';",'')
    js='function pixmaps(imports,ready){\n'+factory+'\nconst exports=asmFunc(imports);ready({exports});return exports;}'
    code=code.replace('window.Gdx = await Gdx();',js+r'''
    const compat = window.androidTap && /TBS\//i.test(navigator.userAgent);
    window.Gdx = await Gdx(compat ? {instantiateWasm: pixmaps} : {});''')
    target=build/'gdx-adapt.js'
    target.write_text(code,encoding='utf8')
    out=build/'gdx.min.js'
    subprocess.run([str(esbuild),str(target),'--minify','--target=es2020','--outfile='+str(out)],check=True)
    return out

rev = '84f341dac'
def upstream(path):
    if Path('upstream',path).is_file():
        return Path('upstream',path).read_bytes()
    return subprocess.check_output(['git','show',rev+':'+path])
notice = ('枪火像素地牢 - modified '+str(date.today())+'\n'
          'ReARranged Pixel Dungeon (Hoto-Mocha), upstream revision '+rev+'\n'
          'https://github.com/Hoto-Mocha/Re-ARranged-Pixel-Dungeon\n'
          'Changes include the WebGL/TeaVM backend, browser saves, updated presentation, HD artwork and lighting.\n'
          '2026-12-22: Restored creator credits, GPL notices and source access in Settings. Includes optional rewarded video support.\n'
          '2026-12-22: Removed all video offers except one optional revival after death above hero level 10.\n'
          'Source, artwork and build scripts (GPLv3): https://github.com/JunjieShiChina/gunfire-pixel-dungeon-h5/tree/h5-20261222-revival\n'
          'Previous TapTap release 916586: https://github.com/JunjieShiChina/gunfire-pixel-dungeon-h5/tree/taptap-916586\n'
          'The game is distributed under the GNU GPL v3. See LICENSE.txt. No warranty.\n'
          'Browser build uses TeaVM, libGDX, gdx-teavm, FreeType and Howler.js.\n'
          'Browser platform code adapted from the local Magic Ling Pixel Dungeon web module.\n\n')
license_text = upstream('LICENSE.txt')
readme = upstream('README.md')
def archive(path):
    return zipfile.ZipFile(path,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=8)

def pack_assets(source, target):
    # Preserve preload order, with separate HD groups so low mode skips them.
    index = {}
    def flush(group):
        if not group: return
        data = b''.join(group.values())
        name = 'assets/pack-%03d.bin' % len(index)
        target.writestr('game/'+name,data)
        offset = 0
        for key,chunk in group.items():
            index[key] = [name,offset,len(chunk),len(data)]
            offset += len(chunk)
        group.clear()
    group = {}
    for line in source.read('assets/preload.txt').decode().splitlines():
        if not line: continue
        key = line.split(':')[2].lstrip('/')
        # CSS uses the two launch images outside libGDX.
        if key in ('interfaces/arcs1.png','hd/interfaces/banners.png'): continue
        data = source.read('assets/'+key)
        if group and (key.startswith('hd/') != next(iter(group)).startswith('hd/')
                      or sum(map(len,group.values())) + len(data) > 768*1024 or len(group)>=48):
            flush(group)
        assert key not in group and key not in index
        group[key] = data
    flush(group)
    template=(root/'web/src/main/resources/webapp/packs.js').read_text(encoding='utf8')
    assert template.count('/* PACK_INDEX */ {}') == 1
    target.writestr('game/packs.js',template.replace('/* PACK_INDEX */ {}',json.dumps(index,separators=(',',':'))))
    return index
bundle = build/'Gunfire-Web.zip'
with archive(bundle) as out:
    out.writestr('LICENSE.txt',license_text)
    out.writestr('NOTICE.txt',notice.encode()+readme)
    credits = Path('CREDITS.txt').read_text(encoding='utf8')
    out.writestr('CREDITS.txt',credits)
    legal = Path('web/src/main/resources/webapp/legal.js').read_text(encoding='utf8')
    assert legal.count('/* LEGAL_DATA */ {}') == 1
    license_data = dict(credits=credits, license=license_text.decode('utf8'), notice=notice)
    out.writestr('legal.js',legal.replace('/* LEGAL_DATA */ {}',json.dumps(license_data,ensure_ascii=False)))
    out.write(graphics_script(),'scripts/gdx.wasm.js')
    parts=split_engine()
    scripts=['engine/'+part.name for part in parts]
    for part,name in zip(parts,scripts):
        out.write(part,name)
    html=(src/'index.html').read_text(encoding='utf8')
    if html.count("['app.js']") != 1:
        raise RuntimeError('Missing engine script list')
    out.writestr('index.html',html.replace("['app.js']",json.dumps(scripts)))
    out.writestr('host.js',"window.musicExtension='.mp3';\n"+(src/'host.js').read_text(encoding='utf8'))
    for name in ['app-icon.png','lighting.js','rewarded-ads.js','scripts/freetype.js','scripts/howler.js']:
        out.write(src/name,name)
    for song in sorted((root/'core/src/main/assets/music').glob('*.ogg')):
        out.write(audio/(song.stem+'.mp3'),'assets/music/'+song.stem+'.mp3')
    paths=set()
    for manifest in sorted((src/'assets').glob('*.txt')):
        if not manifest.name.startswith(('preload','lang-')): continue
        contents=manifest.read_text(encoding='utf8')
        out.writestr('assets/'+manifest.name,contents)
        for line in contents.splitlines():
            if not line: continue
            path=line.split(':')[2].lstrip('/')
            assert '..' not in path and '\\' not in path and path
            paths.add(path)
    for path in sorted(paths):
        out.write(src/'assets'/path,'assets/'+path)
with zipfile.ZipFile(bundle) as check:
    assert check.testzip() is None
    assert len(set(check.namelist()))==len(check.namelist())
    assert not any(k.endswith(('.ogg','.aseprite')) for k in check.namelist())
    check.extractall(build/'preview'/'game')
    print('Static bundle',len(check.namelist()),'files,',bundle.stat().st_size,'bytes',flush=True)
    # The H5 upload API requires one enclosing folder. Never include untracked preview files.
    taptap = build/'Gunfire-TapTap-H5.zip'
    ad_unit = os.environ.get('GUNFIRE_TAPTAP_REWARDED_AD_UNIT_ID', '').strip()
    if ad_unit and not re.fullmatch(r'[A-Za-z0-9_-]{1,128}', ad_unit):
        raise ValueError('Invalid rewarded video ad unit ID')
    with archive(taptap) as out:
        packed = pack_assets(check,out) if compact else {}
        for item in check.infolist():
            if item.filename.startswith('assets/') and item.filename[7:] in packed: continue
            data=check.read(item)
            if ad_unit and item.filename == 'index.html':
                assert data.count(b'data-ad-unit-id=""') == 1
                data = data.replace(b'data-ad-unit-id=""', b'data-ad-unit-id="'+ad_unit.encode('ascii')+b'"')
            if compact and item.filename=='index.html':
                marker=b'<script src="host.js"></script>'
                assert data.count(marker)==1
                data=data.replace(marker,marker+b'\n  <script src="packs.js"></script>')
            out.writestr('game/'+item.filename, data)
    with zipfile.ZipFile(taptap) as packaged:
        buffers={}
        for key,(file,offset,length,total) in packed.items():
            if file not in buffers: buffers[file]=packaged.read('game/'+file)
            assert len(buffers[file])==total
            assert buffers[file][offset:offset+length]==check.read('assets/'+key), key
        print('Packed',len(packed),'assets into',len(buffers),'files')
        assert packaged.testzip() is None
        assert 'game/index.html' in packaged.namelist()
        assert all(name.startswith('game/') for name in packaged.namelist())
    print('TapTap bundle',taptap.stat().st_size,'bytes',flush=True)

# Include editable sources and preserve upstream copyright notices.
source=build/'Gunfire-Source.zip'
roots=['gradle/wrapper','web/src','web/debug','web/tests','core/src','services/src','SPD-classes/src','h5/src','desktop/src/main/assets/fonts']
files=[Path(p) for p in ['gradle.properties','gradlew','gradlew.bat','settings.gradle','build.gradle',
    'web/preview.py','web/preview_ads.py','web/verify-pixmaps.cjs','web/package_web.py','web/README.md']]+[Path(mod,'build.gradle') for mod in ['web','core','services','SPD-classes','h5']]
roots += ['h5/art/sources']
files += [Path('CREDITS.txt'),Path('upstream/AboutScene.java.txt'),Path('upstream/Languages.java.txt')]
for directory in roots:
    files.extend(p for p in Path(directory).rglob('*') if p.is_file())
headers={}
if not Path('upstream').exists():
    raw=subprocess.check_output(['git','archive','--format=zip',rev,'core/src/main/java','SPD-classes/src','services/src'])
    with zipfile.ZipFile(io.BytesIO(raw)) as z:
        for name in z.namelist():
            if name.endswith('.java'):
                match=re.match(rb'\s*(/\*.*?\*/)',z.read(name),re.S)
                if match and b'Copyright' in match[1]: headers[name]=match[1]+b'\n\n'
with archive(source) as out:
    out.writestr('upstream/README.md',readme)
    out.writestr('upstream/LICENSE.txt',license_text)
    out.writestr('LICENSE.txt',license_text)
    out.writestr('NOTICE.txt',notice.encode()+readme)
    for path in sorted(files):
        name=path.as_posix()
        content=path.read_bytes()
        if name in headers and not content.lstrip().startswith(headers[name].strip()):
            content=headers[name]+content
        out.writestr(name,content)
print('Source',source.stat().st_size,'bytes')

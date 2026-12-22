# 枪火像素地牢 H5

TapTap 手机和 PC 宿主、普通浏览器共用一份静态文件。保留 Java 游戏规则，使用 TeaVM 和 WebGL 运行，存档保存在当前站点的 IndexedDB。不同域名、设备或宿主不会自动同步。清除站点数据会删除存档。

## 构建

在根目录使用 JDK 17、Node.js、Python 3.10 及以上版本。Windows PowerShell 示例

    .\gradlew.bat -Ph5Only :web:webBuild
    npm install --prefix web/build/tools --no-audit --no-fund esbuild@0.25.12 binaryen@123.0.0
    python -m pip install --target web/build/tools imageio-ffmpeg==0.6.0
    python web/package_web.py
    python web/preview.py web/build/preview 8792

打开 http://127.0.0.1:8792/game/ 。预览只绑定本机。普通网站部署使用 web/build/Gunfire-Web.zip，入口为 index.html。TapTap H5 上传使用 web/build/Gunfire-TapTap-H5.zip，包内仅有一个 game 目录，入口为 game/index.html。手机建议竖屏。为 JS 和 properties 开启 gzip 或 Brotli 并支持音频 Range 请求。用户可加 ?quality=low 或 ?quality=hd 切换画质。低内存设备在浏览器报告可用设备内存不超过 2 GB 时自动降档。

web/build/dist/webapp 为开发版，使用未压缩的 JS 和原版 OGG。打包脚本改用按需播放的 MP3，保留所有原曲。web/build/Gunfire-Source.zip 是对应的源码包。构建分发包需要上游 Git 历史或源码包内的 upstream 目录。公开分发前检查素材和第三方许可，保留通知并提供对应源码。

## 验收

从主界面或游戏内进入「设置 → 原作者与开源许可」，检查署名、GPLv3 全文及对应源码地址。文字随包离线提供。构建请使用完整源码目录，保留 CREDITS.txt、upstream 与 h5/art/sources。

普通浏览器和 TapTap 宿主分别检查首次选角、移动拾取、背景音乐、切后台恢复、旋转、刷新续玩。宿主自测需要开发者中心的 H5 游戏和上传后的入口。当前未接入登录、云存档或付费。

## 激励视频

在项目根目录运行 `python web/preview_ads.py`，用浏览器打开 http://127.0.0.1:8799/ 。模拟版使用独立的本机端口和存档。可分别选择完整观看、提前关闭、加载失败。模拟器代码只在这个预览服务器生成的页面中加载。使用 `node --test web/tests/rewarded.test.cjs` 验证回调、重复请求、失败重试和超时。

首层依次显示「领取新手稀有武器」和「领取新手稀有衣服」。衣服领取后，生命低于一半时解锁一次「领取治疗药水」，禁疗挑战除外。宝箱翻倍排除钥匙、神器、唯一物品和开箱附赠掉落。原有复活方式优先，激励复活每局最多一次，恢复一半生命。每日挑战和回放禁用全部激励。

普通网页包始终不配置广告。TapTap 包仅在打包时读取 `GUNFIRE_TAPTAP_REWARDED_AD_UNIT_ID`。空值或宿主不支持激励视频时隐藏入口。首次进入游戏等待 60 秒。玩家确认观看后才请求视频，仅在宿主回调 `isEnded === true` 时发放奖励。

发布广告版时，在完成 webBuild 后从项目根目录运行以下 PowerShell 命令。使用开发者自测码验证首层领取、提前关闭、完整播放和返回游戏。

```powershell
$ad = (taptap-cli game-service ad-config get --dev-id 226469 --app-id 1181732 | ConvertFrom-Json).data.result
if ($ad.app_id -ne 1181732 -or $ad.status -ne 'active' -or $ad.screen_orientation -ne 1 -or !$ad.selected_space_id) { throw '请检查本游戏的竖屏广告位' }
$env:GUNFIRE_TAPTAP_REWARDED_AD_UNIT_ID = $ad.selected_space_id
try { python web/package_web.py } finally { Remove-Item Env:GUNFIRE_TAPTAP_REWARDED_AD_UNIT_ID }
```

TapTap Android TBS 使用 Binaryen 的 wasm2js 为 libGDX 图像处理生成兼容实现。也可用 WASM2JS 环境变量指定 wasm2js 可执行文件。其他宿主保留原来的 WebAssembly 实现。引擎按已加载的脚本数显示进度，资源按已交付给 libGDX 的文件数显示进度。仅在无法计数的阶段使用往返动画。

浏览器通过渲染帧推进角色和移动动画。原生线程操作集中在 PlatformSupport。不要在网页端可达的方法里直接调用 Thread.start 或 Object.wait，否则 TeaVM 会为大量同步方法生成挂起和恢复逻辑。打包脚本会对此进行检查。

默认缩短全局变量名，并在 TapTap 版把相邻预加载资源合并为二进制包。对照构建可设置 GUNFIRE_COMPACT=0，恢复独立请求，每组至多 48 个文件或 768 KiB，单个超限文件独立存放。低画质不会读取高清组。每次请求最多等待 15 秒，最多重试两次。构建时逐项比对原始字节，运行时校验包长。普通网页包保留独立文件。升级 gdx-teavm 时需要复核 package_web.py 中的下载回调。

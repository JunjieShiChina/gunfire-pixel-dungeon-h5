# 枪火像素地牢 · 非官方 H5 移植版

本仓库提供 TapTap《枪火像素地牢》对应源码。H5 移植及维护由俊杰独立开发负责。本项目不代表上游开发者。

基于 [Cocoa / Hoto-Mocha 的 ReARranged Pixel Dungeon](https://github.com/Hoto-Mocha/Re-ARranged-Pixel-Dungeon/tree/84f341dac07aebb87ba2b4a34494da350db98432)，承接 [Shattered Pixel Dungeon](https://github.com/00-Evan/shattered-pixel-dungeon)（Evan Debenham）与 [Pixel Dungeon](https://github.com/watabou/pixel-dungeon)（Oleg Dolya / Watabou）。感谢开发、艺术、音乐、音效及翻译贡献者。

游戏代码按 [GNU GPL v3](LICENSE.txt) 分发，原有版权、许可和可选更新版本的条款仍适用。第三方素材和组件各循其许可。详见 [署名](CREDITS.txt)、[修改说明](NOTICE.txt)、[上游关于页](upstream/AboutScene.java.txt) 和 [语言贡献者](upstream/Languages.java.txt)。

## 版本与获取

- [TapTap 930591 源码 ZIP](https://github.com/JunjieShiChina/gunfire-pixel-dungeon-h5/archive/refs/tags/h5-20261222-revival.zip) · [查看固定版本](https://github.com/JunjieShiChina/gunfire-pixel-dungeon-h5/tree/h5-20261222-revival)
- 2026-12-22 只保留普通对局角色超过 10 级死亡后的可选激励复活，每局最多一次。保留开源许可和署名。930591 上传包 SHA-256 为 `c9fe995d6c39cd19585547a07f76e05f9bef67ea77c00eb91c850397215e2281`。广告构建参数与 916586 相同。

- [TapTap 930486 修复版源码 ZIP](https://github.com/JunjieShiChina/gunfire-pixel-dungeon-h5/archive/refs/tags/h5-20261222-gpl.zip) · [查看固定版本](https://github.com/JunjieShiChina/gunfire-pixel-dungeon-h5/tree/h5-20261222-gpl)
- 2026-12-22 在设置中恢复原作者、贡献者、GPLv3 全文和源码获取说明。930486 上传包 SHA-256 为 `39a18cf40f8c6148ab4f5168578c7444f2ec628f7636c6038243a60adb5858c4`。广告构建参数与 916586 相同。

- [TapTap 916586 源码 ZIP](https://github.com/JunjieShiChina/gunfire-pixel-dungeon-h5/archive/refs/tags/taptap-916586.zip) · [查看固定版本](https://github.com/JunjieShiChina/gunfire-pixel-dungeon-h5/tree/taptap-916586)
- 2026-12-21 的移植版加入 TeaVM/WebGL、触控适配、浏览器存档、高清图集、动态光影和可选激励视频。包含源码、构建脚本、资源以及 h5/art/sources 中的可编辑 Aseprite 源文件。2026-12-22 整理公开说明、署名与上游记录。
- 916586 上传包 SHA-256 为 `269a6264e2e1712ff8980b3d02717e488a26c74b310e3289f0b42e5c73da5aa1`。由同期保留的源码包（SHA-256 为 `51c8e1cce046d4a4b86a57e12389f4f4b8fdeabbb6e08252b77f773bbcf43c03`）复建，打包日期、编译器生成的符号和顺序可能不同，构建不保证逐字节一致。

## 在本地构建

按 [web/README.md](web/README.md) 的构建小节安装工具。使用 JDK 17、Node.js 和 Python 3.10 以上版本。根目录执行以下 PowerShell 命令。

```powershell
.\gradlew.bat -Ph5Only :web:webBuild
npm install --prefix web/build/tools --no-audit --no-fund esbuild@0.25.12 binaryen@123.0.0
python -m pip install --target web/build/tools imageio-ffmpeg==0.6.0
python web/package_web.py
python web/preview.py web/build/preview 8792
```

普通浏览器默认关闭广告。916586 的 TapTap 包在打包前使用环境变量 `GUNFIRE_TAPTAP_REWARDED_AD_UNIT_ID`，线上配置为 `1065042`。独立发行请留空或使用自己的广告位。复建无需账号、令牌、存档或 Git 历史。开发自测请使用本机模拟模式。



# 枪火像素地牢 · 非官方 H5 移植版

本项目是 [Cocoa / Hoto-Mocha 的 ReARranged Pixel Dungeon](https://github.com/Hoto-Mocha/Re-ARranged-Pixel-Dungeon/tree/84f341dac07aebb87ba2b4a34494da350db98432) 的非官方 H5 移植，承接 [Evan Debenham 的 Shattered Pixel Dungeon](https://github.com/00-Evan/shattered-pixel-dungeon) 和 [Oleg Dolya / Watabou 的 Pixel Dungeon](https://github.com/watabou/pixel-dungeon)。俊杰独立开发负责 H5 适配与维护，不代表上游团队。

2026-12-22 整理发布。主要改动包括 TeaVM 与 WebGL 浏览器适配、触控布局、本地存档、高清图集、动态光影和游戏内许可页面。战斗和常规复活遵循原游戏规则。

## 许可与贡献

游戏程序按 [GNU GPL v3](LICENSE.txt) 发布。可按许可证使用、修改和再分发，在法律允许的范围内不提供担保。各文件已有版权声明和许可版本选项继续有效。第三方资源按各自的许可使用。

- [作者及素材署名](CREDITS.txt) · [修改说明](NOTICE.txt)
- [上游说明](upstream/README.md) · [关于与音效来源](upstream/AboutScene.java.txt) · [语言贡献者](upstream/Languages.java.txt)
- 游戏内可在「设置 → 原作者与开源许可」阅读署名、许可全文和获取源码的方法。

## 对应源码

TapTap H5 包 930715 · SHA-256 为 `ad216047a34891653aec5447b044105697a35e6427876686489436449201ab1e`。

[本版源码](https://github.com/JunjieShiChina/gunfire-pixel-dungeon-h5/tree/h5-20261222-community) · [下载 ZIP](https://github.com/JunjieShiChina/gunfire-pixel-dungeon-h5/archive/refs/tags/h5-20261222-community.zip)

[TapTap 916586 对应源码](https://github.com/JunjieShiChina/gunfire-pixel-dungeon-h5/tree/taptap-916586) · [所有版本](https://github.com/JunjieShiChina/gunfire-pixel-dungeon-h5/tags)

## 本地构建

完整步骤见 [H5 构建说明](web/README.md)。源码含 Java 游戏引擎、Web 运行环境、打包脚本及 [可编辑美术源文件](h5/art/sources)。使用 JDK 17、Node.js 和 Python 3.10 或更高版本，在项目根目录用 PowerShell 执行以下命令。

```powershell
.\gradlew.bat -Ph5Only :web:webBuild
npm install --prefix web/build/tools --no-audit --no-fund esbuild@0.25.12 binaryen@123.0.0
python -m pip install --target web/build/tools imageio-ffmpeg==0.6.0
python web/package_web.py
python web/preview.py web/build/preview 8792
```

打开 http://127.0.0.1:8792/game/ 即可本地游玩。


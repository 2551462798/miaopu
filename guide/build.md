# 构建与发布

[返回首页](../README.md) · [游戏说明](play.md)

## 网页

`docs/index.html` 包含游戏逻辑、样式和鸟鸣片段，三张 PNG 与它放在同一级。直接打开即可试玩。要模拟站点环境，可以在仓库根目录运行以下命令，然后访问 [本地试玩页](http://127.0.0.1:8080/)。

```sh
python -m http.server 8080 --bind 127.0.0.1 --directory docs
```

单文件版需要 Node.js 18 或更高版本，无需 npm 依赖。

```sh
node tools/offline.cjs
```

脚本按网页版版本号命名，把 CSS 引用的本地 PNG 内嵌到 HTML。当前输出为 `dist/Miaopu-1.10.html`。修改图片引用方式时也应同步检查脚本。

## 安卓

安卓端用系统 WebView 加载同一套游戏。包名为 `studio.miaopu.play`，最低 API 26，目标 API 35。1.11 的版本代码是 12。

安卓专用录制界面在 `android/res/raw/studio.js`。`Studio.java` 负责授权、前后台和本地文件，`Capture.java` 调用前摄和 PixelCopy，`Stage.java` 负责 OpenGL ES 画面合成，`Movie.java` 使用 MediaCodec 和 MediaMuxer 编解码。

在 Windows 中准备 JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。把 `JAVA_HOME` 和 `ANDROID_HOME` 分别指向 JDK 和 SDK 根目录。在仓库根目录用 PowerShell 执行以下命令。

```powershell
.\android\build.ps1
```

可以用 `-Jdk`、`-Sdk`、`-Platform`、`-Bt` 指定绝对路径。默认用 javac 编译，传入 `-Ecj` 加 ecj-3.39.0.jar 的绝对路径可改用 Eclipse 编译器。

脚本依次打包资源、编译 Java、生成 DEX、对齐并签名，最后验证签名和对齐。产物在 `android/build/Miaopu.apk`。

首次构建会生成本地测试密钥 `local.jks`，未提供环境变量 `MP_STORE_PASS` 时会在同一构建目录生成随机测试口令文件。不要上传该目录、密钥或口令。仓库不含原发布私钥。自行构建的 APK 与发布版签名不同，不能直接覆盖安装。建议用独立测试设备或模拟器，以免卸载应用丢失记录。

## 发布检查

1. 按实际更新的平台修改版本号、下载链接和更新记录。安卓清单和 `tools/offline.cjs` 中的网页版本号独立维护。确认 `docs/` 只包含可公开的游戏资源。
2. 在手机和平板布局检查开始、暂停、触摸、声音、轮换、报告及旋转。断网打开单文件版和 APK，检查图片与声音。
3. GitHub Pages 使用 `main` 分支的 `/docs` 目录，保留 `.nojekyll`。部署后确认 [在线地址](https://2551462798.github.io/miaopu/) 能打开，三张背景图均能加载。
4. 将本次更新的文件附到 GitHub Release，附带 SHA-256 校验清单。1.11 只更新安卓端，网页仍使用 1.10 的下载链接。下载后可在文件目录执行以下命令，与清单逐项核对。

```powershell
Get-FileHash .\Miaopu-1.11.apk, .\Miaopu-1.11-guide.md -Algorithm SHA256
```

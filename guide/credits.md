# 本地数据和素材

[返回首页](../README.md) · [玩耍报告](play.md)

## 数据存在哪里

游戏本身没有用户账号、广告或统计服务器。安卓应用加载 APK 内的资源，没有网络权限。在线版由 GitHub Pages 托管，打开时浏览器会向 GitHub 请求网页和图片。需要完全离线运行时，可使用 APK 或单文件 HTML。

| 本地存储键 | 内容 |
| --- | --- |
| `miaopu1` | 玩具选择和游戏设置 |
| `miaopu_activity_19` | 历史活动汇总和各玩法调速记录 |
| `miaopu_touch_110` | 累计和最近一轮的触屏、时长、拍中等汇总 |

数据通过 localStorage 保存在当前浏览器或应用内。游戏不保存触点坐标，不会把报告上传到 GitHub。使用同一份存储的猫咪共用统计。不同设备、浏览器、在线版和安卓版之间不自动同步。以本地文件方式打开 HTML 时，存储能否保留取决于浏览器。

在爪印报告内点两次清空按钮，会删除历史统计及调速学习记录。清除站点数据、清除应用数据或卸载应用也可能使记录丢失。

## 安卓录像

从安卓 1.11 起，点「打开前摄预览」时才会请求相机权限。录制包含前摄、游戏窗口和开启的游戏音效，不使用麦克风。离开应用会停止录制。应用不联网，也不会自动分享视频。

最近一段成功录制的原片保存在应用私有目录。新录像成功后会替换它，也可在导出页手动删除。已导出的 MP4 存放在相册或所选位置，需单独管理。清空玩耍统计不会删除录像。[拍摄和导出指南](camera.md)

## 实录鸟鸣

下列录音分别剪成四段短音，经过滤波、音量调整和淡入淡出处理，以 24 kHz、16 位单声道 PCM 内嵌在 [游戏页面](../docs/index.html) 中。游戏设置内也能查看录音来源。

| 片段 | 原作与作者 | 原作授权 |
| --- | --- | --- |
| field00–03 | [House Sparrow](https://commons.wikimedia.org/wiki/File:House_Sparrow.ogg) · Gypsypkd | 公有领域 |
| field10–13 | [Calliope Hummingbird, Grand Teton National Park](https://commons.wikimedia.org/wiki/File:Calliope_Hummingbird_Grand_Teton_National_Park.ogg) · National Park Service | 公有领域 |
| field20–23 | [BarnSwallows.ogg](https://commons.wikimedia.org/wiki/File:BarnSwallows.ogg) · Justin Wasack | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) |

振翅和玩具等拟音通过 Web Audio 合成。背景纹理由图像生成工具为本项目生成。红绳滚珠和蓝色绒球参考实物照片绘制，仓库不含原始生活照片。

以上录音授权分别适用于对应素材。项目代码与其他素材未另行指定开源许可证。

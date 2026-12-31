# 随白 · Android 提词器

个人使用的 Android 提词与拍摄应用。支持本地文稿、离线语音跟随、悬浮提词、内置拍摄、素材管理和 SRT 导出。系统相机与悬浮跟读并用时，收音取决于设备，正式拍摄前请试录回放。

## 版本

- `v1.5` 随白初始版本（12），包名 dev.suibai.probe。
- Agent 创作计划在后续版本开发。

## 构建

使用 JDK 17、Android SDK 35，在根目录运行 `.\gradlew.bat :probe:assembleDebug`。APK 位于 `probe/build/outputs/apk/debug/`。本机也可运行 `.\probe\build.ps1` 输出到 `artifacts/debug/Suibai.apk`。

本机优先使用 probe/probe.jks，密钥不入库。请单独备份，覆盖升级和现有仪器测试需要原签名。新检出缺少该文件时 Gradle 使用默认调试签名。

## 目录

| 路径 | 用途 |
| --- | --- |
| probe/src、res、schemas | 应用源码、资源、数据库结构 |
| probe/assets、sherpa.aar | 离线识别模型及运行库，随代码保存 |
| probe/tests、probe/classes.jar | 测试脚本、测试样本及编译依赖 |
| [需求说明](docs/Android-PRD.md) | 原始需求与功能规划 |
| [截图索引](screenshots/index.html) | 本机浏览，按版本归档，保留原测试附件 |
| artifacts/releases | 历史 APK 与演示压缩包 |
| artifacts/legacy | 旧构建中间文件和模型解压副本 |
| artifacts/debug、artifacts/tests | 新构建和测试输出 |
| .emu | 本机模拟器、临时抓图和缓存 |

截图原件、测试输出、安装包、模拟器及密钥仅保存在本机。新截图放入 screenshots/v版本号/，例如 screenshots/v16/，不要在根目录新建版本文件夹。

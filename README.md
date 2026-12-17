# 商贸助手（原生版 2.0）

江苏商贸职业学院校园课程表 App，Android 用 Kotlin + Jetpack Compose，iOS 用 SwiftUI，界面全部原生，不再使用 H5 壳。

> **非官方声明**：本项目由学生个人开发，与江苏商贸职业学院、正方教务均无隶属或合作关系。数据以学校教务系统为准，账号密码只保存在本机。

## 功能

### 课表
- 周视图：周一至周日 × 1-12 节，当前周高亮对应的课程
- ◀ ▶ 切换周次；「我的」里可以调整当前周
- 课程块显示课名与教室
- 教务同步：填学号密码 → 自动登录门户（WebVPN / CAS）→ 跳转课表页 → 抓取课程（课名、教师、教室、周次、节次）→ 保存本机

### 日程
- 今天：按节次排序的今日课程
- 本周：本周全部课程列表

### 我的
- 教务账号（学号 / 密码）
- 登录并同步课表 / 重新同步
- 周次调整
- 版本与开源仓库

## 下载安装（任何人都可以下）

- **全部版本**：https://github.com/xinxinyy735/shangmao/releases
- **最新版 v2.11.0**：[Android APK](https://github.com/xinxinyy735/shangmao/releases/download/v2.11.0/Tgu-Shangmao-2.11.0-debug.apk) · [iOS IPA](https://github.com/xinxinyy735/shangmao/releases/download/v2.11.0/ShangmaoAssistant-unsigned-2.11.0.ipa)

| 平台 | 文件 | 说明 |
|---|---|---|
| Android | `Tgu-Shangmao-2.11.0-debug.apk` | 直接安装（Android 6.0+） |
| iOS | `ShangmaoAssistant-unsigned-2.11.0.ipa` | 未签名，Sideloadly / AltStore 用 Apple ID 自签名安装 |

## 使用步骤

1. 打开 App →「我的」
2. 填学号和密码（只存本机），点「登录并同步课表」
3. 弹出的 WebView 会自动填表并登录学校门户，跳到课表页后自动抓取并返回
4. 「课程」页查看周课表，「日程」页查看今日与本周课程

## 构建

- Android：`cd android && gradle :app:assembleDebug`（JDK 17 + Android SDK 34）
- iOS：`cd ios/ShangmaoAssistant && xcodegen generate && xcodebuild ...`（macOS / Xcode）
- CI：`.github/workflows/android-build.yml`（ubuntu）、`.github/workflows/ios-build.yml`（macos-15）
- 发布：打 tag（如 `v2.0.0`）或手动运行 `.github/workflows/release.yml`，自动编译 APK + IPA 并挂到 Releases

详见 [BUILD.md](BUILD.md)。

## 开源协议

[MIT](LICENSE) · 第三方组件见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)

## 参考与致谢

- [gulijushi-svg/nishi](https://github.com/gulijushi-svg/nishi) —— 原生 Android（Kotlin + Compose）/ iOS（SwiftUI + SwiftPM core）的工程结构与写法参考（MIT）

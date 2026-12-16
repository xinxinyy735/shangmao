# 商贸助手 · iOS

江苏商贸职业学院校园生活助手（非官方）的 iOS 客户端。SwiftUI + WKWebView 外壳，界面复用同一份 `tgu-h5` 单文件 H5。

> **非官方声明**：本项目为学生个人开发的第三方客户端，与江苏商贸职业学院、正方教务、超星学习通、胖乖生活（企鹅科技）均无隶属或合作关系。各服务的数据以官方系统为准。账号密码只保存在本机 Keychain，不会上传到任何第三方服务器。

## 目录

```
ios/ShangmaoAssistant/
  project.yml                  XcodeGen 工程描述
  ShangmaoAssistant/
    App.swift                  入口 + AppModel
    WebShell.swift             WKWebView 外壳 + TguNative 消息处理
    Bridge.swift               H5 → 原生的 JS 垫片
    PortalView.swift           门户/教务 WebView：自动登录 → 跳课表 → 抓数据
    Creds.swift                Keychain 存账号密码
    Logger.swift               运行日志
    Notifier.swift             本地通知
    Reporter.swift             加密问题报告
    Resources/                 index.html（tgu-h5 构建产物）、hook.js、extract.js、logo
    Assets.xcassets/           App 图标
```

## 构建（GitHub Actions，无需 Mac）

仓库自带 `.github/workflows/ios-build.yml`：在 macOS runner 上 `xcodegen generate` → `xcodebuild`（不签名）→ 打包未签名 ipa，产物在 Actions 的 Artifacts 里。

本地有 Mac 时：

```bash
brew install xcodegen
cd ios/ShangmaoAssistant
xcodegen generate
open ShangmaoAssistant.xcodeproj
```

## 安装未签名 ipa

未签名 ipa 不能直接安装，用 Sideloadly / AltStore 以 Apple ID 重签后安装（免费账号 7 天有效）。

## 课表同步

首次点「同步课表」会弹窗收学工号和密码（只存 Keychain），随后在 WKWebView 里走门户 → CAS 登录 → 教务课表页，由 `extract.js` 解析并回传给 H5 的 `window.TguSync`。

## 开源协议

[MIT](LICENSE)

## 参考与致谢

- [gulijushi-svg/nishi](https://github.com/gulijushi-svg/nishi) —— 同类型校园 App 的 iOS/Android 工程结构、开源方式（MIT）
- [xingchentye/PangGuaiReCore](https://github.com/xingchentye/PangGuaiReCore) —— 胖乖生活协议签名 / 请求头
- [Night-stars-1/wash](https://github.com/Night-stars-1/wash) —— 胖乖客户端实现参考

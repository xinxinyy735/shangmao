# 商贸助手 · iOS（独立工程）

这是 Android 版的**另起一套工程**，和 `android/` 没有任何编译期依赖：
Swift + WKWebView 壳，界面复用 `tgu-h5` 的构建产物（H5 单文件），原生只做 H5 做不了的事。

> ⚠️ 当前开发机是 Windows，**没有 Xcode，所以这份工程没有编译过**。
> 代码是按 macOS 上的 Xcode 15 / iOS 15+ 写的，需要你在 Mac 上跑一遍 `xcodegen` + `xcodebuild` 才能出 .app/.ipa。
> 首次编译大概率会有几个小错（API 名字、可选值解包），按 Xcode 提示改即可；我这边无法替你验证运行效果。

## 目录

```
ios/ShangmaoAssistant/
├── project.yml                     # XcodeGen 工程描述（推荐）
├── README.md
└── ShangmaoAssistant/
    ├── App.swift                   # 入口 + AppModel（昵称/版本）
    ├── WebShell.swift              # WKWebView 外壳 + TguNative 消息处理
    ├── Bridge.swift                # H5 ↔ 原生的 JS 垫片（替代 addJavascriptInterface）
    ├── PortalView.swift            # 门户/教务 WebView：自动登录 → 跳课表 → 抽数据
    ├── Creds.swift                 # Keychain 存账号密码
    ├── Logger.swift                # 运行日志 + 崩溃日志（保留 3 天）
    ├── Notifier.swift              # 本地通知（上课提醒）
    ├── Reporter.swift              # 加密报告（TguReport v2，与安卓同格式）
    ├── Info.plist
    └── Resources/
        ├── index.html              # tgu-h5 构建产物（由 build-ios-h5.ps1 同步）
        ├── hook.js / extract.js    # 与安卓共用同一份解析脚本
        └── app-logo.png / school-logo.png
```

## 怎么在 Mac 上跑起来

```bash
# 1. 装 XcodeGen（一次性）
brew install xcodegen

# 2. 生成工程
cd ios/ShangmaoAssistant
xcodegen generate

# 3. 打开
open ShangmaoAssistant.xcodeproj
```

然后在 Xcode 里：

1. Target → Signing & Capabilities → 选自己的 Team（免费 Apple ID 也行，7 天有效）；
2. 模拟器直接 Run；真机需要在「设置 → 通用 → VPN与设备管理」里信任开发者证书；
3. 想出 ipa：`xcodebuild -scheme ShangmaoAssistant -configuration Release -archivePath build/app.xcarchive archive`。

## 不在 Mac 上也能做的部分（Windows 侧）

H5 改了之后，把最新构建同步进 iOS 资源目录：

```powershell
powershell -File tools/build-ios-h5.ps1
```

它会跑 `tgu-h5` 的 `build.mjs`，然后把 `dist/tgu-h5.html` 复制成
`ios/ShangmaoAssistant/ShangmaoAssistant/Resources/index.html`，同时同步两个 logo 和 `hook.js`/`extract.js`。

## 功能对照

| 功能 | Android | iOS 现状 |
|---|---|---|
| 界面（课程/日程/宿舍/生活/我的） | H5 | ✅ 同一份 H5 |
| 课表抓取 | WebLoginActivity + tap 点击导航 | ✅ WebView + extract.js，自动登录、自动跳 `xskb_list.do`、失败自动推进/重试 |
| 宿舍卫生抓取 | 同上（走门户 → 学生服务） | ⚠️ 只做了「直接抽当前页」，没移植 tap.js 的菜单点按；需要手动点进宿舍卫生页后它会自动识别 |
| 宿舍报修直达 | 自动点 5 级菜单 | ❌ 未移植（依赖 tap.js 的坐标/JS 点击链） |
| 换 Logo | 相册 → 原生裁剪页（缩放/拖动） | ✅ 相册选图（系统 PHPicker）+ 居中方形裁剪，缩放拖动可后续加 |
| 账号密码 | EncryptedSharedPreferences | ✅ Keychain |
| 上课提醒 | AlarmManager + 通知 | ✅ UNCalendarNotificationTrigger（最多 40 条，7 天循环） |
| 后台常驻 | 电池白名单 + 前台服务 | iOS 无此概念，H5 里那行直接显示已允许 |
| 问题报告 | RSA 公钥加密 → `Yxin助手/问题报告` | ✅ 同样的 TGURPT2 格式，**同一个 TguDecrypt.exe 能解** |
| 日志 | `Yxin助手/日志存放`（3 天） | ✅ `Documents/logs/`（3 天，run-*/crash-* 各留 3 份），可在「文件」App 里看到 |
| 取件码直达 | scheme 唤起淘宝/拼多多/菜鸟 | ⚠️ 未做（iOS 需要逐个 app 的 URL Scheme + 白名单，且被限制） |

## 和安卓共用什么

- **H5 单文件**：`index.html`（155 KB）原样打包，`loadFileURL` 加载；
- **hook.js / extract.js**：同一份源码，保证解析规则一致；
- **报告格式**：TGURPT2（RSA-2048 公钥 + AES-256-CBC + HMAC-SHA256），
  iOS 侧只有公钥，所以 iOS 生成的报告同样只有开发者的 `TguDecrypt.exe` 能解开。

## 已知待办

1. 在 Mac 上编译通过（我这边没法验证）；
2. 宿舍报修的自动点按（把 `tap.js` 的 `navTodo` 队列翻成 Swift 或直接注入 H5 版的点击逻辑）；
3. 头像裁剪的「双指缩放/拖动」界面（iOS 现在只做居中裁方）；
4. 取件码 scheme 跳转；
5. App 图标 / 启动页（现在是默认空白，需要 1024×1024 的 AppIcon）。

## 备注

- Bundle ID 默认 `cn.tgu.shangmao`，和安卓的 `cn.tgu.schedule.Yxin` 不冲突，两台设备可以同时装；
- `Info.plist` 开了 `NSAllowsArbitraryLoads`（学校门户是 https，但 WebVPN 偶有 http 资源），上架 App Store 会被问，自用无碍；
- 没有写任何解密逻辑：`Reporter.swift` 里只有 `SecKeyCreateEncryptedData`。

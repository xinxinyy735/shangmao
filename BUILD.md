# 构建

## Android（Kotlin + Jetpack Compose）

环境：JDK 17、Android SDK（ANDROID_HOME，platform 34 + build-tools）

```bash
cd android
gradle :app:assembleDebug
```

产物：`android/app/build/outputs/apk/debug/app-debug.apk`

- 包名 `cn.tgu.schedule.Yxin`，versionName 2.0.0（versionCode 180）
- CI：`.github/workflows/android-build.yml`（ubuntu-latest，Gradle 8.7，JDK 17）

## iOS（SwiftUI + 本地 Swift Package）

需要 macOS + Xcode 15+：

```bash
brew install xcodegen
cd ios/ShangmaoAssistant
xcodegen generate
xcodebuild -project ShangmaoAssistant.xcodeproj -scheme ShangmaoAssistant \
  -configuration Release -sdk iphoneos -destination 'generic/platform=iOS' \
  -derivedDataPath build CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO build
```

打包未签名 ipa：

```bash
APP=build/Build/Products/Release-iphoneos/ShangmaoAssistant.app
mkdir -p Payload && cp -R "$APP" Payload/
zip -qry ShangmaoAssistant-unsigned.ipa Payload
```

- 工程依赖本地 Swift Package `ios/ShangmaoCore`（课程模型与解析）
- CI：`.github/workflows/ios-build.yml`（macos-15）

## 取数说明

- 登录：`LoginScreen`（iOS WKWebView）/ `LoginActivity`（Android WebView）走学校门户，自动填表
- 登录后跳转教务课表页 `jsxsd/sso.jsp?jumpUrl=/xskb/xskb_list.do`
- 页面加载完成后注入 `extract.js` 解析出 JSON，原生代码解析课程并保存

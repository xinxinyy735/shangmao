# 构建商贸助手

## Android

环境：JDK 17、Android SDK（`ANDROID_HOME` / `ANDROID_SDK_ROOT`，含 build-tools 与 platform 34+）、Node.js 18+。

```bash
node tgu-h5/build.mjs
cp tgu-h5/dist/tgu-h5.html android/app/src/main/assets/www/index.html
bash tools/build-apk.sh
```

Windows：

```powershell
node tgu-h5/build.mjs
Copy-Item tgu-h5\dist\tgu-h5.html android\app\src\main\assets\www\index.html -Force
powershell -File tools\build-apk.ps1
```

产物：`android/Tgu-Shangmao-1.83.0-debug.apk`

- 签名：`android/signing/tgu-debug.jks` 不随仓库分发，脚本会用 `keytool` 自动生成调试证书（密码 `android`，仅调试用）
- 二维码：`android/libs/zxing-core-3.5.3.jar`（Apache-2.0）参与 javac / d8

CI：`.github/workflows/android-build.yml`（ubuntu-latest，用 runner 预装 Android SDK）→ Artifact `Tgu-Shangmao-debug`

## iOS

需要 macOS + Xcode 15+（或 GitHub Actions macOS runner）：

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

CI：`.github/workflows/ios-build.yml`（macos-15 runner）→ Artifact `ShangmaoAssistant-unsigned`

> macOS runner 有时容量紧张会排队，workflow 支持在 Actions 页面手动 Re-run。
> IPA 未签名，需用 Sideloadly / AltStore 以自己的 Apple ID 重签后安装。

## 版本号

- Android：`tools/build-apk.sh` 中 `--version-code 179 --version-name "1.83.0"`（`build-apk.ps1` 同步）
- iOS：`ios/ShangmaoAssistant/project.yml` 的 `MARKETING_VERSION` / `CURRENT_PROJECT_VERSION`

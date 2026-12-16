# 用自己的签名，在 GitHub 上编译出可安装的 ipa

这套流程的唯一目标：**你在 Windows 上点几下，GitHub 的 Mac 帮你编译并签名，产出一个能直接装进 iPhone 的 ipa。**

我这边（Windows）能做的部分都做完了：工程、CI 工作流、签名脚本、文档。
剩下两步必须由你操作，因为它们涉及**你的 GitHub 账号**和**你的签名私钥**——这两样我没有，也不该有。

---

## 第 1 步：把工程放到 GitHub 私有仓库

仓库里已经有现成的目录结构（`.github/workflows` 也在里面），**不要在网页上单个建文件**，直接整包上传：

1. GitHub → New repository → 名字 `shangmao-ios` → **Private** → Create；
2. 解压 `ShangmaoAssistant-iOS.zip`；
3. 仓库页 → **Add file → Upload files** → 把解压出来的 `ios/` 和 `.github/` 两个目录拖进去 → Commit；
   - 如果拖 `ios` 外层目录不方便，就把 zip 里的内容（`ios`、`.github`、`tools`）整个拖进去；
4. 确认仓库里能看到 `.github/workflows/ios-build-signed.yml`。

> 也可以用 GitHub Desktop（Windows 版）→ Add local repository → 选解压目录 → Publish repository → 勾 Private。

---

## 第 2 步：把你的签名塞进 Secrets

### 2.1 先准备三个文件/值（在你有证书的那台 Mac 上）

| 东西 | 怎么拿 |
|---|---|
| `cert.p12` | 钥匙串访问 → 「我的证书」→ 找到 `Apple Distribution: xxx` 或 `Apple Development: xxx` → 右键导出 → 存成 `.p12`，设个密码 |
| `profile.mobileprovision` | [developer.apple.com](https://developer.apple.com/account/resources/profiles) → 下载对应 App ID 的 Provisioning Profile |
| `PROFILE_SPECIFIER` | 描述文件的 **Name**（不是文件名）——用文本编辑器打开 `.mobileprovision`，搜 `<key>Name</key>` 下面那串 |

还需要：`TEAM_ID`（[Membership](https://developer.apple.com/account/#/membership) 页面上的 10 位 ID）、`BUNDLE_ID`（`cn.tgu.shangmao`，或你自己在 App ID 里建的那个，**必须和描述文件一致**）。

### 2.2 转成 base64

Windows PowerShell：

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("C:\path\cert.p12"))      > cert.b64
[Convert]::ToBase64String([IO.File]::ReadAllBytes("C:\path\profile.mobileprovision")) > profile.b64
```

macOS：

```bash
base64 -i cert.p12 -o cert.b64
base64 -i profile.mobileprovision -o profile.b64
```

### 2.3 加到仓库 Secrets

仓库 → **Settings → Secrets and variables → Actions → New repository secret**，逐个加：

| Secret 名 | 值 |
|---|---|
| `TEAM_ID` | 你的 10 位 Team ID |
| `BUNDLE_ID` | `cn.tgu.shangmao` |
| `PROFILE_SPECIFIER` | 描述文件的 Name |
| `EXPORT_METHOD` | `ad-hoc`（设备已加进描述文件）/ `development` / `enterprise` |
| `CERT_P12_BASE64` | cert.b64 的全部内容（一行，很长） |
| `CERT_PASSWORD` | 导出 p12 时设的密码 |
| `PROFILE_BASE64` | profile.b64 的全部内容 |
| `KEYCHAIN_PASSWORD` | 随便写，比如 `tgu-ci-2026`（CI 内部临时用） |

---

## 第 3 步：跑起来

仓库 → **Actions** → 左边 **iOS build (signed ipa)** → **Run workflow** → 等 8–15 分钟。

- 成功：页面底部 **Artifacts → ShangmaoAssistant-signed**，下载解压就是 `ShangmaoAssistant.ipa`；
- 失败：**Artifacts → ios-signed-build-log**，把日志发我，我改代码。

装到手机：

- **ad-hoc / development**：把 ipa 用 Sideloadly / Apple Configurator / 爱思助手直接装（设备 UDID 必须在描述文件里）；
- **enterprise**：放到你的分发页，手机 Safari 打开点安装；
- **app-store**：传 App Store Connect 走 TestFlight。

---

## 如果你用的是「签名服务」（熊猫签/超级签/企业签）

那更简单：跑 **iOS build (unsigned ipa)** 那个工作流，拿**未签名** ipa，
直接上传到签名服务平台，平台用自己的证书重签后给你安装链接。
这种情况**不需要**配上面那 8 个 Secret。

---

## 我为什么不能替你点这两步

- 发布仓库要你的 GitHub 账号（我这边没有 `git`/`gh`，也没有你的 token）；
- 签名要你的私钥 `.p12`——**任何情况下都不要把 p12 和密码发给我**，只放进 GitHub 的 Secrets 里，加密存储、只有 CI 能读。

我能做的是：你把 CI 日志贴给我，我把编译错误改到通过；或者你把「第 3 步」跑出来的报错截图发我，我逐行对。

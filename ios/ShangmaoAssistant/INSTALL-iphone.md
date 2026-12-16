# 怎么把商贸助手装到 iPhone 上

苹果不允许「下一个文件就装」：iOS 上每个 App 都必须用 **Apple 的证书签名**，且这台设备的 UDID 要在描述文件里。
所以从 Windows 出发有两条现实路径，都不需要买 688 元的开发者账号。

---

## 路线 A：GitHub Actions 编译 + Sideloadly 签名安装（推荐，免费）

**能出真 ipa，能装到手机上，7 天有效（免费账号），到期重签一次。**

### 1. 让云端 macOS 编译出 ipa

1. 把整个仓库推到 GitHub（私有仓库也行）；
2. 打开仓库 → **Actions** → 左边选 **iOS build (unsigned ipa)** → 右边 **Run workflow**；
3. 等 5–10 分钟，跑完在页面底部 **Artifacts** 下载 `ShangmaoAssistant-unsigned.zip`，解压得 `ShangmaoAssistant-unsigned.ipa`。

> 这个 ipa 是**未签名**的，直接点装会失败——签名在下一步用你自己的 Apple ID 做。

### 2. 在 Windows 上签名并装进手机

1. 下载 [Sideloadly](https://sideloadly.io/)（Windows 版，免安装）；
2. iPhone 用数据线连电脑，手机上点「信任这台电脑」；
3. Sideloadly 里：
   - **IPA**：选上一步的 `.ipa`
   - **Apple ID**：填你的 Apple ID（建议用备用账号 / App 专用密码）
   - **Device**：选你的 iPhone
   - 点 **Start**，输入 Apple ID 密码；
4. 手机上：设置 → 通用 → VPN与设备管理 → 开发者应用 → 信任你的 Apple ID；
5. 回桌面点开「商贸助手」即可。

**注意**：
- 免费 Apple ID 签的 App **7 天过期**，过期后重新点 Start 再签一次（数据不丢）；
- 每台设备最多同时有 3 个自签 App；
- 想永久不过期需要 99 美元/年的开发者账号，或者用 AltStore 自动续签（电脑上常驻 AltServer）。

### 3. 首次打开要做的事

- 允许通知（上课提醒要用）；
- 「我的 → 存储权限」在 iOS 上无意义，日志/报告在 App 的 **文件 App → 我的 iPhone → 商贸助手** 里；
- 「我的 → 换 Logo」会调系统相册。

---

## 路线 B：找一台 Mac（或用云 Mac）本地编译

最快的一次性验证方式，云 Mac 按小时租（MacinCloud、MacStadium，约 $1/小时）。

```bash
# 在 Mac 上
git clone <你的仓库>
cd 仓库目录
brew install xcodegen
bash tools/make-ipa.sh          # 产出 artifacts/ShangmaoAssistant-unsigned.ipa
```

想直接装到手机而不用 Sideloadly，就在 Xcode 里：

```bash
cd ios/ShangmaoAssistant
xcodegen generate
open ShangmaoAssistant.xcodeproj
```

Xcode → Target → **Signing & Capabilities** → Team 选你的 Apple ID → 选中你的 iPhone → **Run**。
Xcode 会自动签名并装进手机（同样 7 天有效期，除非付费账号）。

---

## 路线 C：不想折腾签名，用 PWA（今天就能在 iPhone 上用）

iOS 15+ 支持「添加到主屏幕」，可以当 App 用（不含推送、不含后台）。

- 把 `tgu-h5/dist/tgu-h5.html` 放到任意 **HTTPS** 静态托管（GitHub Pages / Vercel / Cloudflare Pages）；
- iPhone Safari 打开那个地址 → 分享 → **添加到主屏幕**；
- 缺点：抓课表得靠门户页面自己登录（没有原生自动登录），提醒只有前台。

要的话我可以把 H5 打包成 PWA（加 manifest + service worker + 安全区适配），你说一声。

---

## 常见问题

| 现象 | 原因 / 处理 |
|---|---|
| Sideloadly 报 `Provision.cpp:150` | Apple ID 密码错，或需要 App 专用密码（appleid.apple.com 生成） |
| 安装后图标是空白 | 工程还没放 AppIcon（1024×1024），不影响运行 |
| 打开闪退 | 把 Xcode 控制台 / 崩溃日志发我；或用 CI 的 `ios-build-log` 看编译警告 |
| 7 天后打不开 | 免费证书过期，重新签一次 |
| 想改图标/名字 | 改 `ios/ShangmaoAssistant/project.yml` 里的 `CFBundleDisplayName` 和 Assets |

# nishi 对照与可移植性说明

对照仓库：[gulijushi-svg/nishi](https://github.com/gulijushi-svg/nishi)（MIT）

## nishi 的实现形态

| 模块 | nishi 做法 | 商贸助手现状 |
|---|---|---|
| Android | 原生 Kotlin + Jetpack Compose，Gradle 工程，带单测 / Demo 变体 | Java + WebView 壳（同一份 H5）；已加 GitHub Actions 构建 |
| iOS | 原生 SwiftUI + SwiftPM 核心库 `NishiCore` | SwiftUI + WKWebView 壳；已加 GitHub Actions 未签名 ipa 构建 |
| 课表获取 | 教务系统为「新正方」`jwglxt`：原生 HTTP 登录（RSA 加密密码）→ JSON 接口 `kbcx/xskbcx_cxXsgrkb.html?gnmkdm=N2151` → 解析 `kbList` | 教务为「老正方」`jsxsd`：WebView 走门户 WebVPN/CAS 登录 → 打开 `xskb_list.do` → `extract.js` 解析 HTML 表格 |

## 课表获取方法能否移植

结论：**nishi 的核心取课表链路不能直接搬**。

| 维度 | nishi | 江苏商贸教务 |
|---|---|---|
| 教务版本 | 新正方 `jwglxt` | 老正方 `jsxsd`（`jwglqz.jsbc.edu.cn/jsxsd/`） |
| 登录 | `xtgl/login_slogin.html` 表单 + `csrftoken` + RSA 公钥加密密码 | 门户 WebVPN → CAS 统一身份认证（WebView 自动填表） |
| 课表数据 | JSON：`kbcx/xskbcx_cxXsgrkb.html` | HTML 页面：`jsxsd/xskb/xskb_list.do` |
| 学期参数 | `xnm`（学年码）+ `xqm` | 页面内学期下拉 + `xnxq` 查询参数 |

尝试访问 nishi 的 JSON 接口（`https://jwglqz.jsbc.edu.cn/jwglxt/kbcx/xskbcx_cxXsgrkb.html?gnmkdm=N2151`）返回 **412**（与 `jsxsd` 路径同样被 WAF 拦，未登录下无 JSON 数据），说明该教务系统不提供这套 `jwglxt` 接口；且它是不同版本的教务，账号体系也走门户 CAS。

因此商贸助手仍采用：

1. WebView 打开门户 → 自动填学工号/密码 → CAS 登录
2. 跳转 `jsxsd/sso.jsp?jumpUrl=/xskb/xskb_list.do`
3. `extract.js` 解析课表 HTML（支持 02~03~04~05小节、第N周(全部)、多课同格 `-----` 分隔、colspan 对齐）
4. 结果经 `window.TguSync` 回传 H5 保存

## 已从 nishi 借鉴的部分

- **工程组织**：单仓库同时放 Android、iOS、共享 H5、`.github/workflows`、README/BUILD/LICENSE/THIRD_PARTY_NOTICES，GitHub Actions 产出安装包
- **iOS 首次同步收凭证**：仿 `LoginActivity` / 原生登录思路，iOS 首次同步弹窗收学工号密码存 Keychain，再进 WebView 自动填表（这是之前 iOS 课表抓不到数据的根因）
- **自动填表重试**：每页尝试，成功才标记，和 nishi 的客户端登录重试思路一致
- **开源规范**：MIT 协议、非官方声明、README 以功能与用法为主

## 仍待移植（后续版本）

- iOS 端洗衣（胖乖）扫码 / 下单 / 支付（目前为占位提示）
- iOS 端刷课（目前为占位提示）
- 原生 UI 化（nishi 用 Compose/SwiftUI 重写了全部界面，商贸助手仍为 H5 壳）

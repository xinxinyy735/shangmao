# Tgu 手机版 · H5

课表 / 日程 / 学习 / 通知，一个网页全部搞定，离线可用，数据只存在浏览器 `localStorage` 里。

```
tgu-h5/
├─ index.html            入口（引用下面 4 个文件）
├─ assets/
│  ├─ app.css            样式（浅色 + 深色自动）
│  ├─ logic.js           纯逻辑：周次、节次、下一节课、倒计时、绩点（可单测）
│  ├─ data.js            学期 / 节次配置（课表默认为空，靠「抓取」写入）
│  └─ app.js             界面与交互
├─ dist/tgu-h5.html      ★ 单文件版，发到手机直接打开
├─ manifest.webmanifest  PWA：可「添加到主屏幕」
├─ sw.js                 离线缓存（http/https 下生效）
├─ test/logic.test.mjs   12 组断言
└─ build.mjs             把 4 个文件内联成单文件
```

## 手机上怎么用

**最快**：把 `dist/tgu-h5.html` 发到手机（微信文件传输 / QQ / 数据线都行），用浏览器打开。

**像 App 一样**（有图标、全屏、离线）：

```bash
cd tgu-h5
python -m http.server 8080      # 或 npx serve .
```

手机和电脑连同一个 Wi-Fi，用手机浏览器访问 `http://电脑IP:8080`，Safari 点「分享 → 添加到主屏幕」，Chrome 点「⋮ → 添加到主屏幕」。
必须用 http(s) 打开，`file://` 下浏览器不给装 PWA、也不给发通知。

> 想要真正的安装包（APK）看 `../android/`，那是同一个界面的 WebView 壳。

## 数据怎么改

界面里能改的，都在「我的」里：

- **数据导入 / 导出**：整份 JSON 可以直接复制备份、粘贴覆盖
- **学期设置**：第 1 周周一、总周数、昵称、学校、学号
- **课程**：课表格子里点任意一节 → 编辑 / 删除；右上角 `+` → 添加课程

JSON 里一门课长这样：

```json
{
  "name": "概率论与数理统计",
  "teacher": "谢菲",
  "room": "第二公共教学楼A103",
  "day": 2,
  "start": 1,
  "end": 2,
  "weeks": [1, 16],
  "color": "leaf"
}
```

`day` 1=周一…7=周日，`start`/`end` 是节次，`weeks` 是起止教学周。只改课表的话，最少给 `name / day / start / end`。

## 已知边界（别踩坑）

- **网页版不代登录教务系统。** 浏览器跨域拿不到学校 CAS（WebVPN + 跨域 + 证书），硬做只能把账号密码交给中转服务器——这正是不能做的。
  Android 版走的是另一条路：用系统 WebView 直接打开学校登录页，密码在学校自己的页面里输入，App 不读不存（见 `../android/`）。
- **通知只在页面打开时弹。** 浏览器后台不给定时通知，要么装成 PWA 用系统推送（要服务端），要么用原生壳。
- **天气没接。** 只显示城市，不假装有实时天气。
- **节次时间没编。** 正方的课表只给「第几节」，没给上下课时间，所以界面只显示节次；
  知道学校作息后，把时间填进 `data.js` 的 `periods` 就会显示时间、算倒计时。

## 开发

```bash
node build.mjs                 # 生成 dist/tgu-h5.html
node test/logic.test.mjs       # 逻辑断言（周次/节次/下一节课/绩点）
node ../tools/shot.mjs "file:///.../dist/tgu-h5.html" "m-"   # 无头浏览器截图
```

页面支持深链，方便调试和分享某一屏：`?tab=agenda&week=13&study=score&sheet=notify`。

## 许可与来源

界面参考 **Tgu 1.7.0**（原作者 **RachelDing**，GitHub `@f3ngka0-youwu` 提供开源帮助）。
本目录是按截图重写的独立实现，**不含原程序代码**，与原作者、天津工业大学均无隶属关系。
如果原项目采用 MIT / Apache 等许可，二次分发时请保留原作者署名。

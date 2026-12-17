# 商贸助手

江苏商贸职业学院校园生活助手（非官方）。Android / iOS 双端，共用一套 H5 界面，两端都提供安装包。

> **非官方声明**：本项目由学生个人开发，与江苏商贸职业学院、正方教务、超星学习通、胖乖生活（企鹅科技）均无隶属或合作关系。数据以官方系统为准；账号密码只保存在本机，不会上传到第三方服务器。

## 界面

| 课表 | 学习 | 生活 | 我的 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/course.png" width="180"> | <img src="docs/screenshots/study.png" width="180"> | <img src="docs/screenshots/life.png" width="180"> | <img src="docs/screenshots/me.png" width="180"> |

## 功能

### 课表
- 教务课表同步：打开门户登录一次，自动跳课表并把课程、周次、教室、老师抓下来
- 周次视图：上一周 / 下一周 / 回到本周，顶部显示「第 N 周」
- 同一格多门课分段显示；单周、双周、指定周次都按实际周次显示
- 今日课程、下一节课、上课时间与倒计时

### 学习
- 学习通课程列表、任务点进度、通知（作业 / 考试 / 成绩提醒）
- 自动刷课：点「自动刷」后台执行，进度实时显示；已完成的课程标记「已完成」不再刷
- 撞到学习通图形验证码时自动识别（可用自己的阿里云 key），识别失败会弹验证页手动过

### 生活
- 宿舍卫生：显示最新得分与全部记录（默认折叠）
- 洗衣（胖乖）：用手机号登录，**扫码**或贴机器码查设备，看空闲 / 使用中 / 剩余时间，选套餐下单、支付、洗完通知
- 一卡通、图书馆、快递取件码入口

### 我的
- 账号、缓存与导入导出、深浅玻璃效果、换上喜欢的 Logo
- 关于页：官方抖音群、关注作者获取新包
- 问题报告：导出加密报告方便排查

## 安装包

GitHub Releases 里放两端安装包：

| 平台 | 文件 | 说明 |
|---|---|---|
| Android | [Tgu-Shangmao-1.83.0-debug.apk](https://github.com/xinxinyy735/shangmao/releases/download/v1.83.0/Tgu-Shangmao-1.83.0-debug.apk) | 直接安装（最低 Android 6.0 / API 23，原 tgu 签名） |
| iOS | [ShangmaoAssistant-unsigned-1.83.0.ipa](https://github.com/xinxinyy735/shangmao/releases/download/v1.83.0/ShangmaoAssistant-unsigned-1.83.0.ipa) | 未签名，用 Sideloadly / AltStore 以自己的 Apple ID 重签后安装（免费账号 7 天） |

## 使用

### Android
1. 安装 APK 打开，首次进入填学工号密码（存在本机加密存储）
2. 课程页右上「同步」抓课表
3. 学习页可登录学习通、刷课；生活页可抓宿舍卫生、登录胖乖洗衣

### iOS
1. 用 Sideloadly / AltStore 重签 IPA 后安装，手机上信任开发者证书
2. 打开后和 Android 一样的界面；**首次点「同步课表」会弹窗要学工号和密码**（只存 Keychain）
3. iOS 端扫码/刷课在部分版本上走占位提示，后续版本接入

## 构建

见 [BUILD.md](BUILD.md)：

- Android：`bash tools/build-apk.sh`（Linux/CI）或 `powershell -File tools/build-apk.ps1`（Windows）
- iOS：GitHub Actions `macos-15` runner 上 `xcodegen generate` + `xcodebuild`，产物为未签名 ipa

CI 工作流：

- `.github/workflows/android-build.yml` → ubuntu-latest 构建 debug APK
- `.github/workflows/ios-build.yml` → macos-15 构建未签名 ipa

## 开源协议

[MIT](LICENSE) · 第三方组件见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)

## 参考与致谢

- [gulijushi-svg/nishi](https://github.com/gulijushi-svg/nishi) —— 同类型校园 App，开源结构和工程组织参考（MIT）
- [xingchentye/PangGuaiReCore](https://github.com/xingchentye/PangGuaiReCore) —— 胖乖生活协议 v1.151.1 签名与请求头
- [Night-stars-1/wash](https://github.com/Night-stars-1/wash) —— 胖乖客户端实现参考
- [zxing](https://github.com/zxing/zxing) —— 二维码解码（Apache-2.0）

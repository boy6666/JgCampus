# JgCampus · 嘉庚校园

厦门大学嘉庚学院校园教务助手（Android）。客户端直连校内系统，无自建服务器、无埋点、无统计。

> ⚠️ **学生个人项目，非学校官方**。仅供学习与个人效率使用。

## 免责与隐私

- 凭据仅保存在本机（Android Keystore / EncryptedSharedPreferences），不上传任何第三方服务器；
- 数据只读：**不代提交选课、不代评教、不代充任何费用、不自动签到**；
- 所有教务接口为校内网地址，校外网络不可用；
- 若接口随学校系统改版失效，需更新解析层。

## 功能

**已实现（v0.2.0）**

- 🔐 教务扫码登录（微信扫码，60s 倒计时自动换码）+ 账密登录兜底
- 📅 个人课表：周视图、单双周、撞课高亮、隐藏课程、离线缓存
- 📝 考试安排 + 倒计时
- 📊 成绩查询
- 🔄 每日同步（当天首次打开自动拉取课表/考试/成绩）

**规划中**

- 调停补课实时提醒、桌面小组件、空教室查询、电费查询、工具箱

## 构建

- Android Studio 打开本项目根目录（JDK 21 / AGP 9+）
- `./gradlew :app:assembleDebug` 或直接 Run

## 技术栈

Kotlin 2.4 · Jetpack Compose（BOM 2026.11）· OkHttp 5 · Jsoup · DataStore ·
security-crypto · ZXing · [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) · Miuix

## 许可

[Apache License 2.0](LICENSE)。本项目包含移植自
[GzmtuView](https://github.com/HZzzHe/GzmtuView)（Apache 2.0）的 UI 组件与数据层工具，详见 [NOTICE](NOTICE)。

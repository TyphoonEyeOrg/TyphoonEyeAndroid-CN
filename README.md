# 台风眼 · 中国大陆版

[![Build](https://github.com/TyphoonEyeOrg/TyphoonEyeAndroid-CN/actions/workflows/build.yml/badge.svg)](https://github.com/TyphoonEyeOrg/TyphoonEyeAndroid-CN/actions/workflows/build.yml)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7F52FF.svg?logo=kotlin)](https://kotlinlang.org/)
[![Android](https://img.shields.io/badge/API-29%2B-3DDC84.svg?logo=android)](https://developer.android.com/)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)

中文 | [English](#english)

**台风眼（TyphoonEye CN）** 是 [TyphoonEye](https://github.com/TyphoonEyeOrg/TyphoonEyeAndroid) 的中国大陆版本：西北太平洋及南海台风实时路径、风圈、中央气象台预报与台风预警。首页参照 **HyperOS 天气** 设计，背景是根据台风实况实时演算的动态天空；二级页面使用 [miuix](https://github.com/compose-miuix-ui/miuix)（HyperOS 风格 Compose 组件）。

> **免责声明：** 本应用为第三方开源客户端，**不是**任何气象机构的官方产品，与小米 / HyperOS 无关。防灾避险请以中央气象台、当地气象部门发布的预警信号和当地人民政府的指令为准。

## 截图

| 台风天空 | 详情卡片 | 无台风时 |
|:---:|:---:|:---:|
| <img src="docs/screenshots/home-storm.jpg" width="240"> | <img src="docs/screenshots/home-details.jpg" width="240"> | <img src="docs/screenshots/home-calm.jpg" width="240"> |
| **台风列表** | **预警** | **设置** |
| <img src="docs/screenshots/storm-list.jpg" width="240"> | <img src="docs/screenshots/alerts.jpg" width="240"> | <img src="docs/screenshots/settings.jpg" width="240"> |

## 功能

- **HyperOS 天气式首页**：每个活跃台风是一页，左右滑动切换；大号「15级」、路径预报曲线（实线实况 / 虚线预报）、逐日强度条、移动罗盘、中心气压仪表、风圈同心圆、强度趋势、距您、生命史。
- **天气模拟系统**：雨量、雨丝倾斜、云速、阵风、雷暴频率由台风强度与移向演算；按台风中心太阳高度角呈现白天、晨昏与夜晚；雨丝随手机倾斜。
- **高德底图路径图**：GCJ-02 坐标转换，历史路径按中央气象台配色，七 / 十 / 十二级分象限风圈，深色模式夜间底图。
- **台风预警**：官方预警信号（和风天气汇总）+ 强台风强度提醒（标注非官方），蓝 / 黄 / 橙 / 红信号发布标准说明。
- **通知**：常驻「台风实时状态」（Android 16 Live Update / HyperOS 状态栏实时通知）与预警通知，后台每小时刷新。
- **中国大陆规范**：GB/T 19201-2006 强度分级、蒲福风级「X级」、简体中文、无 Google 服务依赖、应用商店更新。
- **离线可用**：本地 JSON 缓存；未配置数据源时可加载演示数据预览全部界面。

## 与原版的区别

| 方面 | 原版（TyphoonEyeAndroid） | 中国大陆版 |
|---|---|---|
| 界面 | Material 3 | HyperOS：首页仿 HyperOS 天气，二级页为 miuix |
| 定位 | Google Play 定位服务 | 系统 LocationManager |
| 地图 | 高德 / OpenFreeMap | 仅高德瓦片（含完整国界、南海诸岛），可配置审图号 |
| 更新 | GitHub Releases 应用内安装 | 跳转应用商店，移除 `REQUEST_INSTALL_PACKAGES` |
| 语言 | 简 / 繁 / 粤 / 英 | 简体中文 |
| 预警 | 通知 | 独立预警页 + 信号标准说明 |
| 架构 | Hilt + Room | 手写依赖容器 + JSON 文件缓存（兼容 AGP 9，无注解处理） |

## 天气模拟系统

代码位于 [`ui/weather/`](app/src/main/java/seamain/org/typhooneyecn/ui/weather)：

| 文件 | 作用 |
|---|---|
| `WeatherScene.kt` | 演算：中心风速 → 雨量 / 雨丝倾斜 / 云速 / 阵风；强度等级 → 雷暴频率；移向东西分量 → 风向；台风中心太阳高度角（NOAA 算法）→ 昼夜与晨昏；无台风 / 已停编 → 平静天空 |
| `WeatherSimulation.kt` | 粒子引擎：三层景深雨丝、三层视差云、双闪雷电与分叉闪电、玻璃上的雨滴（大雨滴下滑留痕）、星空；状态存于扁平数组，逐帧零分配 |
| `WeatherBackground.kt` | Canvas 渲染（雨丝用原生 `drawLines` 批量绘制）；翻页时两个台风的天空连续插值；重力传感器让雨随手机倾斜；后台暂停，系统「关闭动画」时只绘静帧 |
| `StormAnalysis.kt` | 路径序列、按北京时间分日的风力范围、24 小时强度趋势、移向方位角、生命史 |

背景天空为根据台风强度演算的示意效果，并非实景，界面中已注明。

## 隐私与合规

- 首次启动先展示《用户协议》《隐私政策》，**同意前不联网、不调度后台任务、不申请任何权限**。
- 内置《隐私政策》《用户协议》《个人信息收集清单》《第三方信息共享清单》。
- 通知、位置默认关闭；申请权限前说明用途；拒绝后 **48 小时内不再弹系统授权框**。
- 位置发送前四舍五入到约 1 公里；不进行逆地理编码；不收集设备标识符；无广告、统计 SDK；关闭云备份。
- 同意当前版本隐私政策之后才初始化 WorkManager。release 构建会检查开发者名称、联系邮箱、备案号和地图审图号。
- 设置中可「撤回隐私政策同意」；「关于」页显示 APP 备案号。

详见 [PRIVACY.md](PRIVACY.md)。上架国内应用商店前，请核对 [`LegalDocuments.kt`](app/src/main/java/seamain/org/typhooneyecn/ui/legal/LegalDocuments.kt) 中的主体信息，并填写开发者名称、联系邮箱、APP 备案号与地图审图号。

## 编译

需要 JDK 17+ 与 Android SDK 37（minSdk 29）。

```bash
git clone https://github.com/TyphoonEyeOrg/TyphoonEyeAndroid-CN.git
cd TyphoonEyeAndroid-CN
cp local.properties.example local.properties   # 按需填写，见下表
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

| 配置项 | 用途 |
|---|---|
| `JUHE_KEY` | 聚合数据：台风列表与路径（主数据源） |
| `QWEATHER_API_KEY` 或 `QWEATHER_KID` + `QWEATHER_PROJECT_ID` + `QWEATHER_PRIVATE_KEY` | 和风天气：备用路径与官方台风预警 |
| `AMAP_KEY`、`MAP_REVIEW_NO` | 高德瓦片 Key 与审图号 |
| `ICP_FILING_NO`、`DEVELOPER_NAME`、`CONTACT_EMAIL`、`MAP_REVIEW_NO` | 备案号、主体信息与地图审图号。release 打包时必填，且 `DEVELOPER_NAME` 不能是默认的「台风眼开发者」 |
| `RELEASE_STORE_FILE`、`RELEASE_STORE_PASSWORD`、`RELEASE_KEY_ALIAS`、`RELEASE_KEY_PASSWORD` | Release 签名。写在 `local.properties` 或 CI secrets，不要提交，也不要提交密钥库。未设置 `RELEASE_STORE_FILE` 时使用项目根目录的 `release.keystore`。密钥库不存在，或口令、别名任一为空时，`assembleRelease` / `bundleRelease` 等 release 打包任务失败，不会改用 debug 签名 |

不配置任何密钥也能运行，可在首页或「设置 → 加载演示数据」预览完整界面。**不要提交 `local.properties`、密钥库或真实 API Key。**

## 技术栈

Jetpack Compose · miuix · MapLibre Native · Retrofit / OkHttp · kotlinx.serialization · DataStore · WorkManager · AGP 9 / Kotlin 2.3

## 参与贡献

欢迎 Issue 与 Pull Request。请保持改动聚焦、风格与现有代码一致，提交 PR 前运行 `./gradlew testDebugUnitTest`。

## 许可证

[Apache License 2.0](LICENSE)。本项目派生自 [TyphoonEye](https://github.com/TyphoonEyeOrg/TyphoonEyeAndroid)，第三方组件与数据服务见 [NOTICE](NOTICE)。

---

## English

**TyphoonEye CN** is the mainland-China edition of [TyphoonEye](https://github.com/TyphoonEyeOrg/TyphoonEyeAndroid), an open-source Northwest Pacific typhoon tracker for Android. Its home screen follows the HyperOS Weather app: one page per active storm over a real-time simulated sky (rain, wind, clouds, lightning and day/night derived from each storm's intensity, heading and the sun's elevation at its centre). It uses the Amap basemap, no Google services, privacy-consent gating and Simplified Chinese UI. Not affiliated with Xiaomi or any meteorological agency.

Build: `./gradlew assembleDebug` (JDK 17+, Android SDK 37). Licensed under Apache 2.0.

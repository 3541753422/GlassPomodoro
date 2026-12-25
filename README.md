# 玻璃番茄钟 · GlassPomodoro

一款采用**透明玻璃蓝白风格**的原生 Android 番茄钟（Kotlin + XML 视图）。

轻柔的蓝白渐变背景与半透明玻璃卡片，搭配渐变环形进度与光晕圆点，让专注计时也成为一种视觉享受。

- 应用名称：玻璃番茄钟
- 包名：`com.suiying.glasspomodoro`
- 当前版本：`1.0.3`
- 支持系统：Android 7.0（API 24）及以上，目标 Android 15（API 35）
- 开发者：**碎影** · 邮箱：<suiying112@outlook.com>

## 下载与更新

五个平台的仓库均为独立主仓库，各自包含完整代码、README、Release 与 APK，可任选其一查看或下载。

应用内的「检查更新」已改为**自动检查**：打开关于页或点击「检查更新」时，会并发查询五个平台的公开更新接口并测速，自动选择延迟最低的可用平台比对版本；若该平台被拦截或不可达，会按延迟顺序自动切换到下一个平台。

发现新版本后可在**应用内直接下载 APK 并调起系统安装**，无需跳转浏览器；下载源同样按延迟顺序自动切换，首次安装需按系统提示允许「安装未知应用」。

| 平台 | 仓库地址 | 发布页 |
| --- | --- | --- |
| Gitee | <https://gitee.com/fragmentary-shadow/GlassPomodoro> | <https://gitee.com/fragmentary-shadow/GlassPomodoro/releases> |
| GitHub | <https://github.com/3541753422/GlassPomodoro> | <https://github.com/3541753422/GlassPomodoro/releases> |
| GitLab | <https://gitlab.com/3541753422/GlassPomodoro> | <https://gitlab.com/3541753422/GlassPomodoro/-/releases> |
| Gitea | <https://gitea.com/suiying1120/GlassPomodoro> | <https://gitea.com/suiying1120/GlassPomodoro/releases> |
| GitCode | <https://gitcode.com/suiying112/GlassPomodoro> | <https://gitcode.com/suiying112/GlassPomodoro/releases> |

## 功能特性

- **透明玻璃蓝白视觉**：蓝白渐变背景 + 柔和光斑，半透明玻璃卡片、玻璃胶囊分段控件与圆形按钮
- **渐变环形计时器**：随进度点亮的渐变进度弧、光晕圆点与磨砂玻璃内盘，按「专注 / 短休息 / 长休息」切换色调
- **三种阶段**：专注、短休息、长休息，支持开始、暂停、重置、跳过
- **自定义时长**：专注 5–90 分钟、短休息 1–20 分钟、长休息 5–45 分钟，均可按步长调整
- **循环节奏**：长休息间隔可调（2–8 次），可选择自动开始休息、自动开始下一轮专注
- **后台可靠计时**：前台服务持续倒计时并在状态栏显示实时时间，支持通知栏暂停 / 停止；精确闹钟兜底，避免深度休眠延迟
- **到时间提醒**：专注或休息到时连续震动三次并播放提示音，可在设置中分别开关（Android 13+ 首次开始计时会请求通知权限）
- **保持屏幕常亮**：计时进行时可选屏幕不自动熄灭
- **今日统计**：记录今日完成的番茄次数、专注分钟数、本轮进度与累计数据
- **关于页面**：应用介绍、开发者信息（碎影 / suiying112@outlook.com）、各平台仓库入口
- **自动检查更新并应用内安装**：打开关于页自动检查，并发测速 GitHub / Gitee / GitLab / Gitea / GitCode，按延迟自动选择并支持失败自动切换；点击「立即更新」在应用内下载 APK 并调起系统安装，不跳转浏览器

## 应用截图

> 仓库暂未附带截图，运行应用即可查看玻璃蓝白界面。

## 项目结构

```
GlassPomodoro/
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/suiying/glasspomodoro/
│       │   ├── PomodoroApp.kt        # Application：初始化状态与通知通道
│       │   ├── Prefs.kt              # 设置、计时状态、统计与运行时状态
│       │   ├── TimerService.kt       # 前台计时服务：倒计时、结算、通知、闹钟
│       │   ├── TimerRingView.kt      # 自定义玻璃环形进度视图
│       │   ├── GlassBackdropView.kt  # 渐变背景与光斑
│       │   ├── GlassActivity.kt      # 透明系统栏与沉浸式基础 Activity
│       │   ├── StepperRow.kt         # 设置页数值步进组件
│       │   ├── MainActivity.kt       # 主界面
│       │   ├── SettingsActivity.kt   # 设置页
│       │   ├── AboutActivity.kt      # 关于页
│       │   ├── UpdateChecker.kt      # 多平台并发测速与自动检查更新
│       │   └── Format.kt             # 时间格式化
│       └── res/                      # 布局、矢量图标、玻璃样式资源
├── build.gradle.kts
├── settings.gradle.kts
└── gradle/                           # Gradle Wrapper
```

## 构建说明

环境要求：

- JDK 17
- Android SDK：platform `android-35`、build-tools `35.0.0`
- Gradle Wrapper 8.11.1（随仓库提供）

```bash
# 1. 配置 SDK 路径（local.properties 已被 .gitignore 忽略）
echo "sdk.dir=/path/to/android/sdk" > local.properties

# 2. 编译调试版
./gradlew assembleDebug

# 3. 编译发布版
./gradlew assembleRelease
```

发布版签名读取项目根目录下的 `release-signing.properties`（该文件、`keystore/` 目录及 `*.jks` / `*.keystore` / `*.p12` 均不提交到仓库）：

```properties
storeFile=/path/to/snaptool-release.p12
storePassword=******
keyAlias=snaptool
keyPassword=******
```

若不存在该文件，发布构建将回退使用 debug 签名。首次构建需联网下载依赖，仓库配置已包含阿里云镜像与 Google / Maven Central。

输出路径：

- 调试版：`app/build/outputs/apk/debug/app-debug.apk`
- 发布版：`app/build/outputs/apk/release/app-release.apk`

## 版本记录

### v1.0.3

- 应用内更新：下载 APK 后直接调起系统安装器，不再跳转浏览器；下载源按延迟自动切换
- 下载失败可重试；首次安装引导开启「安装未知应用」权限，授权返回后自动继续安装
- 新增 `REQUEST_INSTALL_PACKAGES` 权限与 FileProvider 配置

### v1.0.2

- 到时震动提醒增强：到时间连续震动三次（兼容新旧系统震动接口），提示音与震动可在设置中分别开关

### v1.0.1

- 检查更新改为自动检查：并发测速 GitHub / Gitee / GitLab / Gitea / GitCode，自动选择延迟最低的可用平台，被拦截或不可达时按延迟顺序自动切换
- 新增网络权限与多平台更新接口解析，发现新版本可一键前往下载或发布页

### v1.0.0

- 首个版本：透明玻璃蓝白风格界面、番茄钟三阶段计时、自定义时长与循环节奏、后台倒计时通知、完成提示音与震动、今日统计、关于页面

## 隐私政策

<https://3541753422.github.io/GlassPomodoro/privacy.html>

仓库内同步提供：[docs/privacy.html](docs/privacy.html)。本应用不收集任何个人数据，设置与统计仅保存在设备本地。

## 开发者

**碎影**

- 邮箱：<suiying112@outlook.com>
- 欢迎通过 Issue 或邮件反馈问题与建议

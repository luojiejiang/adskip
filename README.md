# 开屏跳过（AdSkip）— 最小可用原型

一个**无需 root** 的 Android App，通过系统无障碍服务自动点击 App 开屏广告上的"跳过 / 关闭广告"按钮，把 5 秒开屏等待压缩到接近 0 秒。完全离线运行，不联网、不上传任何数据。

## ⚠️ 先读这段（重要）

- 它**不是**把广告从 App 里删掉，而是**代替你点击"跳过"**——本质是模拟点击。
- 微信、抖音、银行、支付类 App 可能有反自动化检测或安全风险，建议加入白名单。
- Android 13+ 部分 ROM 在无障碍授权时会有额外确认弹窗，需手动确认。
- 无障碍能力很强，本 App 仅用于自动跳过开屏广告；请勿用它做别的事。

## 原型功能

- 一个开关一键开启/暂停开屏跳过；首次使用需到系统无障碍设置授权一次，之后不必再进系统设置
- 「撤销系统无障碍授权」可一键彻底关闭系统服务
- 自动识别并点击"跳过广告 / 跳过 / 关闭广告 / 关闭 / 立即进入 / skip / close"等按钮
- 600ms 防抖，避免同一广告被重复点击
- 白名单：排除不想处理的 App（如银行/支付类）
- 跳过次数统计与重置
- 工作原理说明弹窗

## 目录结构

```
AdSkip/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradle/wrapper/gradle-wrapper.properties
└── app/
    ├── build.gradle.kts
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/example/adskip/
        │   ├── MainActivity.kt        # 主界面
        │   ├── AdSkipService.kt       # 无障碍服务（核心）
        │   └── BootReceiver.kt        # 开机兜底
        └── res/
            ├── layout/activity_main.xml
            ├── xml/accessibility_service_config.xml
            ├── values/{strings,colors,themes,arrays}.xml
            └── drawable/ic_launcher*.xml
```

## 两种编译方式（选一种）

生成 APK 需要 JDK + Android SDK + Gradle。当前这台电脑**没有装这些工具，也无法联网下载**，所以提供了两条路：

| 方式 | 适合 | 本机要求 | 说明 |
|---|---|---|---|
| **① GitHub 云编译（推荐）** | 没有 Android 环境的你 | 只需一个 GitHub 账号 + 浏览器 | 项目已配好 `.github/workflows/build-apk.yml`，上传到 GitHub 后云端自动编译，网页下载 APK |
| **② 本地编译** | 已装 Android Studio 的电脑 | JDK 17 + Android SDK 34 + Gradle 8.7 | 双击 `build-local.bat` 一键编译，或用 Android Studio 直接 Build |

---

## 方式①：GitHub 云编译（无需本机环境，推荐）

1. 注册/登录 [GitHub](https://github.com)。
2. 新建一个仓库（比如叫 `adskip`），**不要**勾选初始化 README。
3. 把本 `AdSkip` 文件夹里的**全部内容**（含隐藏的 `.github` 文件夹）上传到仓库：
   - 网页上传：在仓库页点 `Add file > Upload files`，把文件夹里的文件全选拖进去。注意 `.github` 是隐藏文件夹，需确保它也被上传（可用命令行，见下）。
   - 命令行上传（更稳妥，能带上隐藏文件）：
     ```bash
     cd AdSkip
     git init
     git add -A
     git commit -m "initial"
     git branch -M main
     git remote add origin https://github.com/你的用户名/adskip.git
     git push -u origin main
     ```
4. 推送后进入仓库的 `Actions` 标签页，会看到 **Build APK** 工作流正在运行；等它变成绿色对勾（约 5–10 分钟）。
5. 点进这次运行，在页面底部 `Artifacts` 区域下载 **adskip-debug-apk**（需登录 GitHub，APK 打包为 zip，解压后得到 `app-debug.apk`）。
6. 把 `app-debug.apk` 传到手机安装即可（安装时需允许"安装未知来源应用"）。

> 如果 `Actions` 没自动跑，进 `Actions` 页选 **Build APK** → `Run workflow` 手动触发一次。

---

## 方式②：本地编译（需要环境）

### 0. 一键编译脚本
装好 JDK 17 + Android SDK + Gradle 后，直接双击 `build-local.bat`，成功后 APK 在 `app/build/outputs/apk/debug/app-debug.apk`。

### 1. 安装 JDK 17

- Windows：下载 [Temurin JDK 17](https://adoptium.net/temurin/releases/?version=17)，安装后确认 `java -version` 显示 17。
- 配置环境变量 `JAVA_HOME` 指向 JDK 安装目录。

### 2. 安装 Android Studio

- 下载并安装 [Android Studio](https://developer.android.com/studio)（自带 JDK 和 Android SDK）。
- 首次启动时按向导安装 **Android SDK Platform 34** 和 **Android SDK Build-Tools**。
- 配置环境变量（Windows）：
  - `ANDROID_HOME` = SDK 路径（如 `C:\Users\你的用户名\AppData\Local\Android\Sdk`）
  - 把 `%ANDROID_HOME%\platform-tools` 和 `%ANDROID_HOME%\cmdline-tools\latest\bin` 加入 `Path`

### 3. 生成 Gradle Wrapper

本工程已包含 `gradle/wrapper/gradle-wrapper.properties`，但**未包含** `gradlew` 脚本和 `gradle-wrapper.jar`。用 Android Studio 打开工程时会自动补齐；若用命令行，请先装一个 Gradle 8.7 并在工程根目录执行：

```bash
gradle wrapper --gradle-version 8.7
```

这会生成 `gradlew`、`gradlew.bat` 和 `gradle-wrapper.jar`。

### 4. 编译安装包（APK）

用 Android Studio 打开 `AdSkip` 目录 → 等待依赖同步完成 → 菜单 `Build > Build Bundle(s) / APK(s) > Build APK(s)`。

或在工程根目录命令行：

```bash
gradlew assembleDebug
```

产物在 `app/build/outputs/apk/debug/app-debug.apk`。

### 5. 安装到手机

- 手机开启"开发者选项"和"USB 调试"；
- 数据线连电脑，`adb install app/build/outputs/apk/debug/app-debug.apk`；
- 或把 APK 拷到手机直接点击安装（需允许"安装未知来源应用"）。

### 6. 首次使用

1. 打开 App，拨动"开屏自动跳过"开关，系统会跳到无障碍设置页；
2. 找到"开屏广告自动跳过"，打开开关并确认（Android 13+ 需再点一次"允许"）；
3. 返回 App，状态显示"✅ 已开启"即生效。以后只需用主界面开关即可一键开/关，不用再进系统设置；
4. 建议先把银行、支付、微信等 App 加入白名单；
5. 打开任意带开屏广告的 App 测试，观察"已自动跳过"计数是否增加。

> 说明：Android 不允许普通 App 静默开启无障碍服务，所以首次授权必须手动点一次。要彻底撤销系统授权，点"撤销系统无障碍授权"即可一键关闭，下次启用需重新授权。

## 如何验证是否生效

- 打开一个有 5 秒开屏广告的 App，观察广告是否一闪而过；
- 回到本 App 看"已自动跳过"次数是否 +1；
- 若无效，多为该 App 的跳过按钮文本不在关键词表里，可用 `adb logcat -s AdSkipService` 查看日志，把实际按钮文本加到 `SKIP_KEYWORDS` 列表里。

## 原型之后的扩展方向

- VPN/DNS 广告过滤（对 App 内广告有效，开屏无效，可作辅助）
- 自定义关键词规则界面、按 App 分别配置
- 白名单导入/导出

---

## 每日自动任务（实验功能，有账号风险）

主界面新增「每日自动任务」区域：

- 「一键启动今日任务」：手动启动，每天只能启动一次；启动前需先在系统无障碍设置里开启「自动任务助手」。
- 「一键停止」：随时停止，停止后当天不能再启动。
- 流程：在支付宝任务页**只点第一个**「去完成」，之后按目标页面分流：
  - 出现「完成任务后返回领积分」→ 点它返回；
  - 进入浏览页（淘宝）→ 随机点一个商品，浏览 15 秒后返回；
  - 进入蚂蚁森林 → 把所有「收取能量」点完，再退出；
  - 其他页面 → 随机等 8–20 秒后返回。
- 回到支付宝后点「开心收下/领取成功」并停止；不再点第二个「去完成」。
- 所有点击带 0.5–2 秒随机延迟，3 分钟超时强制停止。
- 明确跳过游戏里的「领水滴/领取水滴/水滴」按钮（寻道大千 9:48 那个动作），不点它。
- 跳到任意非支付宝 App（淘宝、寻道大千等）都能正确识别；包名 `com.global.xddq.t3p` 已覆盖。

**风险提醒**：支付宝、淘宝等平台禁止用脚本/工具自动获取收益。此功能可能触发风控，导致任务无效、奖励冻结或账号受限。请只用小号测试，不要在主号上跑。

---

**免责声明**：本项目仅供个人学习与技术研究，请遵守所使用 App 的服务条款与所在地区法律。因使用本软件导致的账号风险或其他后果，由使用者自行承担。
# 开屏跳过（AdSkip）— 最小可用原型

一个**无需 root** 的 Android App，通过系统无障碍服务自动点击 App 开屏广告上的"跳过 / 关闭广告"按钮，把 5 秒开屏等待压缩到接近 0 秒。完全离线运行，不联网、不上传任何数据。

## ⚠️ 先读这段（重要）

- 它**不是**把广告从 App 里删掉，而是**代替你点击"跳过"**——本质是模拟点击。
- 微信、抖音、银行、支付类 App 可能有反自动化检测或安全风险，建议加入白名单。
- Android 13+ 部分 ROM 在无障碍授权时会有额外确认弹窗，需手动确认。
- 无障碍能力很强，本 App 仅用于自动跳过开屏广告；请勿用它做别的事。

## 原型功能

- 一键开启/关闭无障碍服务
- 自动识别并点击"跳过广告 / 跳过 / 关闭广告 / 关闭 / 立即进入 / skip / close"等按钮
- 600ms 防抖，避免同一广告被重复点击
- 白名单：排除不想处理的 App（如银行/支付类）
- 跳过次数统计与重置
- 工作原理说明弹窗

## 目录结构

```
AdSkip/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradle/wrapper/gradle-wrapper.properties
└── app/
    ├── build.gradle.kts
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/example/adskip/
        │   ├── MainActivity.kt        # 主界面
        │   ├── AdSkipService.kt       # 无障碍服务（核心）
        │   └── BootReceiver.kt        # 开机兜底
        └── res/
            ├── layout/activity_main.xml
            ├── xml/accessibility_service_config.xml
            ├── values/{strings,colors,themes,arrays}.xml
            └── drawable/ic_launcher*.xml
```

## 两种编译方式（选一种）

生成 APK 需要 JDK + Android SDK + Gradle。当前这台电脑**没有装这些工具，也无法联网下载**，所以提供了两条路：

| 方式 | 适合 | 本机要求 | 说明 |
|---|---|---|---|
| **① GitHub 云编译（推荐）** | 没有 Android 环境的你 | 只需一个 GitHub 账号 + 浏览器 | 项目已配好 `.github/workflows/build-apk.yml`，上传到 GitHub 后云端自动编译，网页下载 APK |
| **② 本地编译** | 已装 Android Studio 的电脑 | JDK 17 + Android SDK 34 + Gradle 8.7 | 双击 `build-local.bat` 一键编译，或用 Android Studio 直接 Build |

---

## 方式①：GitHub 云编译（无需本机环境，推荐）

1. 注册/登录 [GitHub](https://github.com)。
2. 新建一个仓库（比如叫 `adskip`），**不要**勾选初始化 README。
3. 把本 `AdSkip` 文件夹里的**全部内容**（含隐藏的 `.github` 文件夹）上传到仓库：
   - 网页上传：在仓库页点 `Add file > Upload files`，把文件夹里的文件全选拖进去。注意 `.github` 是隐藏文件夹，需确保它也被上传（可用命令行，见下）。
   - 命令行上传（更稳妥，能带上隐藏文件）：
     ```bash
     cd AdSkip
     git init
     git add -A
     git commit -m "initial"
     git branch -M main
     git remote add origin https://github.com/你的用户名/adskip.git
     git push -u origin main
     ```
4. 推送后进入仓库的 `Actions` 标签页，会看到 **Build APK** 工作流正在运行；等它变成绿色对勾（约 5–10 分钟）。
5. 点进这次运行，在页面底部 `Artifacts` 区域下载 **adskip-debug-apk**（需登录 GitHub，APK 打包为 zip，解压后得到 `app-debug.apk`）。
6. 把 `app-debug.apk` 传到手机安装即可（安装时需允许"安装未知来源应用"）。

> 如果 `Actions` 没自动跑，进 `Actions` 页选 **Build APK** → `Run workflow` 手动触发一次。

---

## 方式②：本地编译（需要环境）

### 0. 一键编译脚本
装好 JDK 17 + Android SDK + Gradle 后，直接双击 `build-local.bat`，成功后 APK 在 `app/build/outputs/apk/debug/app-debug.apk`。

### 1. 安装 JDK 17

- Windows：下载 [Temurin JDK 17](https://adoptium.net/temurin/releases/?version=17)，安装后确认 `java -version` 显示 17。
- 配置环境变量 `JAVA_HOME` 指向 JDK 安装目录。

### 2. 安装 Android Studio

- 下载并安装 [Android Studio](https://developer.android.com/studio)（自带 JDK 和 Android SDK）。
- 首次启动时按向导安装 **Android SDK Platform 34** 和 **Android SDK Build-Tools**。
- 配置环境变量（Windows）：
  - `ANDROID_HOME` = SDK 路径（如 `C:\Users\你的用户名\AppData\Local\Android\Sdk`）
  - 把 `%ANDROID_HOME%\platform-tools` 和 `%ANDROID_HOME%\cmdline-tools\latest\bin` 加入 `Path`

### 3. 生成 Gradle Wrapper

本工程已包含 `gradle/wrapper/gradle-wrapper.properties`，但**未包含** `gradlew` 脚本和 `gradle-wrapper.jar`。用 Android Studio 打开工程时会自动补齐；若用命令行，请先装一个 Gradle 8.7 并在工程根目录执行：

```bash
gradle wrapper --gradle-version 8.7
```

这会生成 `gradlew`、`gradlew.bat` 和 `gradle-wrapper.jar`。

### 4. 编译安装包（APK）

用 Android Studio 打开 `AdSkip` 目录 → 等待依赖同步完成 → 菜单 `Build > Build Bundle(s) / APK(s) > Build APK(s)`。

或在工程根目录命令行：

```bash
gradlew assembleDebug
```

产物在 `app/build/outputs/apk/debug/app-debug.apk`。

### 5. 安装到手机

- 手机开启"开发者选项"和"USB 调试"；
- 数据线连电脑，`adb install app/build/outputs/apk/debug/app-debug.apk`；
- 或把 APK 拷到手机直接点击安装（需允许"安装未知来源应用"）。

### 6. 首次使用

1. 打开 App，点"开启无障碍服务"，系统会跳到无障碍设置页；
2. 找到"开屏广告自动跳过"，打开开关并确认（Android 13+ 需再点一次"允许"）；
3. 返回 App，状态显示"✅ 已开启"即生效；
4. 建议先把银行、支付、微信等 App 加入白名单；
5. 打开任意带开屏广告的 App 测试，观察"已自动跳过"计数是否增加。

## 如何验证是否生效

- 打开一个有 5 秒开屏广告的 App，观察广告是否一闪而过；
- 回到本 App 看"已自动跳过"次数是否 +1；
- 若无效，多为该 App 的跳过按钮文本不在关键词表里，可用 `adb logcat -s AdSkipService` 查看日志，把实际按钮文本加到 `SKIP_KEYWORDS` 列表里。

## 原型之后的扩展方向

- VPN/DNS 广告过滤（对 App 内广告有效，开屏无效，可作辅助）
- 自定义关键词规则界面、按 App 分别配置
- 白名单导入/导出

---

**免责声明**：本项目仅供个人学习与技术研究，请遵守所使用 App 的服务条款与所在地区法律。因使用本软件导致的账号风险或其他后果，由使用者自行承担。

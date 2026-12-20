# 构建、测试与真机验证

## 1. 环境要求

| 组件 | 版本/要求 |
| --- | --- |
| JDK | 17 或更高 |
| Android SDK | Platform **36**、对应 Build-Tools（未安装可用 Android Studio SDK Manager 安装） |
| Gradle | 使用仓库自带 `./gradlew`（Gradle 8.13）；不要用系统自带旧版 Gradle 替代 |
| AGP / Kotlin | AGP 8.13.2 / Kotlin 2.2.20（见 `gradle/libs.versions.toml`） |
| 设备/模拟器 | Android 8.0（API 26）及以上 |

首次构建会下载 Gradle 与 AndroidX/Compose/Room/OkHttp/Coil 等依赖，需要网络；国内网络可按需配置 Gradle 镜像或代理，但不要把私人代理/令牌提交进仓库。

## 2. 常用命令

```bash
# 调试构建
./gradlew :app:assembleDebug
# 生成路径：app/build/outputs/apk/debug/app-debug.apk

# 安装到已连接设备（adb 设备序列号可用 adb devices 查看）
adb install -r app/build/outputs/apk/debug/app-debug.apk

# JVM 单元测试
./gradlew :app:testDebugUnitTest
# 报告：app/build/reports/tests/testDebugUnitTest/index.html

# 同时构建 + 单测
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

- 调试包：`applicationId = com.jmcomic.android.debug`，与正式包可共存；调试包不混淆（`isMinifyEnabled = false`）。
- 本地分发：可自行复制到 `dist/`（例如 `jmcomic-android-1.3.8-release.apk`、`jmcomic-android-1.3.8-debug.apk`）。`*.apk` 被 `.gitignore` 排除，不要直接提交 APK；发布请用 GitHub Releases 上传构建产物。
- 正式签名：`app/build.gradle.kts` 会读取仓库根目录的 `keystore.properties`（已忽略）或环境变量；配置后 `./gradlew :app:assembleRelease` 生成已签名的正式包。没有配置时 release 构建产物未签名，仅适合本地调试，不应上传发布。详见下文「Release 签名与发布」。

## 3. 单元测试

当前 5 个 JVM 测试类、30 个用例，全部通过：

| 测试类 | 覆盖内容 |
| --- | --- |
| `core/JmCryptoTest.kt` | MD5、token/tokenparam 计算、AES 解密、图片分块段数与边界 |
| `core/JmParserTest.kt` | 详情/章节/搜索/收藏/评论/用户/签到/通知等 JSON 解析容错 |
| `core/ImageFormatsTest.kt` | 图片格式识别、下载格式转换规则、文件名清洗与保存路径规则 |
| `core/HtmlTextTest.kt` | 多重转义 HTML 实体、`<br>/<div>` 换行保留与去标签 |
| `data/SettingsSchemaTest.kt` | 85 项设置数量、键唯一、默认值与读写、JSON 往返、超分设置移除断言 |

界面/网络/真机流程主要通过真机联调验证；新增设置项或解析器时应同步补对应单元测试。

## 4. 真机验证清单

开发与发布前建议在真机（本项目主要在 OnePlus PJZ110 / Android 15，1080×2376）验证：

- **安装与启动**：`adb install -r` 成功，冷启动进入首页无崩溃；网络异常时出现可重试/DoH 提示。
- **账号**：登录/注册/验证码、保存密码、自动登录、自动签到、资料编辑、登出；将本地 token 改无效值后重启，分别验证“自动登录关闭 → 清会话并显示未登录”和“自动登录开启 → 静默重登恢复”。
- **首页/探索/搜索**：下拉刷新、分页、分类/子分类/时间筛选、搜索历史与热词流式换行、搜索后进详情返回保留结果、底栏切回搜索清空。
- **详情与评论**：标签跳转搜索、章节折叠、收藏/点赞/跟踪、评论加载/发送不显示 HTML 原文。
- **阅读器**：7 种模式加载顺序、失败重试、GIF 播放、上下滚动来回滚动不重新加载、章节菜单上下章条件按钮、全屏退出后系统状态栏恢复、进度滑块拖动。
- **GIF 大章节压力**：如 JM550806（121 页、每页约 10MB），从首页快速滑到末页再滑回，观察进程不 OOM、内存稳定（Java 堆约 100~250MB）；`cache/page_cache` 不再无限增长。
- **缓存清理**：启动后 `cache/page_cache` 应被裁剪到 ≤256MB（或设置更小值）、旧日志清理、`shared_prefs/cache_clean.xml` 写入时间。
- **下载/本地/NAS/备份**：下载暂停继续、格式转换、本地漫画导入与阅读、NAS 上传、备份恢复、`config.ini` 导入。
- **系统交互**：横竖屏旋转不刷新页面、屏蔽自动旋转生效、返回键行为、Android 13+ 通知权限。

调试命令示例：

```bash
adb devices
adb logcat -s AndroidRuntime:E          # 崩溃栈
adb shell dumpsys meminfo com.jmcomic.android.debug | head
adb exec-out screencap -p > /tmp/screen.png
```

## 5. 持续集成

仓库提供 `.github/workflows/android-ci.yml`：

- 在 push / pull request 时使用 JDK 17、`gradle/actions/setup-gradle` 执行 `:app:testDebugUnitTest :app:assembleDebug`；
- 上传调试 APK 作为工作流 artifact（保留 14 天），Release 发布仍建议通过 GitHub Releases 手动/按 tag 处理。
- Issue 模板位于 `.github/ISSUE_TEMPLATE/`，提交问题时请附设备型号、Android 版本、复现步骤与相关 logcat。

## 6. 常见问题

| 现象 | 处理 |
| --- | --- |
| `SDK location not found` | 设置 `ANDROID_HOME`/`ANDROID_SDK_ROOT`，或在 Android Studio 中打开工程生成 `local.properties`（已被忽略，不要提交） |
| `Unsupported class file major version` / Gradle 启动失败 | 使用 JDK 17+ 并确保 `JAVA_HOME` 指向该 JDK；优先使用 `./gradlew` |
| 首次构建卡在下载依赖 | 检查网络、Gradle 仓库镜像/代理；不要在 `gradle.properties` 或脚本中写入私人凭据 |
| 首页/探索显示“域名解析失败” | 应用网络提示；在设置中开启 DoH、切换 API/图片分流或代理；详见 [protocol.md](protocol.md) |
| 大量 GIF 闪退 | 确认使用最新构建（有界内存 + 磁盘缓存版本）；清缓存不会删除本地漫画/下载记录 |
| 账号登录态异常 | 可在设置/登录页重新登录；开启「自动登录」并保存密码后，失效请求会自动恢复；查看 `shared_prefs/auto_sign.xml`、`cache_clean.xml` 与 `files/` |
| 安装失败 `INSTALL_FAILED_VERSION_DOWNGRADE` | 卸载设备上更新版本的调试包，或提升 `versionCode` 后重装 |

## 7. Release 签名与发布

### 7.1 正式签名配置

仓库不保存签名密钥。`app/build.gradle.kts` 按以下优先级读取配置：

1. 仓库根目录 `keystore.properties`（`.gitignore` 已忽略，**禁止提交**）；
2. 环境变量（适合 CI/GitHub Secrets）：
   - `JMCOMIC_KEYSTORE_FILE`：keystore 文件路径
   - `JMCOMIC_KEYSTORE_PASSWORD`：store 密码
   - `JMCOMIC_KEY_ALIAS`：key 别名
   - `JMCOMIC_KEY_PASSWORD`：key 密码（缺省使用 store 密码）

`keystore.properties` 示例见根目录 `keystore.properties.example`。字段：

```properties
storeFile=/absolute/path/to/jmcomic-release.jks
storePassword=你的强密码
keyAlias=jmcomic
keyPassword=你的强密码
```

首次生成密钥（只做一次，之后必须长期保存同一个 keystore，否则新版本无法覆盖安装旧版本）：

```bash
keytool -genkeypair -v -keystore ~/.android/jmcomic-release.jks -storetype PKCS12 \
  -alias jmcomic -keyalg RSA -keysize 4096 -validity 36500 \
  -dname "CN=JMComic Android, OU=Mobile, O=HEXIkx, L=Unknown, ST=Unknown, C=CN"
```

把 keystore 与 `keystore.properties` 备份到离线/密码管理器；不要放进 Git、Issue、日志或公开 Release 资产。

### 7.2 构建与校验

```bash
./gradlew :app:assembleRelease :app:assembleDebug :app:testDebugUnitTest
# 正式包（com.jmcomic.android，已签名）
cp app/build/outputs/apk/release/app-release.apk dist/jmcomic-android-1.3.8-release.apk
# 调试包（com.jmcomic.android.debug，自动使用 Android Debug 证书）
cp app/build/outputs/apk/debug/app-debug.apk dist/jmcomic-android-1.3.8-debug.apk
# 校验签名：正式包证书应为你的 release DN，调试包应为 Android Debug
$ANDROID_HOME/build-tools/36.0.0/apksigner verify --verbose --print-certs dist/jmcomic-android-1.3.8-release.apk
$ANDROID_HOME/build-tools/36.0.0/apksigner verify --verbose --print-certs dist/jmcomic-android-1.3.8-debug.apk
```

- 正式包 `applicationId = com.jmcomic.android`；调试包 `com.jmcomic.android.debug`，两者可同时安装，但应用数据互相独立；正式包不能覆盖安装调试包，反之亦然。
- 当前发布构建未开启混淆/压缩（`isMinifyEnabled = false`），保留与调试版一致的运行行为，便于排查问题。
- 上传 GitHub Releases 时建议同时附 `SHA256SUMS.txt` 和 `CHANGELOG.md` 对应版本说明；Release 资产：`jmcomic-android-1.3.8-release.apk`、`jmcomic-android-1.3.8-debug.apk`、`SHA256SUMS.txt`。

### 7.3 包体积策略

- 正式包开启 `isMinifyEnabled = true` 与 `isShrinkResources = true`，R8 会移除未引用类并压缩/混淆；当前正式包约 4.4 MB。
- 调试包保持 `isMinifyEnabled = false`，方便直接调试；仅移除未使用的第三方库、tooling 与完整图标库（约 18 MB）。若只看安装体积请使用正式包。
- `material-icons-extended` 已替换为 `app/src/main/java/com/jmcomic/android/ui/icons/JmIcons.kt`：只包含界面使用的 Material 图标路径（Material Design Icons，Apache-2.0）。新增图标时在 `JmIcons` 中补充同路径定义，避免重新引入完整图标库。
- jcifs-ng 使用 slf4j 日志门面，Android 无绑定实现；`proguard-rules.pro` 中保留 `-dontwarn org.slf4j.impl.StaticLoggerBinder`，否则 R8 报缺失类。
- 依赖变更后请同时检查 `releaseRuntimeClasspath` 与最终 APK 体积，新增库前确认是否仅为少量功能引入大体积传递依赖。

### 7.4 发布注意

- GitHub 公开仓库不要包含：`local.properties`、签名 keystore、`keystore.properties`、`.env`、用户账号/密码、GitHub 令牌、`files/`/`cache/`/`session.json` 等运行数据。
- 提交前可执行 `git status` 与常规敏感信息自查（仓库历史中也要避免出现真实令牌、密码、签名文件）。
- APK 建议通过 GitHub Releases 分发，并附 `CHANGELOG.md` 对应版本说明；调试包与正式包包名不同，需明确告知用户。

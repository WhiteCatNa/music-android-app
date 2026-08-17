# 自由乐库

一个 Spotify 风格的 Android 音乐播放器，界面为中文，音乐来源限定为免费授权或公开授权来源。项目不会抓取、破解、绕过付费墙或下载未授权音频。

![应用预览](freemusic-anime-responsive-preview.png)

## 功能

- 首页推荐免费授权曲目、最近播放和设备本地音乐
- 搜索歌曲、艺人、专辑，支持在线/本地/全部三种范围，带输入防抖和搜索历史
- Media3 ExoPlayer 后台播放：通知栏控制、锁屏控制、音频焦点、拔耳机自动暂停
- 播放队列、随机播放、单曲/列表循环、进度拖动
- 迷你播放器与完整播放页，展示曲目授权信息和来源链接
- 收藏、歌单、播放历史持久化到 Room
- WorkManager 离线下载：断点续传、前台进度通知、磁盘空间校验
- 仅对 `downloadAllowed=true` 且存在 `downloadUrl` 的曲目开放下载
- 设置页：主题（跟随系统/深色/浅色）、动态取色、仅 Wi-Fi 下载
- Material 3 主题：跟随系统深浅色、支持动态取色、自适应布局、edge-to-edge 与启动画面

## 架构

分三层，依赖方向由外向内收敛到 `domain`：

```text
ui/          Compose 界面 + ViewModel，只依赖 domain 的模型与仓库接口
domain/      Track/PlayerState/Outcome 等模型、仓库接口、用例
data/        Room、DataStore、MediaStore、Audius API、WorkManager 下载的具体实现
player/      MediaSessionService 与 MediaController 桥接层
di/          Hilt 模块，把 data 层实现绑定到 domain 接口
```

关键取舍：

- 仓库层统一返回 `Outcome<T>`（`Success` / `Failure(AppError)`），把网络异常在边界处收敛成有限的错误类型，UI 只负责映射成文案。
- 播放状态的唯一真相在 `PlaybackService` 持有的 ExoPlayer 里，`PlayerConnection` 通过 `MediaController` 监听并暴露成 `StateFlow<PlayerState>`，进程被杀后重连也能恢复。
- 下载写入 `.part` 临时文件，只有完整写完才改名成正式文件，中断产物不会被当成可播放内容。

## 构建

需要 JDK 17。

```bash
./gradlew testDebugUnitTest assembleDebug
```

APK 输出位置：

```text
app/build/outputs/apk/debug/app-debug.apk
```

### 在线曲库

首页和搜索走 Audius 公开只读接口（`https://api.audius.co/v1`），不配密钥也能用。可选地在 `local.properties` 写入 API key 以提高限额：

```properties
audiusApiKey=你的_api_key
```

CI 环境用环境变量 `AUDIUS_API_KEY` 传入。该文件已被 `.gitignore` 忽略。付费 / gated 曲目会被丢掉；没有明确下载授权的曲目只能在线播放。

### Release 构建

签名信息从 `local.properties` 或环境变量读取，未配置 keystore 时产出未签名包，方便 CI 校验混淆结果和包体积：

```bash
export RELEASE_STORE_FILE=/path/to/release.jks
export RELEASE_STORE_PASSWORD=...
export RELEASE_KEY_ALIAS=...
export RELEASE_KEY_PASSWORD=...
./gradlew :app:assembleRelease
```

对应的 `local.properties` 键名为 `releaseStoreFile`、`releaseStorePassword`、`releaseKeyAlias`、`releaseKeyPassword`。

## 质量保障

```bash
./gradlew ktlintFormat   # 按 .editorconfig 格式化
./gradlew ktlintCheck    # 只检查
./gradlew detekt         # 静态分析，配置在 config/detekt/detekt.yml
./gradlew testDebugUnitTest              # JVM 单测（Robolectric / MockWebServer / Turbine）
./gradlew connectedDebugAndroidTest      # Compose UI 测试，需要连接设备
```

GitHub Actions 在 push 和 PR 时跑 ktlint、detekt、单测、Android lint 和 debug 构建，配置见 `.github/workflows/android.yml`。

## 版权边界

默认样例曲目来自 Internet Archive 公开音频页面，代码中保留许可证名称和来源页链接。接入 Audius 时，播放授权和下载授权分开处理：`is_stream_gated` 的曲目不进入列表；只有 `is_downloadable` 且 `access.download=true` 且未 download-gated 的曲目才开放离线。

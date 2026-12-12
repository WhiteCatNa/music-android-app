# 自由乐库

中文 Android 音乐播放器，使用 Kotlin、Jetpack Compose 和 Media3。首页提供搜索、推荐、歌手精选、歌单、收藏和本地音乐。点一首歌后可以留在原页继续选歌，也可以点底部的迷你播放器进入黑胶播放页。

<p>
  <img src="docs/screenshots/home.png" width="24%" alt="发现页和快捷入口">
  <img src="docs/screenshots/search.png" width="24%" alt="聚合搜索与来源标记">
  <img src="docs/screenshots/player.png" width="24%" alt="全屏黑胶播放器">
  <img src="docs/screenshots/library.png" width="24%" alt="收藏列表">
</p>

上图为 Compose 测试画面，普通音频使用虚构歌曲和示例平台标记。实际搜索结果取决于音乐服务、地区和网络。另见[小屏续播](docs/screenshots/small.png)、[小屏播放页](docs/screenshots/player-small.png)及[播放队列](docs/screenshots/queue.png)。

[1.8 更新与测试记录](docs/release-1.8.md) · [检测搜索结果](docs/screenshots/audio-check.png) · [1.7 更新记录](docs/release-1.7.md) · [歌词界面](docs/screenshots/lyrics.png) · [音源检测](docs/screenshots/sources.png)

## 自己搜歌

在「全部」输入歌手或曲名，可同时查本机、B 站精选和在线来源。「在线」不查手机曲库。「网易云」「B 站」「本地」分别只查相应来源。空白搜索页提供常听歌手入口。选中名字后仍可编辑关键词。

**按歌手找版本**。例如搜「周董 晴天」，已收录的歌手别名会转成标准名称。网易云优先展示艺人和歌名匹配的录音。B 站优先展示曲名匹配且由已有记录中的相关账号发布的投稿。仍应核对演唱者，普通投稿可能是翻唱或现场版本。

**从网易云链接查歌**。在「全部」「在线」或「网易云」粘贴完整单曲链接或公开歌单链接。应用仅提取作品类型和编号，不打开分享页面，不保留多余的分享参数。每次最多展示 50 首符合条件的歌单曲目。短链接、登录后才能访问的歌单和私人歌单不受支持。

**检查本次搜索结果**。点搜索页右上角的「检测音轨」，每组最多测 6 首。同时最多检测 2 首，等候期间仍能返回原列表。检测不会自动播放。选歌后，本组已有音频响应的歌曲会组成播放队列。只读开头不能保证能听完，播放时仍会复查权限和音轨。

网易云的访客检索会批量核对歌曲信息，过滤明确受限、下架、试听和缺少免费标记的结果。候选曲点播时重新查权限、校验音频长度。若当前网络或授权无法取得完整音轨，在提示条或「歌曲信息」点「搜其他版本」换源搜索，再由你选择要听的录音。

进入「搜索」并选「B 站」，输入歌名、歌手或两者的组合，例如「周杰伦 晴天」。停顿片刻后会自动查询。也可以直接粘贴 BV 号或形如 `https://www.bilibili.com/video/BV1ua411p7iA/` 的完整视频链接。应用只提取编号，不打开网页，不跟随短链接。

- 「全部」和「在线」会同时显示匹配的精选曲目和 B 站在线结果。点「查看更多」能切到 B 站完整列表，点「加载更多 B 站音乐」能继续查下一页。同一 BV 号只显示一次。
- 在「歌手精选」中选好歌手或输入关键词，点「去 B 站搜」就能带着当前搜索词查找目录外的作品。
- 在线结果显示投稿标题和 UP 主。按音乐分区、标题、标签和时长过滤明显的翻唱、乐评、片段和合集，不能保证每条都是官方原唱。当前仅收录 90 秒至 15 分钟的单集作品，有些合适的版本可能被过滤。
- 点击后核对作品编号、投稿账号、时长、播放权限和音轨。若只有视频、试看或受限音轨，应用会提示不可用。搜索、收藏或加入歌单均不会预先加载媒体。
- 访客检索受平台策略、网络和地区影响。搜索服务暂不可用时可重试，也可输入 BV 号直接查作品信息。若播放服务同样不可用，仍然无法收听。

[搜索界面示例（使用模拟数据）](docs/screenshots/bili-search.png)

## 歌手精选 · 纯音频

从「发现」打开「歌手精选 · 纯音频」，可以按主唱或组合浏览 35 组艺人的 87 首作品，包含华语、欧美、日语和韩语曲目。总列表轮流展示各组作品，选歌手后只用匹配结果组成播放队列。合作曲目可以通过不同表演者的名字找到。

- 支持用曲名、简繁体歌手名或常用别名搜索。在「全部」「在线」或「B 站」搜「周杰伦」「JJ Lin」「G.E.M.」「陳奕迅」均可。点「全部」后的首数可以展开本次匹配的完整列表。
- 目录可以离线查看。播放时使用应用内的 Media3 播放器，只请求独立音轨。支持收藏、加入歌单、后台收听和锁屏控制，不打开其他应用。
- 优先使用 64 kbps AAC，每小时约 29 MB。该档缺失时优先使用 132 kbps，其次为 192 kbps。实际流量还包括曲目信息、缓冲、拖动进度和网络重试。

[全部作品与发布记录](docs/artists.md) · [周杰伦曲目](docs/jay-chou.md) · [搜索结果](docs/screenshots/jay-search.png) · [小屏目录](docs/screenshots/artists.png)

曲目依据历史投稿记录整理。平台必须允许匿名访问并提供完整独立音轨，应用才会播放。尚未在中国大陆网络实测这些曲目的可用性。

## 在应用内听歌

- 在「全部」搜索歌名或艺人，B 站结果单独列出，下方显示手机里的歌曲以及网易云、Audius 和 Jamendo 返回的结果。点歌曲直接交给应用内的 Media3 播放器。切换到「在线」只查询网络来源。
- 「本地」只检索设备上的音乐。搜索周杰伦时也会匹配周杰倫、Jay Chou 和 JayChou。输入的关键词不会送到在线曲库。搜索结果与其他页面共用收藏、歌单和播放队列。
- 在播放页点右上角的「歌曲信息」，可以查看音源、授权和下载权限。来源链接可长按复制。没有外部播放器或网页跳转。
- 平台可用性取决于当地网络和访客权限。应用没有内置配乐包。在线服务无法提供歌曲时可换关键词或切到本地音乐。

## 音源检测与歌词

- 在「设置 → 音源检测 → 开始检测」检查当前网络。应用同时用四个固定关键词查询，逐项更新结果。B 站另用目录内《最伟大的作品》检测已知作品，其他平台取首条候选。检测不修改队列，点「播放」后才会替换当前队列。
- 搜索失败时仍可能播放已知作品，搜索有结果时也可能拿不到音轨。检测只读取少量媒体数据。B 站、Audius 和 Jamendo 最多各读 1 KiB，网易云最多读 16 KiB。实际传输额外包含元数据、协议和缓冲开销。样本响应不能代表整个平台的授权，也不能证明歌曲能播完。
- 播放页点「歌词」后才查询。先找本机导入文件，网易云按歌曲 ID 请求。其他已知艺人的在线歌曲按曲名和艺人请求 LRCLIB，只接受时长误差不超过 4 秒的匹配。不会上传本地歌曲信息或用 UP 主名字猜艺人。点带时间的某行可跳到对应位置。
- 可选「导入歌词」读取 UTF-8 或 GB18030 编码的 LRC、纯文本文件，最大 256 KiB。解析成功后按曲目保存在应用私有目录，再次导入可替换。

## 功能

- 首页优先加载网易云热歌候选。600 毫秒后仍在等待时并发获取 Audius，网易云请求最多等待 3 秒。两者不可用时仍可打开歌手精选、已下载歌曲和本地音乐
- 搜索歌曲、艺人、专辑，支持按来源筛选。本地页按加入时间和歌曲 ID 逐页加载，曲库变化后自动刷新
- Media3 ExoPlayer 支持后台播放、通知栏控制、锁屏控制、音频焦点和拔耳机自动暂停
- 可搜索的播放队列、随机播放、单曲与列表循环、进度拖动。重新打开应用时恢复队列、播放模式和位置，等待用户主动续播
- 迷你播放器与完整播放页，展示曲目授权信息和来源链接
- 收藏、歌单、播放历史保存到 Room。可选歌单或新建，支持整单播放、排序、移除和删除确认
- WorkManager 离线下载支持断点续传、取消、重试、前台进度通知与磁盘空间校验
- 仅对 `downloadAllowed=true` 且存在 `downloadUrl` 的曲目开放下载
- 设置页提供音源检测、主题（跟随系统/深色/浅色）、动态取色和仅 Wi-Fi 下载
- Material 3 主题支持自适应布局、edge-to-edge 与启动画面

## 断网时听歌

- 首次启动还没有歌曲时，点「开启本地曲库」即可申请音频权限。拒绝授权仍能使用在线曲库。
- 本地歌曲和已下载的音乐可以先播放。在线曲库请求最多等待 8 秒。超时后仍保留已找到的本地结果，没有结果时可点「重试」。这个时限不影响播放和下载。
- [查看 320 dp 小屏的超时界面](docs/screenshots/offline.png)

## 使用播放队列

- 在首页或搜索结果中，点歌曲旁的列表加号，再点「加入播放队列」即可排到队尾。当前歌曲会继续播放，已在队列中的歌不会重复添加。
- 点迷你播放器右侧的队列图标，或在播放页点「播放队列」。面板会滚动到正在听的歌。可以按曲名或艺人筛选，点「定位」可清空筛选并回到当前歌曲。
- 点搜索结果会在原队列里切歌。移除只影响队列，歌单和音频文件会保留。
- 播放器打开歌曲时会检查下载文件。排队后才下完的歌也能离线播放。同一段播放中拖动进度条时沿用当前音源。

## 从 1.0 恢复收藏和歌单

当前正式版应用 ID 为 `io.github.freemusic`，调试版为 `io.github.freemusic.debug`。仓库里的早期安装包使用 `com.example.freemusic`。Android 会隔离不同应用 ID 的数据。请保留旧应用，确认恢复成功后再决定是否卸载。

- 同一应用 ID 且签名匹配时，启动后会读取旧版的 `library` 偏好设置。缺少音频权限的条目会保留，授权后重试。
- 如果已有旧版的 `library.xml` 备份，请在原设备打开「设置 → 导入 1.0 收藏与歌单 → 选择备份文件」。导入会合并同名歌单并跳过重复歌曲，本地歌曲依赖原设备的 MediaStore ID。
- 旧版没有内置导出按钮。若自己的原设备上安装的是可调试的 1.0，可在已授权的开发电脑上用下面的命令获取这份偏好设置。命令适用于 Bash，设备上需保留旧应用。仅在命令成功且文件内容是 XML 后复制回手机导入。

```bash
adb exec-out run-as com.example.freemusic cat shared_prefs/library.xml > library.xml
```

备份只包含收藏和歌单引用。音频文件、下载缓存、播放位置不会随它迁移。导入支持最大 1 MiB 的旧版 XML。

## 架构

分三层，依赖方向由外向内收敛到 `domain`：

```text
ui/          Compose 界面、交互状态与 ViewModel
domain/      Track/PlayerState/Outcome 等模型、仓库接口、用例
data/        Room、DataStore、MediaStore、网络曲库、歌词、音源检测与下载的具体实现
player/      MediaSessionService 与 MediaController 桥接层
di/          Hilt 模块，把 data 层实现绑定到 domain 接口
```

关键取舍：

- 仓库层统一返回 `Outcome<T>`（`Success` / `Failure(AppError)`），把网络异常在边界处收敛成有限的错误类型，UI 只负责映射成文案。
- 音频播放由 `PlaybackService` 持有的 ExoPlayer 管理，`PlayerConnection` 通过 `MediaController` 监听并暴露成 `StateFlow<PlayerState>`，进程被杀后重连也能恢复。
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

| 音源 | 查询与播放方式 | 下载 |
| --- | --- | --- |
| [网易云音乐](https://music.163.com/) | 公开热歌榜、关键词查询、单曲与公开歌单链接、歌曲详情和访客可用的 MP3 外链。时长或权限无法核实时不播放 | 仅在线播放 |
| [Audius](https://docs.audius.co/api) | 首页备用推荐和搜索请求公开 API。过滤已删除、受限、不可用或不允许播放的曲目。通过官方流媒体接口播放 | 仅平台明确允许时可用 |
| [Jamendo](https://www.jamendo.com/) | 使用 [Openverse 音频接口](https://api.openverse.org/v1/) 查询 Jamendo 的音乐分类。保留有歌名、艺人、认可的 CC 许可、时长至少 60 秒及 Jamendo HTTPS 音频和来源链接的 MP3 | 仅播放 |
| [哔哩哔哩](docs/artists.md) | 精选列表在设备上筛选。搜索页可按关键词在线检索音乐区，也可按 BV 号查作品。播放时仅读取独立 AAC 音轨 | 仅在线播放 |
| 本地 | 通过 Android MediaStore 获取用户允许读取的音频 | 已在手机上 |

在搜索页输入关键词后，「全部」和「在线」在停顿 300 毫秒后查询网易云、Audius 和 Openverse，停顿 400 毫秒后查询哔哩哔哩。「网易云」只查网易云音乐。「B 站」只联网查询哔哩哔哩。「本地」只检索设备。识别出的 BV 号和完整视频链接只用于查询哔哩哔哩。网易云单曲与歌单链接只向网易云查询对应的数字编号。

哔哩哔哩关键词检索使用访客会话。应用从官网响应头取得访客标识 `buvid3`，按公开的网页导航参数构造音乐区查询，访客信息在内存中最多复用 15 分钟，不读取浏览器登录信息。查询与播放均依赖网页接口，接口变更可能导致失败。点歌时通过访客导航参数请求 `/x/player/wbi/playurl`。只在连接故障或服务器 5xx 时尝试同一档 AAC 的一个备用地址。遇到授权限制直接停止。

在线查询分别限制为 8 秒，单个服务出错不会移除其他结果。接口返回的链接仍可能过期、限流或受地区限制。联网播放时从对应平台加载音频与封面。

可以通过环境变量 `AUDIUS_API_KEY` 或本机 `local.properties` 中的 `audiusApiKey` 配置 Audius 的公开 API key。只有发送至 `api.audius.co` 的 HTTPS API 请求会携带该参数。请勿在应用内放入账号密码或开发者私钥。Openverse 使用匿名查询，可能触发频率限制。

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

GitHub Actions 在主分支推送和 PR 时检查代码、执行单元测试、构建 Debug 与混淆 Release 包，并在 API 33 模拟器运行界面测试。手动运行工作流会覆盖 API 26、29、33、35。配置见 [Android CI](.github/workflows/android.yml)。

运行 `./gradlew :app:testDebugUnitTest --rerun-tasks` 后可在 `app/build/reports/screens/` 查看测试生成的首页、暗色搜索页、收藏、小屏、播放页、队列、歌词、音源检测、搜索音轨检测和纯音频目录截图。设备上的音频焦点、真实网络、锁屏控制和起播耗时仍需单独验证。

## 版权边界

旧版示例曲目仅用于兼容历史记录和自动化测试，不混入新搜索结果。Audius 曲目必须同时符合 `is_downloadable`、`access.download=true` 和未设置下载门槛三个条件，才能提供下载。Jamendo 的授权类型和版本来自 Openverse 的元数据，详情中保留原作品来源。播放权限和再分发权限应分别确认。

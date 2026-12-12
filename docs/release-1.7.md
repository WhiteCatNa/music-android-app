# 自由乐库 1.7 更新与验证记录

2026 年 12 月 12 日 · Android 8.0 及以上 · `versionCode 8`

## 能否免费听原唱整曲

目前无法确认任何指定录音在中国大陆网络的实时可播性。项目增加了网易云访客查歌和点播，更新了哔哩哔哩的音轨获取方式。两者都可能受到平台策略、地区、账号状态或作品授权的影响。这个版本不使用登录凭据，不收录试听片段作为整曲，也不会打开外部网页播放。

[87 条精选记录](artists.md)按第一位表演者分为 35 组，其中[周杰伦 20 条](jay-chou.md)。本次没有按可用歌曲给这些记录计数。精选之外可以搜索其他歌手，热门音乐也不需要预先收入目录。普通投稿可能包含现场或翻唱，MV 可能有对白、前奏和片尾。

## 搜索和播放

- 在「全部」或「在线」输入歌手、歌名，也可只选「网易云」「B 站」「本地」。已知歌手的简繁写法和别名会归并。本地搜索可以跨艺人、歌名、专辑匹配组合词。B 站可粘贴完整作品链接或 BV 号，提取后不会访问用户粘贴的网页。
- 网易云访客查询最多取 30 个候选。按歌曲详情过滤权限、下架和明显的片段标记，接受 1 至 30 分钟的录音。首页优先请求热歌榜，若 600 毫秒后仍未完成也请求 Audius。网易云等待上限 3 秒。歌曲列表只请求资料和封面，点歌后才取媒体。
- 网易云点播时复查编号和时长，公开外链至多跟随两次跳转，仅接受平台的 HTTPS 音频域名。取前 16 KiB 及响应中的文件总长度，依据 MP3 帧、码率或帧数估算时长，允许 3 秒或 2% 中较大的误差。无法确定时拒绝播放。大标签、特殊封装或不返回总长度的真实整曲也可能被过滤。通过检查不能保证全程网络稳定。
- B 站通过访客导航参数查询 WBI 播放清单，仅接收公开的独立标准 AAC 音轨。优先选 64 kbps，其次 132、192 kbps。打开音轨时遇到连接中断、超时、域名解析失败或 HTTP 5xx，可临时改用同档音轨的一个备用节点。保留读取位置，遇到 HTTP 403 不换节点。临时地址不会写入队列或歌单。
- 不能播放时，错误提示或「歌曲信息」中的「搜其他版本」可带歌手和曲名重新查询。换录音前需要自己选曲。本地文件名不用于跨平台查询。播放失败后按「下一首」可重新准备播放器。
- 点「歌词」才查询。网易云使用歌曲编号，其他有明确歌手的在线曲目使用 LRCLIB 的歌名、艺人和时长匹配。可自行导入不超过 256 KiB 的 LRC 或纯文本，保存在应用私有目录。带时间的歌词可点按跳转。

[搜索界面](screenshots/cloud-blank.png) · [B 站结果](screenshots/bili-search.png) · [歌词](screenshots/lyrics.png) · [音源检测](screenshots/sources.png)。截图使用测试数据。

## 真实网络记录

北京时间 19 时 20 分复测以下六个公开查询。云端代理在 HTTPS 隧道建立阶段全部返回 `CONNECT 403`。每次目标 HTTP 状态均为 `000`，收到的目标响应为 0 字节。此时请求尚未到达服务，不能据此判断平台已拒绝播放或接口可用。

| 服务 | 本次网络检查的路径 | 在手机上用什么复核 |
| --- | --- | --- |
| 哔哩哔哩 | `api.bilibili.com/x/web-interface/view?bvid=BV1ua411p7iA` | 搜周杰伦，另点已知作品《最伟大的作品》 |
| 网易云音乐 | `music.163.com/api/search/get/web?type=1&limit=1&offset=0&s=Eason` | 搜陈奕迅，核对候选曲权限及实际音频 |
| 网易云热歌 | `music.163.com/api/playlist/detail?id=3778678&n=30` | 看首页推荐来源，失败时检查备用推荐 |
| Audius | `api.audius.co/v1/tracks/search?query=RAC&limit=1` | 查 RAC 并播放一首 |
| Jamendo 检索 | `api.openverse.org/v1/audio/?source=jamendo&category=music&q=RAC` | 查 The.madpix.project 并播放一首 |
| LRCLIB | `lrclib.net/api/search?track_name=Hello&artist_name=Adele` | 打开符合条件的在线曲目歌词页 |

网络检查仅用来区分代理与目标服务响应。可在自己的网络上用公开元数据请求复核连接。

```bash
curl -sS --max-time 9 -o /dev/null -w 'proxy=%{http_connect} http=%{response_code} received=%{size_download}\n' \
  'https://api.bilibili.com/x/web-interface/view?bvid=BV1ua411p7iA'
```

## 设备复核

1. 分别用大陆 Wi-Fi 和移动数据打开「设置 → 音源检测 → 开始检测」。检测只使用固定关键词，不上传播放历史。B 站使用固定作品测试音轨，可以区分关键词检索故障和已知作品播放故障。其他三家使用检索的第一条候选。
2. 「音频已响应」表示媒体头部符合预期。B 站、Audius 和 Jamendo 各读取最多 1 KiB，网易云最多 16 KiB。网络实际用量会包含元数据、协议和缓冲。点「播放」才会替换当前队列。
3. 检查周杰伦和其他歌手的发布者、歌名和音源，核对实际演唱者与录音版本。完整听完一首，再测试跳到靠近结尾的位置。锁屏后检查通知栏暂停、续播、切歌和耳机拔出。长时间待机、音频焦点和真机流量仍待实测。
4. 若 B 站采用 64 kbps 音轨，4 分钟约 1.92 MB，每小时约 28.8 MB。132 和 192 kbps 每小时约 59.4 和 86.4 MB。理论值未计入其他请求、重试或拖动进度。

## 可复核测试

- 131 项 JVM 和 Robolectric 用例通过，包含 21 项 Compose 界面测试，无失败或跳过。
- Android 8.0 模拟器的 16 项设备测试通过。Media3 播放测试使用模拟服务响应和真实编码的合成静音 AAC、MP3，验证只有音频轨、能解码、能跳到第 60 秒继续播放。另用本地 WAV 验证首曲失效后可切下一首，界面停止后播放进度继续推进。未在个人手机上安装。
- 错误恢复用例首次单独运行时，等待提示超时。空闲环境复测通过。加入首页就绪检查后，最终完整测试通过。
- ktlint、detekt、Android Lint、调试版、测试版和 R8 混淆版构建均通过。构建期间 Moshi 提示未来版本将移除 Kapt 支持。
- 核对了 87 条目录的 BV 号、发布账号、标题与流量估算，并检查主应用包不含合成媒体、Open Lo-Fi 或外跳搜索页面。未配置发布密钥，Release 包未签名。
- 调试包与上次交付的 1.6 调试包同为 `io.github.freemusic.debug`，签名证书相同。模拟器已执行覆盖安装，最终安装文件的 SHA-256 与交付文件一致。

| 文件 | SHA-256 |
| --- | --- |
| `FreeMusic-1.7-debug.apk` | `4908ed257fbaae50236ea0f738e0dd3b54645416e9848273e93cb24eff39b4e7` |
| 调试证书 | `8832ab698af3d7e88ae89568bef801ff9e334963c39d6cea4c9c6516d1f46c54` |

```bash
./gradlew :app:ktlintCheck :app:detekt :app:testDebugUnitTest :app:lintDebug \
  :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleRelease
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r io.github.freemusic.debug.test/com.example.freemusic.HiltTestRunner
```

上述设备命令用于专用测试设备或模拟器。日常安装只需签名的主 APK。测试 APK 包含合成静音素材，主 APK 不需要这些文件。可用 `ffmpeg -f lavfi -i anullsrc=channel_layout=mono:sample_rate=22050 -t 75 -c:a libmp3lame -b:a 16k silent-stream.mp3` 生成同类 MP3 测试素材。AAC 的生成命令见[周杰伦曲目说明](jay-chou.md)。

## 接口资料

- [哔哩哔哩播放清单及独立音频字段的社区整理](https://github.com/pskdje/bilibili-API-collect/blob/HEAD/docs/video/videostream_url.md)
- [网易云访客查询和外链的公开使用示例](https://github.com/jsyjst/Yuan-SxMusic/blob/15c88302fe04dd485499a370ac744e4031378c74/README.md)与[另一份客户端示例](https://github.com/Sorihiko/DangoMusic/blob/a104312f2ee978ad812941a7304720377841fa44/common/core/src/main/kotlin/me/sorihiko/dango/music/NeteaseApi.kt)
- [Audius API](https://docs.audius.co/api) · [Openverse API](https://api.openverse.org/v1/) · [LRCLIB](https://lrclib.net/docs)

社区资料用于核对请求形式，不构成平台对接口或曲目可用性的承诺。

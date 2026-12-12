# 自由乐库 1.9.2

2026 年 12 月 13 日 · Android 8.0 及以上 · versionCode 12

修正了 1.9.1 查询 B 站账号音频投稿时使用的账号参数。保留公开自建收藏夹修复、账号切换、纯音频播放和逐首检测。

## 在 App 里找歌

| 想找什么 | 操作 |
| --- | --- |
| 一首歌的不同版本 | 在「搜索 → 全部」输入歌手和歌名，如「周杰伦 晴天」「林俊杰 江南」。点「检测音轨」后，选择有响应的版本，核对演唱者 |
| 发布者的视频投稿 | 粘贴 UP 主主页或输入 `UID1745584728` 查杰威尔音乐。可以在编号后加空格和歌名。视频投稿只播放独立 AAC 音轨 |
| 同一发布者的音频投稿 | 点「看音频投稿」，保留账号和关键词。也可粘贴空间的音频页链接，或在 UID 编号后加 `/au`。每次最多取 30 条，在手机上按标题匹配关键词，点「加载更多」继续查下一页 |
| 已知的作品或收藏夹 | 输入 `BV1ua411p7iA` 可以定位《最伟大的作品》的历史投稿。也可以粘贴公开收藏夹链接，支持新版 `/list/ml…` 路径。「存为歌单」只保存本次已加载的曲目 |

<p>
  <img src="screenshots/publisher-video.png" width="30%" alt="杰威尔音乐的视频投稿无法连接时显示本机精选">
  <img src="screenshots/publisher-audio.png" width="30%" alt="查询同一个账号的音频投稿">
  <img src="screenshots/collection.png" width="30%" alt="保存当前的收藏夹结果">
</p>

图中使用目录和模拟数据。发布者和演唱者可能不同，有些账号只发布视频。音频投稿接口失败或返回空结果时，不会使用视频列表填充。音频列表没有给出权限信息时，检测和播放都会先查单曲详情，拒绝限制访问和只有试听的曲目。检测有响应不能保证全曲能播完。

**用量估算**　MV 优先选择 64 kbps 音频，约 29 MB/小时。若只有 132 或 192 kbps 音轨，约 59 或 86 MB/小时。原生 AU 使用普通 192 kbps 音频，约 86 MB/小时。没有可用的独立音频时停止播放，不回退到视频或打开外部页面。实际读取量见「设置 → 播放流量」。

## 为何需要更新

[社区整理的空间接口说明](https://github.com/ILoveScratch2/bilibili-api-collect-new/blob/bee4521ead2aa3699d0c77455616101a241c123f/docs/user/space.md)中，账号音频投稿的参数表与同页请求示例不一致。1.9.1 按参数表实现，旧的模拟测试也按这张表断言，漏掉了差异。对照请求示例、[一个网页客户端](https://github.com/jiuyang5354/bilibili-margin/blob/e19b5d59a8463b7c24c93e44bf000b3b20642af0/src/content/api/space-content.ts#L26)和[一个 Android 客户端](https://github.com/jay3-yy/BiliPai/blob/1df2f37e78d8c64a4238fecf0f6eb38934241d8b/core-data/src/main/java/com/android/purebilibili/core/network/ApiClient.kt#L2428-L2432)，这次分别核对了两个请求。

| 接口 | 账号字段 | 关键词处理 |
| --- | --- | --- |
| `/audio/music-service/web/song/upper` | `uid` | 只传账号、页码、每页条数及排序。关键词在本机匹配 |
| `/x/space/wbi/arc/search` | `mid` | 可按账号和关键词查投稿，在本机筛选音乐内容 |

## 验证范围

- 通过 209 项 JVM 和 Robolectric 测试，包括 31 项 Compose 界面测试，未跳过用例。三项账号音频查询测试在 1.9.1 上失败，修复后全部通过。以公开示例账号 `8047632` 为例，测试确认请求使用 `uid=8047632`，并检查返回内容属于该账号。
- ktlint、detekt 和 Android Lint 检查通过。从调试 APK 的运行时注解核对了账号音频投稿接口的字段，确认包含 `uid` 和 `pn`。调试包签名与 1.9、1.9.1 相同。

| SHA-256 | 本次构建的校验值 |
| --- | --- |
| FreeMusic-1.9.2-debug.apk | `9abc1a25fb897cc1464a47b8f95ff971a95824e73de4afa43e1d22da219d1d0c` |
| 调试签名证书 | `8832ab698af3d7e88ae89568bef801ff9e334963c39d6cea4c9c6516d1f46c54` |

本次云端环境尝试访问 B 站、网易云音乐、Audius、Openverse 和 LRCLIB 时，代理在建立连接前返回 403。没有收到平台响应。没有连接用户的个人手机，尚未核实中国大陆网络下任一指定原唱整曲的实时授权与播放情况。App 保留了[涉及 35 组艺人和 39 个账号的 87 条历史投稿](artists.md)，其中 20 条与周杰伦有关。

另见[公开收藏夹属性和权限复查](release-1.9.1.md)、[切换版本、播放流量及测试复现方法](release-1.9.md)。

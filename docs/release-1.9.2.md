# 自由乐库 1.9.2

2026 年 12 月 13 日 · Android 8.0 及以上 · versionCode 12

修正了 1.9.1 查询 B 站账号音频投稿时使用的账号参数。保留公开自建收藏夹修复、账号切换、纯音频播放和逐首检测。

## 在手机上更新

使用随本次交付提供的 `FreeMusic-1.9.2-debug.apk`。如果已安装同一签名的 1.9 或 1.9.1 调试版，直接打开文件，按系统提示更新。遇到签名冲突时，请保留旧应用，先核对文末的证书指纹。卸载可能清除本机歌单、收藏和播放记录。GitHub Actions 生成的调试包使用运行环境的证书，签名可能不同。

更新后，进入「设置 → 音源检测」点「开始检测」。B 站会分别检查搜索和《最伟大的作品》的已知投稿。检查不会改动队列。检测结果可以复制，内容包括 App 版本、平台和检查状态。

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

## 断网时能查到什么

在 Android 8.0 模拟器上，将 1.9 的混淆测试版升级到 1.9.2。测试使用调试证书签署的副本，逐项核对了未签名包中的 714 个文件，签名后内容一致。关闭 Wi-Fi 和移动数据，确认系统没有默认网络，依次做了六次操作。

1. 分享 `BV1ua411p7iA` 的作品链接，搜到周杰伦《最伟大的作品》。
2. 分享杰威尔音乐的主页，显示该账号已收录的曲目，提示播放需要联网。
3. 点「看音频投稿」，出现重试提示。音频列表不会混入上一步的视频投稿。
4. 点「看视频投稿」，重新显示该账号的本机精选。
5. 分享带附加参数的空间音频页，只保留 `UID1745584728/au`。
6. 分享带 `bvid` 参数的 `/list/ml1052622027` 链接，搜索框保留收藏夹编号 `ml1052622027`。

<p>
  <img src="screenshots/1.9.2-offline-link.png" width="24%" alt="断网分享作品后找到周杰伦的最伟大的作品">
  <img src="screenshots/1.9.2-offline-publisher.png" width="24%" alt="断网分享杰威尔音乐主页后显示本机精选">
  <img src="screenshots/1.9.2-offline-audio.png" width="24%" alt="断网接收音频投稿链接后单独提示重试">
  <img src="screenshots/1.9.2-offline-list.png" width="24%" alt="带作品参数的收藏夹链接只提取收藏夹编号">
</p>

上图为第 1、2、5、6 步的实际画面。六次操作后，底部播放器都保留了升级前的本地测试曲目和暂停状态。测试后已恢复 Wi-Fi 和移动数据。

## 验证范围

- 通过 209 项 JVM 和 Robolectric 测试，包括 31 项 Compose 界面测试，未跳过用例。三项账号音频查询测试在 1.9.1 上失败，修复后全部通过。以公开示例账号 `8047632` 为例，测试确认请求使用 `uid=8047632`，并检查返回内容属于该账号。
- ktlint、detekt 和 Android Lint 检查通过。调试版、设备测试包和 R8 混淆版均构建成功。Moshi 对未来移除 Kapt 支持给出了警告。调试版和混淆版的运行时注解都确认账号音频投稿接口包含 `uid` 和 `pn`。
- 调试包与本次提供的 1.9 和 1.9.1 使用同一份调试签名。Android 8.0 从 1.9.1 覆盖升级，Android 15 从 1.9 覆盖升级。两台模拟器内的安装包与下表中的 APK 校验值一致。
- Android 8.0 模拟器一次通过 21 项设备测试。使用模拟网络响应和合成音频，经 Media3 解码播放。96 秒的双声道 M4A 自然播放到结尾后可以跳回第 60 秒。另一项测试在分片 AAC 的第 4096 字节处断开连接，验证备用节点从同一偏移量开始续播，播放超过 5 秒后再跳到第 60 秒。
- 从调试包、混淆包分别核对了 87 组作品编号和歌名。两个包均未包含 Open Lo-Fi 或自动化测试使用的音频。

### 用历史接口样本核对选流

使用同一版本编译出的类，另在 Robolectric 的 Android 13 和 14 环境各跑了 10 个补充用例。共 20 次通过，单独记录，不计入上述 209 项。样本来自社区文档，全部离线解析。

- [两份 DASH 清单](https://github.com/ILoveScratch2/bilibili-api-collect-new/blob/bee4521ead2aa3699d0c77455616101a241c123f/docs/video/videostream_url.md)分别包含 8 条、15 条视频流和各 3 条音频流。去掉历史 URL 的查询参数，用本地模拟的作品详情和导航响应调用应用的解析器，两次均选中编号 `30216` 的 AAC 音频，备用地址也出自这条音轨。删除音频列表或添加试听、DRM 标记后，解析器停止，不返回视频地址。
- [空间音频](https://github.com/ILoveScratch2/bilibili-api-collect-new/blob/bee4521ead2aa3699d0c77455616101a241c123f/docs/user/space.md)样本可按标题查到 `au257709` 和 `au378521`，账号不符时无结果。列表中的空权限字段不能单独用于播放。[单曲详情](https://github.com/ILoveScratch2/bilibili-api-collect-new/blob/bee4521ead2aa3699d0c77455616101a241c123f/docs/audio/info.md)样本 `au13598` 对应《牵丝戏》，时长 239 秒。
- [公开收藏夹](https://github.com/ILoveScratch2/bilibili-api-collect-new/blob/bee4521ead2aa3699d0c77455616101a241c123f/docs/fav/list.md)样本的属性为 54。识别出收藏夹后，五条非音乐视频均被排除。将属性改成 55 模拟私密收藏夹，或给出不匹配的收藏夹编号，应用均拒绝读取。

### 四个 Android 版本的对照测试

使用仓库已有的 [Android CI](https://github.com/WhiteCatNa/music-android-app/actions/runs/49019259773) 在 [1.9.2 代码提交](https://github.com/WhiteCatNa/music-android-app/commit/e5b99b653af15d8700d5d802f31f4c2536c6eddd)上重新构建。每个系统运行同一组 21 项测试，包含 17 项应用操作和 4 项播放器测试。GitHub 构建和本地交付包分别签名。

| GitHub 模拟器 | 首轮通过 | 结果 |
| --- | ---: | --- |
| [Android 8.0 · API 26](https://github.com/WhiteCatNa/music-android-app/actions/runs/49019259773/job/150776709374) | 21 / 21 | 全部通过 |
| [Android 10 · API 29](https://github.com/WhiteCatNa/music-android-app/actions/runs/49019259773/job/150776709535) | 21 / 21 | 全部通过 |
| [Android 13 · API 33](https://github.com/WhiteCatNa/music-android-app/actions/runs/49019259773/job/150776709188) | 20 / 21 | 切换主题用例等待 10 秒后超时 |
| [Android 15 · API 35](https://github.com/WhiteCatNa/music-android-app/actions/runs/49019259773/job/150776709195) | 21 / 21 | 全部通过 |

Android 13 在相同提交上[单独复测](https://github.com/WhiteCatNa/music-android-app/actions/runs/49019259773/job/150780139651)，21 项全部通过。没有变更等待时限。现有日志不能确定首次主题切换用例超时发生在保存设置还是测试清理阶段。

四组模拟器的播放测试均通过。测试使用应用内的数据源、流量统计与 Media3 解码器。B 站和网易云的 HTTP 响应由测试提供。

### 云端单核软件模拟器上的超时

同一份交付 APK 在没有硬件加速的 Android 15 模拟器上首轮通过 16 项。另有五项超时，分别是播放 96 秒 M4A、快速切歌、替换失败曲目、播放中接收分享，以及跳过失效曲目后继续在后台播放。

单独复测这五项后，快速切歌通过，共通过 17 项。其余四项仍超时。其中接收分享用例在等待 Compose 界面空闲时超时。复测后再次核对了应用包和测试包，校验值没有变化。

这台模拟器息屏和亮屏各测了一次完整 M4A 播放，均未在 190 秒内完成。Android 的音频输出日志分别记录到 1409 和 1330 次缓冲耗尽。GitHub 加速环境通过了同一用例。这些记录表明结果随环境变化，仅凭这些日志无法断定根因。

排查期间临时调整过测试模拟器的系统启动等待和蓝牙，结束后已核对恢复。未改动应用或测试的超时设置。测试设备全部为模拟器。

### 安装包核对

| SHA-256 | 本次构建的校验值 |
| --- | --- |
| FreeMusic-1.9.2-debug.apk | `9abc1a25fb897cc1464a47b8f95ff971a95824e73de4afa43e1d22da219d1d0c` |
| 调试签名证书 | `8832ab698af3d7e88ae89568bef801ff9e334963c39d6cea4c9c6516d1f46c54` |

本次云端环境尝试访问 B 站、网易云音乐、Audius、Openverse 和 LRCLIB 时，代理在建立连接前返回 403。没有收到平台响应。没有连接用户的个人手机，尚未核实中国大陆网络下任一指定原唱整曲的实时授权与播放情况。App 保留了[涉及 35 组艺人和 39 个账号的 87 条历史投稿](artists.md)，其中 20 条与周杰伦有关。

另见[公开收藏夹属性和权限复查](release-1.9.1.md)、[切换版本、播放流量及测试复现方法](release-1.9.md)。

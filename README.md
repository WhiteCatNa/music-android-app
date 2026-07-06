# 自由乐库

一个 Spotify 风格的 Android 音乐 MVP，界面为中文，音乐来源限定为免费授权或公开授权来源。项目不会抓取、破解、绕过付费墙或下载未授权音频。

![应用预览](freemusic-anime-responsive-preview.png)

## 功能

- 首页推荐免费授权曲目
- 搜索歌曲、艺人、专辑，并支持授权后搜索设备本地音乐
- Media3 ExoPlayer 在线播放
- 迷你播放器和完整播放页
- 本地收藏与歌单数据持久化
- 仅对 `downloadAllowed=true` 且存在 `downloadUrl` 的曲目开放离线下载
- 深色霓虹二次元风格 UI、自适应布局、动画高亮和自适应启动图标

## APK

当前调试包在仓库根目录：

```text
freemusic-anime-responsive-debug.apk
```

## 构建

```bash
./gradlew testDebugUnitTest assembleDebug
```

APK 输出位置：

```text
app/build/outputs/apk/debug/app-debug.apk
```

## 版权边界

默认样例曲目来自 Internet Archive 公开音频页面，代码中保留许可证名称和来源页链接。后续接入 Jamendo、Internet Archive Metadata API 或其他曲库时，必须把播放授权和下载授权分开处理；没有明确下载授权的曲目只能在线播放。

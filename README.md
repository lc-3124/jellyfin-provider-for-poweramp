<p align="center"><img src="static/logo.png" width="120" alt="logo"/></p>

<h1 align="center">Jellyfin Provider for Poweramp</h1>

### README文档： [English](README.en.md) | 中文

把 [Jellyfin](https://jellyfin.org) 音乐库通过 Android 的 **Storage Access Framework（SAF）**
暴露成文件夹，让只认本地文件的播放器（主要针对 [Poweramp](https://powerampapp.com/)）也能浏览、
播放、离线缓存你的服务器音乐。软件提供良好的操作界面。

软件提供两个SAF入口：

| 入口 | 用途 |
| --- | --- |
| **Jellyfin Music** | 在线流式播放，边下边缓存，可随意拖动进度。 |
| **Jellyfin Cache** | 离线库。只列出已完整下载的曲目，断网也能播，标签、封面、歌词齐全。 |

> 具体使用注意事项，详见release与软件内的提示

## 声明

> 本项目是 [ishanjain28/jellyfin-saf-provider](https://github.com/ishanjain28/jellyfin-saf-provider)
> 的个人 fork，原始设计与实现归原作者 Ishan Jain 所有。上游已于 2026-12-19 采用 MIT 许可证
> （`issue#5`、`commit#430fae6`）；本 fork 依据 MIT 与 GPLv3 的兼容性，整体以 **GPL-3.0-only**
> 发布，上游的 MIT 版权与许可声明完整保留在 [NOTICE](NOTICE) 中。
>
> **原作者未审阅或背书本项目**，原始项目的功劳归原作者；本 fork 的新增功能与缺陷由本仓库维护者负责。
> 本软件仅供研究学习，不提供任何担保，安装与使用风险自负。

## 关于音质分级

| 档位 | 播放方式 | 缓存文件 |
| --- | --- | --- |
| 无损 | 原文件直出（`static=true`） | `<id>.cache` |
| 中等 | AAC 128 kbps 转码 | `<id>.aac128.cache` |
| 低 | AAC 64 kbps 转码 | `<id>.aac64.cache` |

- 每首歌只保留一份最高音质的缓存；
- 如果指定挡位低于缓存挡位，就会播放缓存的文件而不是远端的；
- 若相反，则会从远端拉取更高音质的来覆盖。

## 截图

<table>
  <tr>
    <td width="25%">
      <img src="https://github.com/user-attachments/assets/d9438c28-11e4-4adc-8d7c-9f2a451d1d6d" alt="image" width="100%">
    </td>
    <td width="25%">
      <img src="https://github.com/user-attachments/assets/52c4f17e-3de0-4199-b119-986495adae8e" alt="image" width="100%">
    </td>
    <td width="25%">
      <img src="https://github.com/user-attachments/assets/978012fc-b35d-43e4-8acc-97568345444b" alt="image" width="100%">
    </td>
    <td width="25%">
      <img src="https://github.com/user-attachments/assets/106693c8-7611-4262-999d-33ae413e13fe" alt="image" width="100%">
    </td>
  </tr>
  <tr>
    <td width="25%">
      <img src="https://github.com/user-attachments/assets/e392bdcd-3268-4e42-a4f7-7d1f8bd794b5" alt="image" width="100%">
    </td>
    <td width="25%">
      <img src="https://github.com/user-attachments/assets/b3e2a72d-865d-41c6-b848-f0de6b61a357" alt="image" width="100%">
    </td>
    <td width="25%">
      <img src="https://github.com/user-attachments/assets/eb478820-82c3-47a4-be82-8e880c576e44" alt="image" width="100%">
    </td>
    <td width="25%"></td>
  </tr>
</table>

## 工作原理

```mermaid
flowchart TB
    Poweramp["Poweramp"]

    JMP["JellyfinMusicProvider<br/>(DocumentsProvider)"]

    subgraph Managers["Core Components"]
        JCM["JellyfinClientManager<br/>Jellyfin SDK + OkHttp"]
        TPM["TrackPlaybackManager<br/>Streaming and caching"]
        RM["Room<br/>Metadata, chunked bitmaps, lyrics"]
    end

    Server[("Jellyfin Server")]
    Cache[("files/jellyfin_tracks/*.cache")]

    Poweramp -->|"SAF (content://)"| JMP
    JMP --> JCM
    JMP --> TPM
    JMP --> RM

    JCM -->|"HTTP / API"| Server
    TPM -->|"Streaming read / write"| Cache

    TPM -.->|"Playback and caching"| RM
    JCM -.->|"Metadata"| RM
```

## 构建

需要 JDK 21、Android SDK `android-36.1` 与 build-tools 36：

```bash
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease    # 开启 R8，使用 debug 证书签名
```

## 已知问题

1. 后台播放可能被系统暂停：请把本应用的电池优化设为“不限制”。
2. 转码档首次播放需要等待服务器启动 ffmpeg（约 1 秒），随后边下边播；波形图在整首下载完后出现。
3. 收藏同步的“取消”只作用于 Poweramp 已经扫描到的曲目，未扫描的远端收藏会被保留。

## 语言

默认跟随系统语言（中文 / 日本語 / 其他为英文），也可以在右上角 ⓘ 中手动指定并持久保存。

## 许可证

本项目整体以 **GNU General Public License v3.0 only（GPL-3.0-only）** 发布，完整条款见 [LICENSE](LICENSE)。

- 上游 [ishanjain28/jellyfin-saf-provider](https://github.com/ishanjain28/jellyfin-saf-provider)
  的原始代码采用 MIT 许可证（Copyright (c) 2026 Ishan Jain），MIT 全文与来源说明见 [NOTICE](NOTICE)；
- 本 fork 的修改与上游代码合并后的整体作品按 GPL-3.0-only 分发。再分发时请保留 MIT 声明与 GPLv3
  许可文本，并按 GPLv3 提供对应源码。

在遵守 GPLv3 的前提下，你可以自由使用、修改、再分发本项目（包括商业用途）。

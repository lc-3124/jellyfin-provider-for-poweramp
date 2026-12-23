<p align="center"><img src="static/logo.png" width="120" alt="logo"/></p>

<h1 align="center">Jellyfin Provider for Poweramp</h1>

### README文档： [English](README.en.md) | 中文

把 [Jellyfin](https://jellyfin.org) 音乐库通过 Android 的 **Storage Access Framework（SAF）**
暴露成文件夹，让只认本地文件的播放器（主要针对 [Poweramp](https://powerampapp.com/)）也能浏览、
播放、离线缓存你的服务器音乐。

软件提供三个入口：

| 入口 | 用途 |
| --- | --- |
| **Jellyfin Music** | 按专辑浏览。在线流式播放，边下边缓存，可随意拖动进度。 |
| **Jellyfin Folders** | 按服务器上的物理目录浏览（厂牌/专辑艺术家 → 专辑 → 曲目）。 |
| **Jellyfin Cache** | 离线库。只列出已完整下载的曲目，断网也能播，标签、封面、歌词齐全。 |

> 两个在线入口共用同一份数据库快照：曲目集合、标签、封面完全一致，只是分组方式不同。
> 在 Poweramp 里同时添加两个根会出现两份同名歌曲，选其一即可。

## 声明

> 本项目是 [ishanjain28/jellyfin-saf-provider](https://github.com/ishanjain28/jellyfin-saf-provider)
> 的个人 fork，原始设计与实现归原作者 Ishan Jain 所有。上游已于 2026-12-19 采用 MIT 许可证
> （上游 issue #5、提交 `430fae6`）；本 fork 依据 MIT 与 GPLv3 的兼容性，整体以 **GPL-3.0-only**
> 发布，上游的 MIT 版权与许可声明完整保留在 [NOTICE](NOTICE) 中。
>
> **原作者未审阅或背书本项目**，原始项目的功劳归原作者；本 fork 的修改与缺陷由本仓库维护者负责。
>
> 发布构建只在 GitHub 本仓库的 Releases 发布，APK 使用 **Android 默认 debug 证书**签名，并非维护者
> 正式发布证书，未经任何安全审计。请自行核对 SHA-256，安装与使用风险自负。

## 截图

<table>
  <tr>
    <td align="center"><img src="static/screenshot-zh-main.png" width="260"/><br/>连接状态与音质选择</td>
    <td align="center"><img src="static/screenshot-zh-table.png" width="260"/><br/>缓存统计表格</td>
  </tr>
  <tr>
    <td align="center"><img src="static/screenshot-zh-delete.png" width="260"/><br/>弹窗式的删除菜单</td>
    <td align="center"><img src="static/screenshot-zh-about.png" width="260"/><br/>语言切换与署名</td>
  </tr>
</table>

## 配色与质感

外观分成两个独立维度：四套固定配色（深海蓝 / 森林绿 / 晴空蓝 / 青草绿）与三种质感
（纯净 / 玻璃 / 纸感），在 ⓘ 弹窗里分别切换，切换后立即生效并保存：

<table>
  <tr>
    <td align="center"><img src="static/style-dark_blue.png" width="200"/><br/>暗色 · 蓝 / 紫 / 红</td>
    <td align="center"><img src="static/style-dark_green.png" width="200"/><br/>暗色 · 绿 / 黄 / 橙</td>
  </tr>
  <tr>
    <td align="center"><img src="static/style-light_blue.png" width="200"/><br/>亮色 · 蓝 / 紫 / 红</td>
    <td align="center"><img src="static/style-light_green.png" width="200"/><br/>亮色 · 绿 / 黄 / 橙</td>
  </tr>
</table>

## 功能

- **三个 SAF 根目录**：在线库支持边下边播；文件夹视图按物理路径组织；离线库只暴露已下完整的曲目。
- **三档音质**：无损 / 中等（AAC 128k）/ 低（AAC 64k）。可以在线转码播放，也可以只用于离线下载。
- **收藏双向同步**（依赖 Poweramp 的 content provider）：“同步点赞”点开弹窗，分两个方向：
  - **拉取**：把 Jellyfin 的收藏**增量**写入 Poweramp（只增不减、不下载）；
  - **推送**：先弹确认框列出将新增/取消的数量，确认后才把 Poweramp 的喜欢**镜像**回 Jellyfin；只改名单，不下载音频。
  - 扫描资料库不再自动同步收藏。
- **完整的元数据**：标题、艺术家、专辑艺术家、年份、音轨/碟号、流派、收藏标记、歌词（含 LRC
  时间轴）、封面，全部通过 SAF 游标提供给播放器，离线库同样可用。
- **扫描与增量同步**：首次全量 4 路并发按专辑抓取、批量写库；之后只同步服务器上近期有变更的曲目
  （通常几秒），数量对不上会自动退回全量并清掉已删除的曲目。
- **缓存管理**：自动按最近最少使用淘汰、补全未完成的下载、按档位统计；点按缓存卡片即可刷新，
  删除操作收进弹窗。
- **已连接卡片**：退出登录、测速（访问 `/System/Info/Public`，结果用气泡提示往返毫秒）都在卡片右侧。
- **缓存统计卡片**：点按即刷新，右上角有刷新图标；收藏和半缓存并排显示。
- **多语言、配色与质感**：自动跟随系统语言，右上角 ⓘ 可手动切换 English / 中文 / 日本語；四套配色
  （暗色蓝紫红、暗色绿黄橙、亮色蓝紫红、亮色绿黄橙）与三种质感（纯净扁平 / 玻璃真实模糊 + 亮边 / 纸感 ink 描边 + 硬阴影）
  各自独立选择，不占主界面空间。
- **凭据安全**：密码与 access token 使用 Android Keystore 中的 AES/GCM 密钥加密后保存。

## 工作原理

```
Poweramp ── SAF (content://) ──> JellyfinMusicProvider (DocumentsProvider)
                                      │
                    ┌─────────────────┼──────────────────┐
                    ▼                 ▼                  ▼
          JellyfinClientManager  TrackPlaybackManager   Room
          (Jellyfin SDK + OkHttp) (流式与缓存)           (元数据、分块位图、歌词)
                    │                 │
                    ▼                 ▼
              Jellyfin 服务器    files/jellyfin_tracks/*.cache
```

- **自描述文档 id**：`trk;专辑;曲目;大小;时长`（在线）与 `ctrk;...`（离线）。SAF 的 `getSize()`
  是同步调用，把大小和时长编码进 id 可以省掉额外的数据库或网络往返。
- **无损档**：每首歌一个稀疏文件，按 256 KiB 分块下载，用 Room 里的位图记录哪些块已落盘，读请求
  缺块时阻塞等待，播放器可以边下边播、任意拖动。
- **转码档**：通过 ProxyFileDescriptor 边转边播，下载完成后原子替换为缓存文件；文件长度用
  码率 × 时长估算。
- **完整缓存命中**：直接返回真实文件描述符，零网络、零代理开销。

## 安装与使用

1. 从本仓库的 [Releases](https://github.com/lc-3124/jellyfin-saf-provider/releases) 下载 APK 安装
   （通用包，含 `armeabi-v7a` / `arm64-v8a` / `x86` / `x86_64`）；
2. 打开应用，填写服务器地址、用户名、密码，登录后会自动扫描资料库；
3. 在 Poweramp 中：*设置 → 资料库 → 文件夹/资料库 → 添加文件夹*，勾选 **Jellyfin Music**、
   **Jellyfin Folders** 或 **Jellyfin Cache** 中的一个；
4. 播放歌曲即可，边听边缓存；已完整的曲目会出现在离线库中。

## 音质分级

| 档位 | 播放方式 | 缓存文件 |
| --- | --- | --- |
| 无损 | 原文件直出（`static=true`） | `<id>.cache` |
| 中等 | AAC 128 kbps 转码 | `<id>.aac128.cache` |
| 低 | AAC 64 kbps 转码 | `<id>.aac64.cache` |

- 每首歌只保留一份缓存，**优先保留更高质量**；降档不会删除已有高质量缓存。
- 播放时若缓存档位 ≥ 当前设置，直接播缓存；否则按当前档位重新转码/下载。
- 转码请求会带唯一的 `playSessionId`，避免服务器复用旧任务导致码率不生效。

## 收藏同步

“同步点赞”点开弹窗，两个方向都要手动触发；

**拉取（Jellyfin → Poweramp）**

- 拉取远端全部收藏，逐首把 Poweramp 里 `rating == 0` 的写成 5；
- 只要还是 0 就会写，Poweramp 资料库重建或清空后也能恢复；
- 只增不减、不下载、不覆盖已有的 1–5 评分。

**推送（Poweramp → Jellyfin，执行前确认）**

- 点击后先计算差异并弹确认框：将新增 X 首、取消 Y 首；没有变化时只提示“已经一致”；
- 确认后，Poweramp 里 `rating` 为 1–5 的曲目全部设为 Jellyfin 收藏；
- Jellyfin 已收藏、但 Poweramp 未喜欢且 Poweramp 曲库中存在的曲目，取消收藏；
- 只改收藏名单，不下载任何音频；缓存由用户自己通过播放或“补全缓存”决定。

> 写入 Poweramp 使用的是它**未公开**的 content provider（`com.maxmpz.audioplayer.data/files`），
> 已在 Poweramp build 1035 上验证可读写；未来版本可能变化，应用会逐条校验并在失败时停止。

## 扫描与增量同步

“扫描资料库”点开弹窗，两个子项：

**全量扫描**

- 按专辑抓取曲目，4 路并发；
- 每张专辑一次批量写入，不再一首一个事务；超过 100 首的合集会翻页；
- 完成后删掉服务器上已经不存在的曲目，并记录同步游标；
- 实测 2,053 张专辑 / 18,670 首约 **83 秒**。
- 服务器上极少数没有专辑归属（`albumId=null`）的曲目按专辑扫不到，会有 1–2 首的缺口，
  在 `ORPHAN_TOLERANCE` 容忍范围内，不影响增量判断。

**增量扫描**

- 用 Jellyfin 的 `MinDateLastSaved` 只取上次同步之后有变更的曲目，实测 **1 秒以内**；
- 游标用服务器本地时间、回退 30 分钟，重复写入是幂等的；
- 增量看不到“删除”，结束时会比对本地与服务器曲目数，本地反而更多就自动退回全量。

> 登录后的首次同步用 AUTO 模式：库为空或数量对不上跑全量，否则跑增量。
> 从旧版本升级上来、本地已经是完整库时，只补游标，不强制重扫。

## 缓存管理

- **刷新缓存统计**：点按缓存统计卡片即可重新计算（不再单独放按钮）；
- **补全未完成的缓存**：只补缺失的分块，失败保留进度；
- **删除（弹窗）**：压缩到上限、未完成的下载、按音质删除（无损 / 128k / 64k，保留收藏）、全部已下载、收藏曲目、重置全部（二次确认）。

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
4. 缓存淘汰、删除、统计都以“真正播放过”的曲目为准，预取不会写入磁盘。
5. 部分定制系统会阉割掉文件选择器的 `saf` 选项；「关于」弹窗内已内置「文件选择器修复」（基于 Shizuku，无 root）子菜单，可临时停用厂商选择器并切换到 Android 自带的 DocumentsUI，选完文件夹后记得恢复。

## 语言

默认跟随系统语言（中文 / 日本語 / 其他为英文），也可以在右上角 ⓘ 中手动指定并持久保存。

## 许可证

本项目整体以 **GNU General Public License v3.0 only（GPL-3.0-only）** 发布，完整条款见 [LICENSE](LICENSE)。

- 上游 [ishanjain28/jellyfin-saf-provider](https://github.com/ishanjain28/jellyfin-saf-provider)
  的原始代码采用 MIT 许可证（Copyright (c) 2026 Ishan Jain），MIT 全文与来源说明见 [NOTICE](NOTICE)；
- 本 fork 的修改与上游代码合并后的整体作品按 GPL-3.0-only 分发。再分发时请保留 MIT 声明与 GPLv3
  许可文本，并按 GPLv3 提供对应源码。

在遵守 GPLv3 的前提下，你可以自由使用、修改、再分发本项目（包括商业用途）。

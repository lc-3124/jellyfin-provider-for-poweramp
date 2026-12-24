<p align="center"><img src="static/logo.png" width="120" alt="logo"/></p>

<h1 align="center">Jellyfin Provider for Poweramp</h1>

### README: English | [Chinese](README.md)

Exposes your [Jellyfin](https://jellyfin.org) music library as folders through Android's **Storage Access Framework (SAF)**, so players that only recognize local files (primarily [Poweramp](https://powerampapp.com/)) can browse, play, and cache your server music offline. The app provides a polished user interface.

The app provides two SAF entry points:

| Entry | Purpose |
| --- | --- |
| **Jellyfin Music** | Online streaming playback, downloading while caching, with free seeking. |
| **Jellyfin Cache** | Offline library. Lists only fully downloaded tracks; playable offline with tags, cover art, and lyrics complete. |

> For detailed usage notes, see the release notes and in-app prompts.

## Notice

> This project is a personal fork of [ishanjain28/jellyfin-saf-provider](https://github.com/ishanjain28/jellyfin-saf-provider).
> The original design and implementation belong to the original author, Ishan Jain. The upstream project adopted the MIT License
> on 2026-12-19 (`issue#5`, `commit#430fae6`); based on the compatibility between MIT and GPLv3, this fork is released
> as a whole under **GPL-3.0-only**. The upstream MIT copyright and license notice are retained in full in [NOTICE](NOTICE).
>
> **The original author has not reviewed or endorsed this project.** Credit for the original project belongs to the original
> author; new features and defects in this fork are the responsibility of this repository's maintainers.
> This software is for research and study only, comes with no warranty, and you install and use it at your own risk.

## Audio Quality Tiers

| Tier | Playback method | Cache file |
| --- | --- | --- |
| Lossless | Original file served directly (`static=true`) | `<id>.cache` |
| Medium | AAC 128 kbps transcoding | `<id>.aac128.cache` |
| Low | AAC 64 kbps transcoding | `<id>.aac64.cache` |

- Only one cache per song is kept, at the highest quality;
- If the requested tier is lower than the cached tier, the cached file is played instead of the remote one;
- If the opposite is true, a higher-quality version is fetched from the remote and overwrites it.

## Screenshots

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

## How It Works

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

## Build

Requires JDK 21, Android SDK `android-36.1`, and build-tools 36:

```bash
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease    # R8 enabled, signed with the debug certificate
```

## Known Issues

1. Background playback may be paused by the system: set this app's battery optimization to "Unrestricted".
2. The first playback at a transcoded tier requires waiting for the server to start ffmpeg (about 1 second), after which it streams while downloading; the waveform appears after the entire track has been downloaded.
3. The "unfavorite" action in favorite sync only applies to tracks already scanned by Poweramp; unscanned remote favorites are retained.

## Languages

Follows the system language by default (Chinese / Japanese / English for others); you can also manually specify it via the ⓘ in the top-right corner, and the choice is persisted.

## License

This project is released as a whole under the **GNU General Public License v3.0 only (GPL-3.0-only)**; see [LICENSE](LICENSE) for the full terms.

- The original code of the upstream [ishanjain28/jellyfin-saf-provider](https://github.com/ishanjain28/jellyfin-saf-provider)
  is licensed under the MIT License (Copyright (c) 2026 Ishan Jain); the full MIT text and source attribution are in [NOTICE](NOTICE);
- The combined work of this fork's modifications and upstream code is distributed under GPL-3.0-only. When redistributing,
  please retain the MIT notice and GPLv3 license text, and provide the corresponding source code under GPLv3.

Subject to compliance with GPLv3, you are free to use, modify, and redistribute this project (including commercial use).

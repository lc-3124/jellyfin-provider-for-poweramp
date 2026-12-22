# v1.0.4 — Jellyfin Provider for Poweramp

> **Unofficial fork / 非官方 fork**
>
> This release is built from a personal fork of
> [ishanjain28/jellyfin-saf-provider](https://github.com/ishanjain28/jellyfin-saf-provider).
> **The original author has not reviewed or endorsed this fork.** All credit for the original
> project belongs to Ishan Jain. Upstream adopted the MIT License on 2026-12-19 (upstream issue #5,
> commit `430fae6`); this fork as a whole is licensed under GPL-3.0-only and retains the upstream
> MIT notice in `NOTICE` (full licence in `LICENSE`).
>
> 本项目是原作者项目的个人 fork，**原作者未审阅或背书本项目的修改**，原始项目的功劳归原作者。
> 上游已于 2026-12-19 采用 MIT 许可证（上游 issue #5、提交 `430fae6`）；本 fork 整体以
> GPL-3.0-only 发布，上游 MIT 声明与 GPLv3 全文分别见仓库的 `NOTICE` 与 `LICENSE`。

## Highlights

**Universal APK** — this build ships `armeabi-v7a`, `arm64-v8a`, `x86` and `x86_64`, so it runs on
32-bit ARM phones, modern ARM64 phones and emulators alike.

**One data source, two views** — `Jellyfin Music` and `Jellyfin Folders` render from the same Room
snapshot; browsing no longer hits the server and both roots always expose the same tracks.

**Scanning** — full scan uses four concurrent album fetches, batch upserts, album pagination and
stale-track cleanup; incremental scan uses `MinDateLastSaved` and usually finishes in under a second.

**Favourites** — “Sync Likes” opens a dialog with **Pull** and **Push**. Pull restores `rating = 5`
whenever Poweramp shows 0. Push previews the change count before touching Jellyfin. **Neither
direction downloads audio any more** — caching is left to playback or the “complete downloads”
action.

**Playback** — transcoded documents advertise `audio/aac`; transcoded playback starts after the
first 32 KiB is buffered instead of waiting for a full read.

**Diagnostics** — a persistent `diag.log` records the playback chain (HTTP status, exceptions,
bytes), exportable from the ⓘ dialog as `Download/JellyfinProvider-diag-*.txt`.

**Fixes since 1.0.0** — server URLs containing whitespace (for example a trailing newline from a
pasted link) are sanitized, which fixes “lossless works but medium/low fails instantly”.

## Signing & verification

The APK is signed with the **default Android debug certificate** (`CN=Android Debug`). It is **not**
signed with a maintainer release key and has **not** been security-audited. Installing it means
trusting an unvetted build; verify the SHA-256 published with the release. No warranty of any kind.

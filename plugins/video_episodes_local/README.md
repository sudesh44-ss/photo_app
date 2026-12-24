# Local Seasons & Episodes List

Standalone, isolated **Glimpse (`v7.0+`)** plugin (`com.glimpse.video.episodes.local`) that groups **only the videos currently stored on the user's phone** into **Season tabs** and an **Episodes list** side drawer inside the video player — **100% offline** (`requiresInternet: false`).

## How Local-Only Grouping Works
- **Official patterns** (`seasonEpisodeRegexes`): Matches `S01E01`, `Season 1 Episode 2`, `1x03` and assigns the extracted season and episode numbers.
- **Unofficial / local patterns** (`episodeOnlyRegexes`): Matches `Ep 1`, `Episode 02`, `Part 3`, or trailing numbers under `defaultSeasonNumber` (`1`).
- **Folder fallback** (`groupByFolderFallback: true`): Groups videos inside the same folder even without episode tags using natural numeric sort.
- **Zero missing episodes** (`hideMissingEpisodes: true`): Only seasons and episodes that actually exist on disk are shown — empty season tabs and missing episode placeholders are never created. Deleted files disappear automatically on refresh.

## Files
- `manifest.json` — Plugin ID, name, version, type (`VIDEO_EPISODES`), `minGlimpseVersion: 7`, `requiresInternet: false`.
- `config.json` — Regex patterns, folder fallback, hide-missing flag, and natural sort configuration.
- `build_plugin.ps1` — One-click PowerShell packager producing `video_episodes_local.videoexclusive`.

## Rebuild `.videoexclusive`
From PowerShell:

```powershell
powershell -ExecutionPolicy Bypass -File "H:\photo_app\plugins\video_episodes_local\build_plugin.ps1"
```

The generated `video_episodes_local.videoexclusive` archive contains `manifest.json` and `config.json` directly at its root with no extra nested folder.

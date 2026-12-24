# Clean Video Title (TVMaze)

Standalone, isolated **Glimpse (`v6.0+`)** plugin (`com.glimpse.video.title.tvmaze`) that resolves a clean official title for local video files using the free **TVMaze** public API (zero API key required).

## Purpose
Converts noisy video filenames (containing episode tags, release years, resolution, or codec markers) into a clean official title string.

- **Input:** Raw video filename, cleaned with `filenameCleanRegex` from `config.json` and sent as `{query}` to `https://api.tvmaze.com/singlesearch/shows?q={query}`.
- **Output:** Official title string read from the JSON field at `titleJsonPath` (`name`).

## Files
- `manifest.json` — Plugin ID, name, version, type (`VIDEO_TITLE`), minimum Glimpse version, and config entry point.
- `config.json` — TVMaze search endpoint, JSON path for the title, and filename cleaning regex.
- `build_plugin.ps1` — One-click PowerShell packager that builds `video_title_tvmaze.videoexclusive`.

## Rebuild `.videoexclusive`
From PowerShell:

```powershell
powershell -ExecutionPolicy Bypass -File "H:\photo_app\plugins\video_title_tvmaze\build_plugin.ps1"
```

The generated `video_title_tvmaze.videoexclusive` archive contains `manifest.json` and `config.json` directly at its root with no extra nested folder.

# Social Downloader

A clean, minimal Android app for downloading videos from Instagram, TikTok, and Facebook directly to your device.

## Features

- **Instagram** — download Reels and posts (one-time in-app login required)
- **TikTok** — download videos without watermark
- **Facebook** — download videos from public posts and Reels
- **Auto-paste** — automatically reads social media URLs from your clipboard when you open the app
- **Custom download folders** — set a global destination or a different folder per platform
- **System theme** — follows your device's light/dark setting, or override it in Settings
- **No tracking, no ads** — fully offline after the initial video fetch

## Screenshots

<p align="center">
  <img src="screenshots/1.jpg" width="22%"/>
  <img src="screenshots/2.jpg" width="22%"/>
  <img src="screenshots/3.jpg" width="22%"/>
  <img src="screenshots/4.jpg" width="22%"/>
</p>

## Requirements

- Android 7.0 (API 24) or higher

## Permissions

| Permission | Reason |
|---|---|
| `INTERNET` | Fetch video metadata and download files |
| `POST_NOTIFICATIONS` | Show download progress notifications |
| `WRITE_EXTERNAL_STORAGE` | Save downloads on Android 9 and below |
| `READ_EXTERNAL_STORAGE` | Access downloads on Android 12 and below |

## Architecture

- **Kotlin + Jetpack Compose** — UI
- **MVVM** — `DownloadViewModel` / `SettingsViewModel`
- **OkHttp** — HTTP requests for video extraction and streaming
- **Jsoup** — HTML parsing for metadata extraction
- **Coil** — thumbnail loading
- **Android DownloadManager** — default downloads (system notifications, background)
- **SAF (Storage Access Framework)** — user-chosen custom download folders

## License

GPL-3.0 — see [LICENSE](LICENSE)

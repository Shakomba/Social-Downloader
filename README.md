# Social Downloader

A clean, minimal Android app for downloading videos and audio from Instagram, TikTok, Facebook, X, and Reddit directly to your device.

## Features

- **Instagram** — download Reels, posts, and `/share/` links (one-time in-app login required)
- **TikTok** — download videos without watermark, native MP3 audio, and full captions
- **Facebook** — download videos from public posts and Reels
- **X (Twitter)** — download videos from public posts
- **Reddit** — download videos with audio automatically muxed (supports `reddit.com`, `/s/` share links, `redd.it`, and crossposts)
- **Audio (MP3) download** — extract and save only the audio track of any supported video as `.mp3`
- **Copy caption** — one-tap copy of the full video caption/description (especially handy for TikTok)
- **Customizable buttons** — hide or show the **Audio MP3** and **Copy caption** buttons individually in Settings
- **Quick Share Mode** — optional mode in Settings where tapping **Share** or **Share MP3** downloads to a temporary cache, opens the Android Share Sheet, and deletes the file automatically after sharing instead of saving it permanently
- **Share to App (Headless)** — share any video directly from social media apps to Social Downloader without opening the app:
  - With **Quick Share Mode ON**: downloads in the background, opens the Share Sheet right over the current app, and deletes the temp file after sharing
  - With **Quick Share Mode OFF**: saves the video permanently in the background without asking for anything else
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
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC` | Download videos shared to the app in the background without opening the UI |
| `WRITE_EXTERNAL_STORAGE` | Save downloads on Android 9 and below |
| `READ_EXTERNAL_STORAGE` | Access downloads on Android 12 and below |

## Architecture

- **Kotlin + Jetpack Compose** — UI
- **MVVM** — `DownloadViewModel` / `SettingsViewModel`
- **OkHttp** — HTTP requests for video extraction and streaming
- **Jsoup** — HTML parsing for metadata extraction
- **Coil** — thumbnail loading
- **Android MediaExtractor / MediaMuxer** — on-device Reddit video+audio muxing and audio-only extraction
- **Android DownloadManager & MediaStore** — default downloads (system notifications, background)
- **SAF (Storage Access Framework)** — user-chosen custom download folders
- **FileProvider** — secure temporary video sharing for Quick Share Mode

## License

GPL-3.0 — see [LICENSE](LICENSE)

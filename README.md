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

> Coming soon

## Requirements

- Android 7.0 (API 24) or higher

## Building

### Debug

```bash
./gradlew assembleDebug
```

The APK will be at `app/build/outputs/apk/debug/app-debug.apk`.

### Release

1. Generate a keystore (one-time):

```bash
keytool -genkeypair -v \
  -keystore app/your-release.keystore \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias your-alias
```

2. Create `keystore.properties` in the project root (this file is git-ignored):

```properties
storeFile=your-release.keystore
storePassword=your-store-password
keyAlias=your-alias
keyPassword=your-key-password
```

3. Build:

```bash
./gradlew assembleRelease
```

The signed APK will be at `app/build/outputs/apk/release/app-release.apk`.

> **Important:** Keep your keystore file and passwords in a safe place. You will need the same keystore to publish future updates to Google Play. Losing it means you cannot update the app.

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

MIT

<p align="center"><img src="docs/logo.png" width="128" alt="Wavo logo"></p>

<h1 align="center">Wavo</h1>

<p align="center">Save TikTok sounds and play them offline. Free, open source, no ads, no account, no subscription.</p>

<p align="center">
  <img src="docs/screenshots/library.png" width="220" alt="Library">
  <img src="docs/screenshots/share.png" width="220" alt="Sharing from TikTok">
  <img src="docs/screenshots/playlist.png" width="220" alt="Playlist">
</p>

## Why

Other sound apps put ads between your sounds, lock playlists behind a subscription, or send your
library to their servers. Wavo does none of that. Everything stays on your phone.

## What it does

- **Share a TikTok to Wavo**: it downloads the sound (with the video's cover as its picture) and keeps it offline.
- **Paste a link** or pick an audio/video file, or record a sound yourself.
- **Playlists** with shuffle, repeat, and drag to reorder.
- **Trim** a sound and remove silence at the end. The original file is never changed.
- **Background playback** with lock screen and headset controls.
- **Spotify (optional)**: when a shared sound is a real song, Wavo looks it up and can add it to one of your Spotify playlists.
- Dutch and English, light and dark theme, built with TalkBack in mind.

## Install

Download the APK from [Releases](../../releases) and open it on your phone (Android 8.0 or newer).

## Build

Needs JDK 21 and the Android SDK (platform 35).

```
gradlew assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`. Unit tests: `gradlew testDebugUnitTest`.

To build Spotify support in, create an app on [developer.spotify.com](https://developer.spotify.com/dashboard)
with redirect URI `wavo://spotify-callback` and add `wavo.spotifyClientId=<your client id>` to `gradle.properties`.
Without it, the app walks the person through this once.

## How it works

- Kotlin, Jetpack Compose, Room, Media3 (ExoPlayer + MediaSession).
- Links are downloaded on the phone itself with [yt-dlp](https://github.com/yt-dlp/yt-dlp) through
  [youtubedl-android](https://github.com/JunkFood02/youtubedl-android). No Wavo server exists.
- Spotify login uses Authorization Code with PKCE, so no secret is stored in the app.

## License

GPL-3.0. See [LICENSE](LICENSE). youtubedl-android is GPL-3.0 too, so forks stay open.

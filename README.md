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

- **Share a TikTok to Wavo**: it downloads the sound (with the video's cover as its picture) and keeps it offline. Photo posts work too.
- **Share from Spotify**: a song, a playlist or an album. For playlists you pick which songs to add; they download in the background into a new Wavo playlist. No Spotify account needed. Spotify only shows the first 100 songs of a shared playlist; for longer ones, export the playlist as CSV (for example with Exportify) and share or open that file with Wavo.
- **Synced lyrics**: lyrics scroll along with the music, like on Spotify, also for a TikTok clip of a song.
- **Save as WAV** to use a sound in other apps.
- **Paste a link** or pick an audio/video file, or record a sound yourself.
- **Playlists** with shuffle, repeat, and drag to reorder.
- **Trim** a sound and remove silence at the end. The original file is never changed.
- **Background playback** with lock screen and headset controls.
- Dutch and English, light and dark theme, built with TalkBack in mind.

## Install

Download the APK from [Releases](../../releases) and open it on your phone (Android 8.0 or newer).

## Build

Needs JDK 21 and the Android SDK (platform 35).

```
gradlew assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`. Unit tests: `gradlew testDebugUnitTest`.

## How it works

- Kotlin, Jetpack Compose, Room, Media3 (ExoPlayer + MediaSession).
- Links are downloaded on the phone itself with [yt-dlp](https://github.com/yt-dlp/yt-dlp) through
  [youtubedl-android](https://github.com/JunkFood02/youtubedl-android). No Wavo server exists.
- Spotify songs are read from Spotify's public pages and downloaded from YouTube Music (Spotify's own audio is encrypted).
- Lyrics come from [LRCLIB](https://lrclib.net). To sync a clip, Wavo compares its beats with the album version of the song.

## License

GPL-3.0. See [LICENSE](LICENSE). youtubedl-android is GPL-3.0 too, so forks stay open.

# FLIXORA 3.0
Native Android rebuild targeting full feature parity with the CineNova reference: discovery, content providers, details, seasons/episodes, Media3 playback, subtitles, downloads, saved library and settings.

## Stack
- Kotlin + Jetpack Compose
- AndroidX Media3 / ExoPlayer 1.5.1 with HLS and DASH
- OkHttp, Retrofit, Moshi
- Room, WorkManager, DataStore

## Initial implementation
The first commit establishes the Android app shell, dark/gold UI foundation, media models, provider registry and ExoPlayer engine. Candidate endpoint hosts were recovered from the supplied APK; their current availability and request protocol still require validation. Provider adapters, complete player controls, download persistence and all remaining screens are follow-on implementation work. No API credentials are hardcoded.

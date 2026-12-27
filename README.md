# FLIXORA 3.0 — CineNova-reference rebuild

A separate native Android application. The legacy FLIXORA app is not used as a code, UI, or playback baseline.

## Visual direction
The supplied CineNova screenshot is the UI reference: near-black/navy surfaces, blue accents, white/gray typography, rounded search and category chips, featured hero, poster carousels, Continue Watching, and Home / Explore / Vault / Me navigation. No gold theme.

## Native Android and universal APK
- Kotlin + Jetpack Compose; no Flutter.
- Single universal APK output. ABI split APK generation is explicitly disabled.
- Minimum Android API 23; compile/target SDK 35.
- AndroidX Media3 / ExoPlayer 1.5.1 with HLS and DASH support.
- Native full-screen player activity, HTTP request headers, subtitle attachment, and Android Picture-in-Picture support.

## Current implementation
- CineNova-style home composition and dark/navy-blue theme.
- Native ExoPlayer playback activity and resource-to-player launch bridge.
- WorkManager download scheduling, progress reporting, cancellation, and app-private media storage.
- MovieBox route inventory and provider endpoint candidates extracted from the supplied reference APK.

## Not yet complete / must be verified
- Displayed home media are temporary fixtures; live home/search/detail data is not wired.
- MovieBox visitor/session request signing and exact payload schemas are not inferred or fabricated. The extracted routes/hosts are candidates, not proof of live availability.
- Provider adapters, season/episode/resource discovery, subtitle search, saved library, durable watch history, complete download-management UI, profile/settings, and player gesture/quality/audio-track controls remain in progress.
- Build CI checks compilation only; playback and downloads still require runtime testing with valid provider resources.

No API secrets or credentials are hardcoded.

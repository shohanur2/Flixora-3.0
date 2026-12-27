# FLIXORA 3.0 — CineNova-reference rebuild

Separate native Android project. The legacy FLIXORA application and its visual system are not the implementation baseline.

## Visual direction
The supplied CineNova screenshot is the UI reference: near-black/navy surfaces, blue accents, white/gray typography, rounded search and category chips, featured hero, poster carousels, Continue Watching, and Home / Explore / Vault / Me navigation. No gold theme.

## Stack
- Kotlin + Jetpack Compose
- AndroidX Media3 / ExoPlayer 1.5.1 (HLS and DASH)
- OkHttp, Retrofit, Moshi
- Room, WorkManager, DataStore

## Status
The first UI pass now follows the supplied CineNova home-screen composition and palette. Displayed media entries are temporary UI fixtures, not live content. Detail Play, live provider requests, complete player controls, watch history, saved items, and download persistence remain to be implemented and validated. APK string extraction gives candidate API routes/hosts, not proof of current availability or undocumented authentication/signing requirements. No credentials are fabricated or hardcoded.

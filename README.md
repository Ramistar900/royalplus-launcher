# ROYAL+ Launcher

An independent Android TV / TV Box home launcher with a royal black-and-gold interface.

## Project identity
- Repository: `Ramistar900/royalplus-launcher`
- Android application ID: `com.royalplus.launcher`
- Default branch: `main`

## Features
- Android TV Home intent and Leanback launcher entry points
- Remote-friendly, focusable app grid and installed app launching
- Weather with video backgrounds (Supabase edge function `royalplus-weather`)
- Sports scores and rankings (Supabase edge function `royalplus-sports`, called with a bearer token)
- Quran reader and audio, prayer times and Adhan playback
- Phone-to-TV casting, floating translation and captions (SMaLL-100 translation model)
- RAMI TV playback and a file manager
- Smart screensaver and ambient audio

## Building
- GitHub Actions builds the debug APK on pushes to the branches listed in `.github/workflows/build-apk.yml`.
- The workflow downloads fonts, Quran text and Sherpa-ONNX from external sources and verifies them with pinned hashes.

## Cloning
This repository uses a submodule (`sinjar-tv-core`). Clone it with:

```bash
git clone --recurse-submodules https://github.com/Ramistar900/royalplus-launcher
```

Or, if already cloned: `git submodule update --init --recursive`.

## Notes
- Weather and sports Supabase functions are configured in `supabase/`. The weather function is intentionally callable with the app's public key and is protected by a server-side daily quota.
- `android:allowBackup` is disabled so stored pairing tokens are not included in device backups.
- This project is independent from Almalaki and ROYAL TV.

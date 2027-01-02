<div align="center">

<img src="docs/icon.svg" width="112" alt="ShizuTalk icon" />

# ShizuTalk

**Call recording for Pixel, transcribed and summarized on the phone.**

Both sides of every call, a transcript that shows who said what, and a short summary.
No root, no account. Your calls stay on the phone unless you turn on Google Drive backup.

[![Latest release](https://img.shields.io/github/v/release/yogevx/ShizuTalk?color=00687A&label=release)](../../releases/latest)
[![Android 14+](https://img.shields.io/badge/Android-14%2B-00687A?logo=android&logoColor=white)](#requirements)
[![Pixel 8+](https://img.shields.io/badge/Pixel-8%20and%20newer-00687A)](#requirements)
[![Shizuku or built in](https://img.shields.io/badge/recording%20access-Shizuku%20or%20built%20in-00687A)](#how-it-works)
[![GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-00687A)](LICENSE)
[![No root](https://img.shields.io/badge/root-not%20needed-A33B1E)](#how-it-works)

<img src="docs/demo.gif" width="800" alt="ShizuTalk: the call list, a call opening with its summary and two-sided transcript, then the Recording settings" />

</div>

## Why ShizuTalk

Android does not let regular apps hear calls, and built-in recorders announce themselves, work in few countries or keep transcripts for the newest phones. ShizuTalk takes another route:

- **Both sides, on their own channels**, so the transcript knows who said what, and a reply shows where it was said, even when you talk at the same time.
- **Offline transcripts** in 75 languages, from English, Spanish and Hebrew to Hindi, Chinese and Japanese. Pick another language for a single call when you transcribe it.
- **Read along:** the word being said is marked while a call plays. Tap a word to play from there.
- **Summaries on the phone:** one sentence with the key details, plus a few words in the call list.
- **You choose which calls:** contacts, other numbers and hidden numbers, incoming and outgoing, with always and never exceptions, and which apps' calls (WhatsApp, Telegram, Signal, Meet and others) are recorded, separately for a work profile.
- **Silent while muted (optional):** when you mute the microphone in a phone call, your side of the recording stays silent until you unmute. The other person is still recorded.
- **Any other call** can be recorded from the notification or from an optional floating button, both on the lock screen too. The button is allowed in one tap.
- **Easy to find:** contact photos, the app's name on WhatsApp, Telegram and other app calls, with who called when the app shows it, Incoming, Outgoing and Pinned filters, categories with your own icons and colors, in your own order, that can fill themselves by rules (contacts, words said in the call, phone or app, direction, length), and search across every transcript and every setting. Swipe a call to pin, delete, back up or share it, or long press and drag to select several, for example to transcribe them again.
- **Home screen widget:** your recent calls. Tap one to open its transcript, or press play. With the app lock on, it shows no names or numbers.
- **AI search (optional):** find a call by what it was about, even when you don't remember the words. Write it as you would say it, in English or Hebrew, with who, when or how long: "long call with Mom last month about the car". It runs on the phone after a 417 MB download.
- **Your files:** Opus, AAC or MP3; share a whole call in an instant, several calls at once, or just a part, save its summary and transcript as a text file, or import audio from the phone.
- **Optional Google Drive backup:** recordings, transcripts and summaries go to your own Drive, with a text file of each transcript you can read on a computer. Back up the calls you pick at any time, free up space on the phone and still play and transcribe them, and bring them back on a new phone. ShizuTalk sees only the files it puts there.
- **In your language:** English, Spanish, Portuguese, Hindi, Indonesian, Russian, German, French, Japanese, Arabic, Turkish and Hebrew.
- **Private:** no ads and no accounts, ShizuTalk collects nothing about you, and there is an optional app lock.

## Screenshots

<div align="center">
<img src="docs/screens/calls-light.png" width="200" alt="Call list with contact photos and a few words about each call" />&nbsp;
<img src="docs/screens/call-light.png" width="200" alt="A call with its player and summary" />&nbsp;
<img src="docs/screens/transcript-dark.png" width="200" alt="Two-sided transcript in dark theme" />&nbsp;
<img src="docs/screens/settings-dark.png" width="200" alt="Recording settings with incoming and outgoing switches for each kind of call, and exceptions" />
</div>

## How it works

Only system apps and the shell user (the one ADB runs as) may capture call audio. ShizuTalk starts a small capture service as the shell user, without root, in one of two ways that you choose: through the [Shizuku](https://shizuku.rikka.app/) app, or built in, by pairing with the phone's own wireless debugging. Calls are recorded the same way with both. That service records calls, checks which app a call is in and who it is with, and can allow the floating button when you ask for it. With the built-in way it also gives ShizuTalk Android's permission to change secure settings, used only for the debugging settings listed in [PRIVACY.md](PRIVACY.md#built-in-recording-access), and restarts itself after an app update. It runs only fixed actions, never a command from outside.

```mermaid
flowchart LR
    A[Call connects] --> B[ShizuTalk]
    B -->|asks over Binder| C[Capture service<br/>shell user, via Shizuku or built in]
    C -->|uplink: you| D[(Opus file<br/>left and right channel)]
    C -->|downlink: them| D
    D --> E[Speech model<br/>one pass per side]
    E --> F[Transcript<br/>Me / Them, in order]
    F --> G[Gemini Nano, or<br/>a model on the phone]
    G --> H[Short summary]
```

1. When a call connects, the capture service writes the uplink and downlink as the left and right channels of an Opus file. If one side comes back silent, it switches to the combined call audio for the rest of the call. If both are silent, as in some Wi-Fi calls, it records what the phone plays and the microphone instead.
2. The service runs on its own, so a call keeps recording even if Android stops the app.
3. After the call, each channel is transcribed separately and the pieces are merged into turns.
4. Gemini Nano summarizes through ML Kit's Prompt API. Android lets only the app on screen use it, so the summary is made the next time you open ShizuTalk, in about ten seconds. Any phone can use Gemma 4 E2B (2.6 GB, more accurate) or Qwen3.5 2B (1.6 GB, smaller) instead. They are downloaded once, run on the phone with llama.cpp, and also work while ShizuTalk is closed.

## Requirements

| | |
|---|---|
| Phone | Pixel 8 or newer, Android 14 or newer. Other phones may work but are not tested. |
| Recording access | Either Shizuku 13 or newer, started with **wireless debugging** (not root) and started again after every reboot, or the built-in way, which needs Wi-Fi to pair and to start, and keeps USB debugging on. Before uninstalling, switch to Shizuku in Settings: that puts back the debugging settings ShizuTalk changed, which a removed app can't do. |
| Transcripts | One speech model, 32 to 42 MB depending on the language. |
| Summaries | Gemini Nano on Pixel 9 and newer (not with an unlocked bootloader), or an optional download: Gemma 4 E2B (2.6 GB) or Qwen3.5 2B (1.6 GB), best with 6 GB of memory or more. |
| AI search | An optional 417 MB download. |

## Install

1. Download the latest `ShizuTalk-*.apk` from [Releases](../../releases/latest) and install it.
2. Open ShizuTalk, follow the setup and pick the recording access: **Shizuku**, if you use it already ([install it](https://shizuku.rikka.app/download/) and start it with wireless debugging), or **Built in**, with nothing else to install.
3. **Check now** says whether your phone is ready to record calls.

The APK's signing certificate SHA-256:

```
07:DB:F8:DD:30:CA:A4:AF:8F:25:C1:85:25:0D:5B:E3:39:3E:65:1A:9C:C0:5C:AF:88:6B:DD:C9:5F:3E:1E:38
```

## Languages

The app is in 12 languages; pick one in ShizuTalk under Settings > Appearance > Language. Transcripts use the [TinyASR](https://huggingface.co/TelegramMessenger/TinyASR) models (Apache-2.0), 32 to 42 MB each. You pick the language of your calls, and languages in the same row share one download:

| Download | Languages |
|---|---|
| 35 MB | English, Russian, Ukrainian |
| 34 MB | Spanish, Italian, Portuguese |
| 34 MB | French, German |
| 40 MB | Hebrew |
| 33 MB | Arabic |
| 34 MB | Hindi, Marathi, Urdu |
| 33 MB | Indonesian, Malay |
| 41 MB | Japanese |
| 33 MB | Turkish, Azerbaijani |
| 34 MB | Polish, Czech, Slovak |
| 40 MB | Dutch, Swedish, Norwegian (Bokmål and Nynorsk), Danish, Icelandic, Afrikaans |
| 39 MB | Bulgarian, Serbian (Cyrillic and Latin), Croatian, Bosnian, Slovenian, Macedonian |
| 39 MB | Romanian, Albanian |
| 40 MB | Hungarian, Finnish, Estonian |
| 38 MB | Greek |
| 39 MB | Lithuanian, Latvian |
| 39 MB | Belarusian |
| 39 MB | Georgian, Armenian |
| 40 MB | Kazakh, Kyrgyz |
| 40 MB | Tatar, Bashkir |
| 36 MB | Uzbek (Latin and Cyrillic) |
| 39 MB | Turkmen |
| 39 MB | Tajik |
| 39 MB | Mongolian |
| 38 MB | Persian |
| 39 MB | Kurdish (Kurmanji and Sorani) |
| 39 MB | Amharic |
| 38 MB | Bengali |
| 40 MB | Gujarati, Punjabi, Sinhala, Odia, Assamese |
| 41 MB | Tamil, Telugu, Kannada, Malayalam |
| 39 MB | Thai, Lao |
| 39 MB | Vietnamese |
| 32 MB | Khmer |
| 38 MB | Burmese |
| 40 MB | Korean |
| 39 MB | Chinese (Simplified and Traditional) |
| 42 MB | Cantonese |

Models come from pinned Hugging Face commits, except Qwen3.5 2B, which comes from this project's releases. All are checked against their SHA-256. Summaries follow the language of the call. AI search uses one model for all languages.

## Privacy

- Recordings, transcripts and summaries stay in the app's private storage, out of backups, unless you choose a folder in Settings > Storage or turn on Google Drive backup.
- The internet is used only to download the speech, summary and search models (Gemini Nano included), to check this page for new versions once a day unless you turn that off in Settings > About, and to back up to your own Google Drive if you turn that on. Drive backup uses the `drive.file` permission, so ShizuTalk can see only the files it creates there.
- ShizuTalk has no accounts, ads, analytics or crash reporting of its own. Google's ML Kit, which runs Gemini Nano, sends Google technical data about its use and performance, never your calls.

The full policy is in [PRIVACY.md](PRIVACY.md).

## Recording laws

In some places everyone on a call must agree to be recorded. Follow the law where you and the other person are. ShizuTalk does not play an announcement.

## Status

Version 2.21 is tested on the Android 17 emulator in English and Hebrew. Call recording through Shizuku was tested on a Pixel 9 (Android 17). Four parts are not yet confirmed on a real phone: silencing your side while muted, the built-in recording access, tested on Android 16 and 17 emulators, Wi-Fi calls on Samsung phones, and calls in apps that do not report them to Android, such as Telegram. If a call is not recorded, please [open an issue](../../issues/new/choose) with your phone model, Android version and the result of **Check now**.

## Building

You need macOS or Linux, JDK 17 or newer, the Android SDK (compile SDK 37, NDK 27.0.12077973, CMake 3.22.1), Git, and Rust with the `aarch64-linux-android` target. The first build downloads the pinned tinyasr source from GitHub and compiles it.

```bash
git clone --recurse-submodules https://github.com/yogevx/ShizuTalk
cd ShizuTalk
rustup target add aarch64-linux-android
./gradlew assembleDebug        # app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # unit tests
```

Release builds are signed only when a `signing.properties` file with `storeFile`, `storePassword`, `keyAlias` and `keyPassword` is at the project root. Without it, `assembleRelease` makes an unsigned APK. Google Drive backup works only in builds whose package name and signing certificate are registered with Google, so it does not connect in your own builds unless you register them.

## Built with

- [Shizuku](https://github.com/RikkaApps/Shizuku) (Apache-2.0) for shell-level access without root
- [BoringSSL](https://github.com/google/boringssl) (Apache-2.0) for pairing with the phone's wireless debugging
- Call capture adapted from [scrcpy](https://github.com/Genymobile/scrcpy) (Apache-2.0)
- [tinyasr](https://github.com/dkaraush/tinyasr) (Apache-2.0) for on-device speech recognition
- [TinyASR models](https://huggingface.co/TelegramMessenger/TinyASR) (Apache-2.0), trained primarily on [YODAS v3](https://huggingface.co/datasets/espnet/yodas3) by ESPnet ([CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)). The Uzbek model was trained in collaboration with [kotib.ai](https://kotib.ai/)
- [ML Kit GenAI Prompt API](https://developers.google.com/ml-kit/genai/prompt/android) for Gemini Nano
- [llama.cpp](https://github.com/ggml-org/llama.cpp) (MIT), [Gemma 4 E2B](https://huggingface.co/unsloth/gemma-4-E2B-it-qat-GGUF) (Apache-2.0) and [Qwen3.5 2B](https://huggingface.co/Qwen/Qwen3.5-2B) (Apache-2.0) for summaries with a downloaded model
- [BGE-M3](https://huggingface.co/BAAI/bge-m3) (MIT) for AI search, also with llama.cpp
- [LAME](https://lame.sourceforge.io/) (LGPL) for MP3
- [AndroidX Media3](https://github.com/androidx/media) (Apache-2.0) for playback
- Jetpack Compose with Material 3 Expressive, and Jetpack Glance for the widget

## License

ShizuTalk is free software under the [GNU General Public License v3.0](LICENSE). The notices and licenses of the software and models it uses are in the app under **Settings > About > Licenses**.

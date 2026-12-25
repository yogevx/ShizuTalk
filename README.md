<div align="center">

<img src="docs/icon.svg" width="112" alt="ShizuTalk icon" />

# ShizuTalk

**Call recording for Pixel, transcribed and summarized on the phone.**

Both sides of every call, a transcript that shows who said what, and a short summary.
No root, no account. Nothing leaves the phone unless you turn on Google Drive backup.

[![Latest release](https://img.shields.io/github/v/release/yogevx/ShizuTalk?color=00687A&label=release)](../../releases/latest)
[![Android 14+](https://img.shields.io/badge/Android-14%2B-00687A?logo=android&logoColor=white)](#requirements)
[![Pixel 8+](https://img.shields.io/badge/Pixel-8%20and%20newer-00687A)](#requirements)
[![Runs on Shizuku](https://img.shields.io/badge/runs%20on-Shizuku-00687A)](https://shizuku.rikka.app/)
[![No root](https://img.shields.io/badge/root-not%20needed-A33B1E)](#how-it-works)

<img src="docs/demo.gif" width="800" alt="ShizuTalk: the call list, a call opening with its summary and two-sided transcript, then the Recording settings" />

</div>

## Why ShizuTalk

Android does not let regular apps hear calls, and built-in recorders announce themselves, work in few countries or keep transcripts for the newest phones. ShizuTalk takes another route:

- **Both sides, on their own channels**, so the transcript knows who said what.
- **Offline transcripts** in 31 languages: English, Hebrew, Arabic, Russian, Hindi, Japanese, Turkish, Indonesian and 23 more European ones.
- **Summaries on the phone:** one sentence with the key details, plus a few words in the call list.
- **You choose which calls:** contacts, other numbers and hidden numbers, incoming and outgoing, with always and never exceptions, and which apps' calls (WhatsApp, Meet and others) are recorded, separately for a work profile.
- **Any other call** can be recorded from the notification or from an optional floating button, both on the lock screen too. The button is allowed through Shizuku in one tap.
- **Easy to find:** contact photos, the app's name on WhatsApp, Meet and other app calls, with who called when the app shows it, Incoming, Outgoing and Pinned filters, categories with your own icons and colors, in your own order, that can fill themselves by rules (contacts, words said in the call, phone or app, direction, length), and search across every transcript and every setting. Swipe a call to pin, delete, back up or share it, or long press and drag to select several.
- **AI search (optional):** find a call by what it was about, even when you don't remember the words. Write it as you would say it, in English or Hebrew, with who, when or how long: "long call with Mom last month about the car". It runs on the phone after a 417 MB download.
- **Your files:** Opus, AAC or MP3; share a whole call in an instant, several calls at once, or just a part, save its summary and transcript as a text file, or import audio from the phone.
- **Optional Google Drive backup:** recordings, transcripts and summaries go to your own Drive, with a text file of each transcript you can read on a computer. Back up the calls you pick at any time, free up space on the phone and still play and transcribe them, and bring them back on a new phone. ShizuTalk sees only the files it puts there.
- **In your language:** English, Spanish, Portuguese, Hindi, Indonesian, Russian, German, French, Japanese, Arabic, Turkish and Hebrew.
- **Private:** no ads, analytics or accounts, and an optional app lock.

## Screenshots

<div align="center">
<img src="docs/screens/calls-light.png" width="200" alt="Call list with contact photos and a few words about each call" />&nbsp;
<img src="docs/screens/call-light.png" width="200" alt="A call with its player and summary" />&nbsp;
<img src="docs/screens/transcript-dark.png" width="200" alt="Two-sided transcript in dark theme" />&nbsp;
<img src="docs/screens/settings-dark.png" width="200" alt="Recording settings with incoming and outgoing switches for each kind of call, and exceptions" />
</div>

## How it works

Only system apps and the shell user (the one ADB runs as) may capture call audio. [Shizuku](https://shizuku.rikka.app/) lets ShizuTalk start a small capture service as the shell user over wireless debugging, without root. That service does nothing but record calls.

```mermaid
flowchart LR
    A[Call connects] --> B[ShizuTalk]
    B -->|asks over Binder| C[Capture service<br/>shell user, via Shizuku]
    C -->|uplink: you| D[(Opus file<br/>left and right channel)]
    C -->|downlink: them| D
    D --> E[Speech model<br/>one pass per side]
    E --> F[Transcript<br/>Me / Them, in order]
    F --> G[Gemini Nano, or<br/>a model on the phone]
    G --> H[Short summary]
```

1. When a call connects, the capture service writes the uplink and downlink as the left and right channels of an Opus file. If one side comes back silent, it switches to the combined call audio for the rest of the call.
2. The service runs on its own, so a call keeps recording even if Android stops the app.
3. After the call, each channel is transcribed separately and the pieces are merged into turns.
4. Gemini Nano summarizes through ML Kit's Prompt API. Android lets only the app on screen use it, so the summary is made the next time you open ShizuTalk, in about ten seconds. Any phone can use Gemma 4 E2B (2.6 GB, more accurate) or Qwen3.5 2B (1.6 GB, smaller) instead. They are downloaded once, run on the phone with llama.cpp, and also work while ShizuTalk is closed.

## Requirements

| | |
|---|---|
| Phone | Pixel 8 or newer, Android 14 or newer. Other phones may work but are not tested. |
| Shizuku | Version 13 or newer, started with **wireless debugging** (not root). Start it again after every reboot. |
| Transcripts | One speech model, 69 MB to 640 MB depending on the language. |
| Summaries | Gemini Nano on Pixel 9 and newer (not with an unlocked bootloader), or an optional download: Gemma 4 E2B (2.6 GB) or Qwen3.5 2B (1.6 GB), best with 6 GB of memory or more. |
| AI search | An optional 417 MB download. |

## Install

1. Install [Shizuku](https://shizuku.rikka.app/download/) and start it with wireless debugging.
2. Download the latest `ShizuTalk-*.apk` from [Releases](../../releases/latest) and install it.
3. Open ShizuTalk and follow the setup. **Check now** says whether your phone is ready to record calls.

The APK's signing certificate SHA-256:

```
07:DB:F8:DD:30:CA:A4:AF:8F:25:C1:85:25:0D:5B:E3:39:3E:65:1A:9C:C0:5C:AF:88:6B:DD:C9:5F:3E:1E:38
```

## Languages

The app is in 12 languages; pick one in ShizuTalk under Settings > Appearance > Language. Transcripts use these models:

| Model | Languages | Download | License |
|---|---|---|---|
| [NVIDIA Parakeet TDT 110M](https://huggingface.co/nvidia/parakeet-tdt_ctc-110m) | English | 130 MB | CC BY 4.0 |
| [Parakeet Ultra](https://huggingface.co/moondream/parakeet-ultra), Moondream's training of [NVIDIA Parakeet TDT 0.6B v3](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3) | 25 European languages | 640 MB | CC BY 4.0 |
| [NVIDIA FastConformer](https://huggingface.co/nvidia/stt_de_fastconformer_hybrid_large_pc) | German | 130 MB | CC BY 4.0 |
| [GigaAM v4](https://huggingface.co/ai-sage/GigaAM-v4) | Russian and English | 236 MB | MIT |
| [ivrit.ai Zipformer](https://huggingface.co/ivrit-ai/zipformer2-66m-streaming-he) | Hebrew | 69 MB | CC BY 4.0 |
| [Rumble-2-Flash](https://huggingface.co/Reson8/Rumble-2-Flash), based on [Qwen3-ASR 0.6B](https://huggingface.co/Qwen/Qwen3-ASR-0.6B) | Arabic, Hindi, Indonesian, Turkish | 621 MB | Apache-2.0 |
| [Haas-ja v1.0](https://huggingface.co/third-intelligence/Haas-ja-v1.0) | Japanese | 629 MB | Apache-2.0 |

Models come from pinned Hugging Face commits and are checked against their SHA-256. Arabic, Hindi, Indonesian and Turkish share one download. If you downloaded the earlier multilingual or Russian model, it keeps working until you tap Update in Settings. Summaries follow the language of the call. AI search uses one model for all languages.

## Privacy

- Recordings, transcripts and summaries stay in the app's private storage, out of backups, unless you choose a folder in Settings > Storage or turn on Google Drive backup.
- The internet is used only to download the speech, summary and search models, to check this page for new versions if you allow it, and to back up to your own Google Drive if you turn that on. Drive backup uses the `drive.file` permission, so ShizuTalk can see only the files it creates there.
- No accounts, ads, analytics or crash reporting.

The full policy is in [PRIVACY.md](PRIVACY.md).

## Recording laws

In some places everyone on a call must agree to be recorded. Follow the law where you and the other person are. ShizuTalk does not play an announcement.

## Status

Version 2.14 is tested on the Android 17 emulator in English and Hebrew. Call recording has not changed since 2.11, which was tested on a Pixel 9 (Android 17). Recording Wi-Fi calls on Samsung phones is new since 2.11 and not yet confirmed on a Samsung phone. If a call is not recorded, please [open an issue](../../issues/new/choose) with your phone model, Android version and the result of **Check now**.

## Built with

- [Shizuku](https://github.com/RikkaApps/Shizuku) (Apache-2.0) for shell-level access without root
- Call capture adapted from [scrcpy](https://github.com/Genymobile/scrcpy) (Apache-2.0)
- [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache-2.0) for on-device speech recognition
- [ML Kit GenAI Prompt API](https://developers.google.com/ml-kit/genai/prompt/android) for Gemini Nano
- [llama.cpp](https://github.com/ggml-org/llama.cpp) (MIT), [Gemma 4 E2B](https://huggingface.co/unsloth/gemma-4-E2B-it-qat-GGUF) (Apache-2.0) and [Qwen3.5 2B](https://huggingface.co/Qwen/Qwen3.5-2B) (Apache-2.0) for summaries with a downloaded model
- [BGE-M3](https://huggingface.co/BAAI/bge-m3) (MIT) for AI search, also with llama.cpp
- [AndroidX Media3](https://github.com/androidx/media) (Apache-2.0) for playback
- Jetpack Compose with Material 3 Expressive

## Licenses

ShizuTalk is free to download and use. It is built on open-source software and openly licensed models; their notices and license texts are in the app under **Settings > About > Licenses**.

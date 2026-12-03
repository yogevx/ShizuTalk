<div align="center">

<img src="docs/icon.svg" width="112" alt="ShizuTalk icon" />

# ShizuTalk

**Call recording for Pixel, transcribed and summarized on the phone.**

Both sides of every call, a transcript that shows who said what, and a short summary made on the phone.
No root, no account, nothing uploaded.

[![Latest release](https://img.shields.io/github/v/release/yogevx/ShizuTalk?color=00687A&label=release)](../../releases/latest)
[![Android 14+](https://img.shields.io/badge/Android-14%2B-00687A?logo=android&logoColor=white)](#requirements)
[![Pixel 8+](https://img.shields.io/badge/Pixel-8%20and%20newer-00687A)](#requirements)
[![Runs on Shizuku](https://img.shields.io/badge/runs%20on-Shizuku-00687A)](https://shizuku.rikka.app/)
[![No root](https://img.shields.io/badge/root-not%20needed-A33B1E)](#how-it-works)

<img src="docs/demo.gif" width="800" alt="ShizuTalk: the call list, a call with its two-sided transcript, and settings" />

</div>

## Why ShizuTalk

Android does not let regular apps hear calls. The built-in recorders that exist announce themselves to the other person, are limited to a few countries, or keep transcripts and summaries for the newest phones and a handful of languages. ShizuTalk takes a different route:

- **Both sides, on their own channels.** Your voice and the other person's are captured separately, so the transcript can say who said what.
- **Transcripts on the phone.** Speech is recognized offline with open models for English, 25 European languages, Russian and Hebrew. Audio never leaves the device.
- **Summaries on the phone.** Each call gets a one-sentence summary with up to two key details, written in the language of the call, plus a few words in the call list saying what it was about. Gemini Nano writes them on Pixel 9 and newer; other phones can download an optional model that runs on the phone.
- **You choose which calls.** Pick any mix of contacts, numbers not in your contacts and hidden numbers, separately for incoming and outgoing calls, with always and never exceptions. Any other call can be recorded by hand from the notification or an optional floating button. Recording starts when a call connects and stops when it ends; the transcript follows on its own, and the summary is ready a few seconds after you open the app.
- **Easy to find and share.** Calls show your contacts' photos. Search every word of every transcript, filter by contact, length or date, sort calls into categories, and share a whole call or just the part that matters. Recordings are saved as Opus, AAC or MP3, and can be converted or imported from the phone.
- **Private.** No ads, no analytics, no accounts. An optional app lock keeps calls behind your fingerprint or screen lock.

## Screenshots

<div align="center">
<img src="docs/screens/calls-light.png" width="200" alt="Call list with the recording choice and the floating navigation bar" />&nbsp;
<img src="docs/screens/call-light.png" width="200" alt="A call with its player and Gemini Nano summary" />&nbsp;
<img src="docs/screens/transcript-dark.png" width="200" alt="Transcript in dark theme" />&nbsp;
<img src="docs/screens/settings-dark.png" width="200" alt="Settings" />
</div>

## How it works

Only system apps and the shell user (the one ADB runs as) may capture call audio. [Shizuku](https://shizuku.rikka.app/) lets an app start a small service of its own as the shell user over wireless debugging, without root. ShizuTalk's capture service runs there and does nothing but record calls.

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

1. When a call connects, ShizuTalk asks its capture service to open the call's uplink and downlink and write them as the left and right channels of an Opus file. If the phone returns silence for one side, it switches to the combined call audio for the rest of the call.
2. The capture service runs on its own, so a call keeps recording even if Android stops the app mid-call.
3. After the call, each channel is transcribed separately and the pieces are merged back into turns.
4. On phones with Gemini Nano, the transcript is summarized through ML Kit's Prompt API. Android lets only the app on screen use Gemini Nano, so a summary is made the next time you open ShizuTalk, in about ten seconds. Long calls are summarized in parts and the parts are combined. Phones without Gemini Nano can download Qwen3.5 2B (1.6 GB), which runs on the phone with llama.cpp and takes a little longer.

## Requirements

| | |
|---|---|
| Phone | Pixel 8 or newer, Android 14 or newer. Other phones may work but are not tested. |
| Shizuku | Version 13 or newer, started with **wireless debugging** (not root). It has to be started again after every reboot. |
| Transcripts | One speech model download, 69 MB to 639 MB depending on the language. |
| Summaries | Gemini Nano, which Google offers on Pixel 9 and newer (not with an unlocked bootloader). Elsewhere, an optional 1.6 GB download. |

## Install

1. Install [Shizuku](https://shizuku.rikka.app/download/) and start it with wireless debugging.
2. Download the latest `ShizuTalk-*.apk` from [Releases](../../releases/latest) and install it.
3. Open ShizuTalk and follow the setup: allow it in Shizuku, allow phone and notification access, and download the speech model for your language. **Check now** confirms which call audio your phone gives ShizuTalk.

To verify the APK, its signing certificate SHA-256 is:

```
07:DB:F8:DD:30:CA:A4:AF:8F:25:C1:85:25:0D:5B:E3:39:3E:65:1A:9C:C0:5C:AF:88:6B:DD:C9:5F:3E:1E:38
```

## Languages

| Model | Languages | Download | License |
|---|---|---|---|
| [NVIDIA Parakeet TDT 110M](https://huggingface.co/nvidia/parakeet-tdt_ctc-110m) | English | 130 MB | CC BY 4.0 |
| [NVIDIA Parakeet TDT 0.6B v3](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3) | 25 European languages | 639 MB | CC BY 4.0 |
| [NVIDIA FastConformer](https://huggingface.co/nvidia/stt_de_fastconformer_hybrid_large_pc) | German | 130 MB | CC BY 4.0 |
| [GigaAM v3](https://huggingface.co/csukuangfj/sherpa-onnx-nemo-transducer-punct-giga-am-v3-russian-2025-12-16) | Russian | 221 MB | MIT |
| [ivrit.ai Zipformer](https://huggingface.co/ivrit-ai/zipformer2-66m-streaming-he) | Hebrew | 69 MB | CC BY 4.0 |

Models are downloaded from pinned Hugging Face commits and checked against their SHA-256 before use. Summaries follow the language of the transcript.

## Privacy

- Recordings, transcripts and summaries are stored in the app's private storage and are excluded from backups, unless you choose a folder for recordings in Settings > Storage.
- The internet permission is used only to download the speech and summary models and to check this page for new versions.
- No accounts, no ads, no analytics, no crash reporting.

## Recording laws

In some places everyone on a call must agree to be recorded. You are responsible for following the law where you and the other person are. ShizuTalk does not play an announcement.

## Status

Version 0.5 is tested on a Pixel 9 (Android 17) in English and Hebrew and on the Android 17 emulator. If a call is not recorded, please [open an issue](../../issues/new/choose) with your phone model, Android version and the result of **Check now**.

## Built with

- [Shizuku](https://github.com/RikkaApps/Shizuku) (Apache-2.0) for shell-level access without root
- Call capture adapted from [scrcpy](https://github.com/Genymobile/scrcpy) (Apache-2.0)
- [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache-2.0) for on-device speech recognition
- [ML Kit GenAI Prompt API](https://developers.google.com/ml-kit/genai/prompt/android) for Gemini Nano
- [llama.cpp](https://github.com/ggml-org/llama.cpp) (MIT) and [Qwen3.5 2B](https://huggingface.co/Qwen/Qwen3.5-2B) (Apache-2.0) for summaries on phones without Gemini Nano
- [AndroidX Media3](https://github.com/androidx/media) (Apache-2.0) for playback
- Jetpack Compose with Material 3 Expressive

## Licenses

ShizuTalk is free to download and use. It is built on open-source software and openly licensed speech models; their notices and license texts are in the app under **Settings > About > Licenses**.

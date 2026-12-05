# Sophie Offline AI — implementation plan

## Goal

Add a genuinely local conversational model to Sophie while keeping the existing HTML interface, car logic, and live production deployment separate and safe.

## Confirmed target device

- Samsung Galaxy A05, model family SM-A055F/DS
- Android 15
- 4 GB physical RAM
- User reports approximately 2.5 GB currently used, so only about 1.5 GB is free at the time of checking.
- Device family uses a MediaTek Helio G85 / Mali-G52 class platform; confirm exact device variant before selecting any GPU-specific path.

This is a constrained device. Model file size is not the same as runtime RAM use. Android, the WebView, KV cache, context length, and native inference runtime all need memory.

## Proposed first experiment

- Model family: Qwen2.5-0.5B-Instruct.
- Format: GGUF, initially a small quantization such as Q4_K_M (roughly 0.4 GB in one published quantization) or Q3_K_M if memory pressure requires it.
- Runtime: llama.cpp on Android arm64, initially CPU-only for compatibility and predictable behavior.
- Start with a conservative context length (1024–2048 tokens) and short response limits.
- Benchmark load time, prompt speed, generation speed, peak memory, thermal behavior, and battery use on the actual phone before deciding whether this model is viable.

A 0.5B model is a proof-of-concept for local conversation, not a promise of expert-level answers. It may misunderstand complex questions. The offline knowledge library and deterministic vehicle/sensor functions will provide grounded support, but must not be represented as a larger model's general intelligence.

## Architecture decision

The current product is a static HTML/PWA served by Vercel. A browser page cannot directly load llama.cpp's native Android library. A real local model therefore needs an Android host layer.

Preferred direction:
1. Keep the current HTML/CSS/JS interface as the presentation layer.
2. Package it in a small Android app (WebView/Capacitor-style host).
3. Add a narrow, explicit JavaScript-to-Kotlin bridge for local inference.
4. Bundle or download the model into app-private storage only after the user chooses to install it; never put a 400 MB model in the Git repository or normal web cache.
5. Keep model loading optional and show clear states: not installed, downloading, ready, loading, unavailable, and low-memory.
6. Route vehicle commands and telemetry to the existing local car logic first. Only general conversation goes to the language model.
7. Ground technical answers with a small offline reference library and clearly say when information is unavailable.
8. Keep pending online questions separate; no network call or API token is made by the local model.

## Important constraints

- The current browser speech-recognition API may still require network access on some Android configurations. Local text generation and local speech synthesis do not automatically make voice recognition offline.
- The app shell service worker caches the web interface only; it does not create a native inference runtime or guarantee every feature works offline.
- Do not claim the local model is installed or working until an Android build has been installed and tested on the phone.
- Do not change the `main` branch or merge draft PR #1 without explicit user approval.
- Do not add API keys, paid inference services, or Gemini dependencies.

## Milestones

### 1. Confirm the native host approach
Inspect the current app and choose a maintainable Android wrapper and llama.cpp integration. Keep all work on the existing feature branch.

### 2. Build a minimal Android proof of concept
Create a host app with a WebView loading the existing Sophie interface and a native inference bridge. First prove that a typed prompt can be sent to the local model and a response returned.

### 3. Test on the Galaxy A05
Install a debug build, download the model over Wi-Fi, then test offline with airplane mode enabled. Measure memory and responsiveness. If the phone struggles, reduce context/quantization or keep the model as an optional feature.

### 4. Integrate Sophie
Connect the chat UI, conversation history, Sophie personality prompt, and offline knowledge retrieval. Keep car telemetry and safety-critical readings outside model-generated answers.

### 5. Validate portability
Document a repeatable installation process for another compatible Android phone. Model files and user data should be separately transferable or re-downloadable.

## First acceptance tests

- With airplane mode enabled, the installed app opens.
- The model can answer a typed general question without network access.
- Sophie can maintain a short multi-turn exchange.
- The app clearly reports when the model is not installed or cannot load.
- Vehicle readings still come only from actual sensor packets.
- No Gemini/API requests are made.
- The app remains responsive and does not repeatedly crash or trigger Android low-memory termination.

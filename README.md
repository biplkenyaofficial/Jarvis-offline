# Jarvis Offline

Jarvis is an Android-first, on-device assistant. The app has no cloud LLM fallback, API keys, analytics, or Internet permission. Chat history, preferences, and voice triggers are stored in a local Room database; Android backup is disabled.

## Modules

- `core`: local Room memory and deterministic Android intent routing
- `inference`: optional MediaPipe LLM adapter and local model manager
- `voice`: on-device speech recognition where Android supports it and local Android TTS
- `ui`: custom dark Compose chat, drawer, model picker, and live voice overlay
- `app`: Android application entry point

Choose a compatible `.task` or `.bin` model from **Local Models**. The app copies it into private app storage, limits the file to 1.5 GB, and attempts to restore it at startup. Model execution is serialized and MediaPipe's tokenizer keeps the complete prompt/response within 512 tokens. If no model is available, local alarms, email intents, and saved voice phrases remain usable.

## Build

The GitHub Actions workflow uses JDK 17 and runs:

```sh
./gradlew assembleDebug
```

The uploaded artifact is `app/build/outputs/apk/debug/app-debug.apk` (artifact name: `jarvis-debug-apk`).

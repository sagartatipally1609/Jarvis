# Jarvis — Local Android Assistant

Jarvis is an Android-first personal voice assistant. This repository contains a buildable foundation with a Compose UI, on-device speech recognition preference, Android text-to-speech, and app-private local memory.

## Included
- Tap-to-talk voice input.
- Requests Android on-device speech recognition on Android 12+ and reports when unavailable rather than silently choosing a network recognizer.
- Android TextToSpeech (offline availability depends on the installed voice package).
- Local note memory stored in app-private SharedPreferences.
- Basic local commands: time, date, greetings, remember and recall.
- GitHub Actions workflow to build and upload a debug APK.

## Not yet implemented
Wake-word detection, bundled sherpa-onnx offline ASR, llama.cpp/GGUF local LLM, Room database, and a microphone foreground service are future phases. Android background microphone restrictions mean uninterrupted listening cannot be guaranteed after force-stop or reboot.

## Build
Use Android Studio or run `gradle --no-daemon assembleDebug`. APK output: `app/build/outputs/apk/debug/app-debug.apk`.

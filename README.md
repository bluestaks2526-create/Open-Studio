# Open Studio Mobile

Android AI chat app built with Kotlin, Jetpack Compose and a native llama.cpp runtime.

## Modes
- **Online:** configurable OpenAI-compatible HTTPS chat-completions endpoint. Provider quotas and terms vary.
- **Local:** Qwen2.5-1.5B-Instruct GGUF (Q4_K_M), downloaded to app-private storage and run on-device by llama.cpp.

## Local runtime
- Native C++ JNI bridge backed by llama.cpp v1.2.0.
- Android NDK build currently targets `arm64-v8a`.
- CPU inference, 2048-token context, prompt prefill in chunks, up to 256 generated tokens.
- The model file is about 1.1 GB; reserve additional memory for runtime and context.
- Actual load success, speed, heat and memory use must be tested on the Redmi Note 12 Pro 4G.

## Build
Open this project in Android Studio with JDK 17, Android SDK 35, CMake 3.22.1 and Android NDK 27.0.12077973. Gradle sync downloads llama.cpp v1.2.0 as a CMake dependency. Build `:app:assembleDebug`.

GitHub Actions also runs an Android debug build on pushes and pull requests.

## Important
The native integration has been added to the source, but this repository change has not yet been verified by a successful Android build or on-device inference test. Do not treat it as a tested APK until CI passes and the app is tested on a phone.

## Security and licensing
- Never commit API keys to this repository.
- The online API key is held in app memory only.
- Qwen model card: https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF
- llama.cpp: https://github.com/ggml-org/llama.cpp (MIT license)

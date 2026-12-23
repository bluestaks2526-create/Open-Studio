# Open Studio Mobile

Android app built with Kotlin and Jetpack Compose.

## Current implementation
- Dark chat interface with Online / Local mode switch.
- Configurable OpenAI-compatible chat-completions endpoint, model name and session-only API key.
- Online requests use HTTPS.
- Local GGUF model download manager and progress UI.
- Target model: Qwen2.5-1.5B-Instruct Q4_K_M (about 1.1 GB).

## Important status
The GGUF download is implemented, but local text generation is not active yet. The next engineering task is integrating and testing the llama.cpp native runtime (JNI) for Android arm64-v8a and connecting it to LocalBackend. A downloaded model file is not itself an inference engine.

The Qwen model is published under Apache-2.0. Official model card: https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF. The model card lists Q4_K_M at approximately 1.12 GB. Actual speed and memory use on Redmi Note 12 Pro 4G must be benchmarked on-device.

## Security and cost
- Free online quotas depend on the selected provider and may change.
- Never commit API keys to this repository.
- The API key currently remains in app memory only and is not persisted.

## Build
Open in Android Studio, install Android SDK 35 and JDK 17, sync Gradle, then run the app configuration.

Application ID: com.openstudio.mobile

# Open Studio Mobile

Android app built with Kotlin and Jetpack Compose.

## Current implementation
- Dark chat interface with Online / Local mode switch.
- Configurable OpenAI-compatible chat-completions endpoint, model name and session-only API key.
- Online requests are sent over HTTPS.
- Local backend interface is present, but llama.cpp/JNI inference is not yet integrated.

## Planned next steps
1. Integrate and build llama.cpp for Android arm64-v8a.
2. Add a model downloader and storage management for a small quantized GGUF model suitable for the target device.
3. Persist chat history and add secure credential storage.
4. Test and build a signed APK.

Free online quotas depend on the selected provider and may change. Never commit API keys to this repository.

## Build
Open in Android Studio, install Android SDK 35 and JDK 17, sync Gradle, then run the `app` configuration.

Application ID: `com.openstudio.mobile`

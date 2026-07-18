# Babelfish Android Prototype

An offline, clause-streaming voice translator prototype for English, German, and Turkish.
Only one input language and one output language are active per session.

## Current pipeline

1. Vosk continuously decodes microphone audio on-device.
2. `StablePrefixCommitter` commits words that remain stable across partial hypotheses.
3. ML Kit translates committed chunks on-device and in order.
4. Android's offline TTS voice speaks each translated chunk.

The first use of each input language downloads its 35-45 MB Vosk pack from the official
Vosk model repository. After installation, recognition runs without network access.

The repair build uses ML Kit translation so unrestricted sentences work now. Translation
models are downloaded once and inference then stays on-device. ML Kit is a temporary,
proprietary prototype dependency; its `TranslationEngine` interface remains the replacement
point for the final open-weight Bergamot JNI backend and OPUS-MT language packs.

## Build

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

For fully offline speech output, install the English, German, and Turkish Android TTS
voices before testing. Headphones prevent synthesized speech from feeding back into the
microphone.

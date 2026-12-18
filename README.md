# VoxFlow

**Voice-to-Text with AI-powered cleanup for Hinglish & English**

Ultra-lightweight Android app that adds a floating voice bubble above any text field. Speak in Hinglish, English, or Hindi — VoxFlow transcribes with Whisper-large-v3-turbo and cleans up with Llama-3.1-8B for natural, context-aware text.

---

## Features

### 🎤 **Floating Voice Bubble**
- **Calm Mode**: Minimal 5-bar V-logo bubble that sits beside your typing field
- **Recording**: Cute animated face with live voice-reactive bars
- **Thinking**: Orbiting eye animation while processing
- **Done**: Satisfying checkmark pop + 4-second Undo/Redo micro-pill

### 🤖 **AI-Powered Pipeline**
1. **Audio Capture**: 16kHz mono PCM with Hallucination Shield (rejects silent recordings)
2. **Silence Trimming**: Adaptive noise threshold, 140ms natural padding
3. **Whisper Transcription**: Groq API with auto-fallback (turbo → large-v3)
4. **Smart Cleanup**: App-aware tone routing (WhatsApp casual → Gmail formal → Terminal crisp)

### 🌍 **Hinglish-First**
- **HINGLISH Mode**: Auto-detects code-switching, preserves Roman script naturally
- **ENGLISH Mode**: Forces English output
- **HINDI Mode**: Forces Devanagari output
- **Custom Vocabulary**: Teach names, jargon, technical terms

### 🔒 **Privacy & Security**
- **BYOK**: Bring Your Own Key — Groq API key encrypted with Android KeyStore AES/GCM
- **Zero Cloud Backup**: Audio & history excluded from Android Auto Backup
- **Auto-Burn**: Pending audio deleted instantly after successful transcription
- **Max-10 Ring Buffer**: Failed clips capped at 10 (FIFO auto-delete)

### 📱 **Context-Aware Paste**
- Detects focused text field via AccessibilityService
- Cursor-aware smart spacing (handles prefixes/suffixes correctly)
- WebView fallback → Clipboard → Manual paste (never loses text)
- Undo/Redo snapshots with 4-second expiry

### 🎨 **OLED Monochrome Theme**
- Pure `#000000` background
- Frosted obsidian glass (`#D9080808`) with specular hairline rim
- Liquid Glass blur (Android 12+ when supported)
- 5-bar V-logo morphs into live voice bars during recording

---

## Setup

### 1. Get Groq API Key
Sign up at [console.groq.com](https://console.groq.com) → Create API Key → Copy `gsk_...`

### 2. Install & Grant Permissions
1. Install APK
2. Paste Groq API Key (encrypted locally)
3. Grant **Microphone** permission
4. Enable **Accessibility Service** (Settings → Accessibility → VoxFlow)
5. Allow **Draw over apps** permission
6. Grant **Notifications** (Android 13+)

### 3. Use
1. Open any app with a text field (WhatsApp, Gmail, Keep, etc.)
2. Tap the floating V-bubble
3. Speak in Hinglish/English/Hindi
4. Tap **✓** to transcribe & paste
5. Tap **↩** to undo (4s window)

---

## Build from Source

### Requirements
- **JDK 17**
- **Android SDK 35** (compileSdk)
- **Gradle 8.10.2**

### Local Build
```bash
./gradlew assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk
```

### Release Build (Unsigned, R8 Verification)
```bash
./gradlew assembleRelease
# Output: app/build/outputs/apk/release/app-release-unsigned.apk
```

### GitHub Actions
This repo includes a CI workflow that auto-builds Debug + Release APKs on every push:
1. Push to `main` or `master` branch
2. Go to **Actions** tab → Select workflow run
3. Download **VoxFlow-Debug-APK** or **VoxFlow-Release-APK** artifact

---

## Architecture

```
app/src/main/java/com/voxflow/app/
├── VoxFlowApp.kt                 # App singleton + notification channel
├── core/
│   ├── KeystoreVault.kt          # AES/GCM encrypted API key storage
│   ├── PrefsStore.kt             # SharedPreferences wrapper
│   ├── PendingAudioStore.kt      # Max-10 FIFO audio ring buffer
│   ├── HistoryDb.kt              # SQLite text-only history (500 entries)
│   └── AppToneRouter.kt          # Package → tone prompt mapping
├── audio/
│   ├── AudioCaptureEngine.kt     # 16kHz PCM + Hallucination Shield
│   ├── SilenceTrimmer.kt         # Adaptive noise threshold trimming
│   └── WavWriter.kt              # 44-byte RIFF/WAVE header
├── network/
│   ├── GroqModels.kt             # Model defaults + blocklist
│   ├── GroqClient.kt             # OkHttp + multipart transcription
│   └── TextCleanupService.kt     # Llama 3.1 8B cleanup with fail-safe
├── service/
│   ├── VoxFlowAccessibilityService.kt  # Field detection + cursor-aware paste
│   ├── VoiceCaptureService.kt    # FGS microphone (Android 14+ compliant)
│   └── OverlayController.kt      # WindowManager + pipeline orchestration
├── overlay/
│   ├── AvatarState.kt            # Avatar modes enum
│   ├── SpringPhysics.kt          # Damped spring + EMA + Gaussian
│   ├── AvatarPositioner.kt       # Anti-overlap safe-zone math
│   ├── VoxFlowAvatarView.kt      # Pure Canvas + Choreographer (NO Compose)
│   └── HapticsHelper.kt          # EFFECT_CLICK + double-tick
└── ui/
    ├── theme/OledTheme.kt        # Pure #000000 Material3 + glass cards
    ├── MainActivity.kt           # Edge-to-edge + permission launchers
    ├── MainViewModel.kt          # StateFlow UI state
    ├── OnboardingScreen.kt       # API key + permission checklist
    ├── HomeScreen.kt             # Live test box + searchable history
    └── SettingsScreen.kt         # Models, language, cleanup, pending queue
```

### Key Design Decisions

#### **Pure Canvas Overlay (NO Compose)**
- **Why**: 60/120fps voice bars, zero per-frame `updateViewLayout()` jank
- **How**: `Choreographer.FrameCallback` with `dt = min(deltaSeconds, 0.032f)`
- **Optimization**: Pre-allocated `Paint`/`Path`/`RectF` fields, zero allocations in `onDraw()`

#### **Accessibility Overlay Above Keyboard**
- **Type**: `TYPE_ACCESSIBILITY_OVERLAY` (API 26+) — draws reliably above soft keyboards
- **Fallback**: `TYPE_APPLICATION_OVERLAY` for in-app preview/test
- **Flags**: `FLAG_NOT_FOCUSABLE` — tapping bubble never dismisses keyboard

#### **Foreground Service for Microphone**
- **Android 14+ Rule**: FGS must declare `foregroundServiceType="microphone"` and call `startForeground()` within 10s
- **Lifecycle**: Started ONLY when recording active, stopped on Tick/Cancel (zero idle battery drain)

#### **Hallucination Shield**
- **Problem**: Whisper hallucinates "Thank you for watching" on silent/noisy audio
- **Solution**: Track voiced frames (`rms > 0.018f`), reject if voiced duration < 180ms
- **Filter**: Known ghost phrases ("subtitles by", "thanks for watching") filtered for <1.5s clips

#### **App-Aware Tone Routing**
- **Messaging** (WhatsApp, Telegram, Discord): Casual, conversational, skip trailing periods on short chats
- **Formal** (Gmail, Outlook, LinkedIn, Slack): Polished grammar, clear punctuation
- **Notes/Code** (Keep, Obsidian, Notion, Termux): Crisp, structured, technical phrasing

#### **Instant Auto-Burn**
- **Successful paste**: Pending audio file deleted immediately
- **Failed transcription**: Audio saved to `filesDir/pending_audio/` (capped at 10 files)
- **Retry**: 1-tap resend from Settings → Pending Audio Queue

---

## Dependencies

| Library | Version | Purpose |
|---------|---------|---------|
| AGP | 8.7.3 | Android Gradle Plugin |
| Kotlin | 2.0.21 | Language + Compose Compiler Plugin |
| core-ktx | 1.15.0 | Android KTX extensions |
| activity-compose | 1.9.3 | Jetpack Compose Activity integration |
| lifecycle-runtime-ktx | 2.8.7 | Coroutine lifecycle scopes |
| lifecycle-viewmodel-compose | 2.8.7 | ViewModel for Compose |
| compose-bom | 2024.12.01 | Compose Bill of Materials |
| okhttp | 4.12.0 | HTTP client for Groq API |
| coroutines-android | 1.9.0 | Kotlin coroutines |

**Total release APK size target**: ~4–6 MB

**Zero bloat**: No Flutter/RN, Hilt/Dagger, Retrofit/Ktor, Room/KSP, Gson/Moshi, Lottie, Material Icons Extended, Firebase, Analytics, or Compose inside floating overlay.

---

## License

**MIT License** — See [LICENSE](LICENSE) file.

---

## Contributing

1. Fork the repo
2. Create feature branch (`git checkout -b feature/amazing-feature`)
3. Commit changes (`git commit -m 'Add amazing feature'`)
4. Push to branch (`git push origin feature/amazing-feature`)
5. Open Pull Request

---

## Support

- **Issues**: [github.com/yourusername/VoxFlow/issues](https://github.com/yourusername/VoxFlow/issues)
- **Discussions**: [github.com/yourusername/VoxFlow/discussions](https://github.com/yourusername/VoxFlow/discussions)

---

## Acknowledgments

- **Groq** for blazing-fast Whisper & Llama inference
- **Android Accessibility Service** for system-wide text field detection
- **Jetpack Compose** for declarative UI
- **Skydoves** for Compose performance best practices

---

**Made with ❤️ for the Hinglish-speaking world**
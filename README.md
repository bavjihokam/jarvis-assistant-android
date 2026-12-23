# JARVIS Assistant (Android — Kotlin + Jetpack Compose)

A privacy-first, native Android AI Assistant & Autonomous Device Agent powered by **Google Gemini Live (BYOK)**, **Offline Vosk Wake-Word**, and **On-Device Kaldi x-vector Owner Voice Biometrics**.

## Highlights (v3.0.0)
- **Real-Time Gemini Live Voice (`BidiGenerateContent`):** Ultra-low latency bidirectional audio streaming with 5 Gemini voices (`Aoede`, `Kore`, `Fenrir`, `Puck`, `Charon`), 5 personas, and 11 Indian languages + English.
- **100% Offline Wake-Word + Owner Voice Biometrics:** Always-on Vosk wake phrases (`Hey Jarvis`, `Sun Jarvis`, `Suno Jarvis`) gated by Kaldi x-vector speaker verification (3-sample voice enrollment).
- **0.2s Offline Fast-Path:** Instant local execution (zero API latency) for Torch, Volume, Brightness, Media Play/Pause/Next/Previous, Battery, Storage, Time/Date, Open App, Alarm, Timer, Screenshot, Routines, Reminders, and Expense logging.
- **40 Autonomous Tools & Screen Control:** Accessibility UI automation, WhatsApp messaging/calls, YouTube direct playback & in-app actions (`skip_ad`, `like`, `subscribe`, `fullscreen`), Spotify search, DuckDuckGo research, Live GPS Open-Meteo weather, DND, and Privacy Shield banking auto-pause.
- **Live Vision (`Screen Share` + `Camera Eye`):** Stream live screen or Rear/Front Camera2 frames directly to Gemini Live.
- **Direct Gemini Chat, Code & Share-to-JARVIS:** Multi-session chat drawer, copyable syntax code cards, Gallery photo attach, and Android `Share → JARVIS` support for text, images, and PDFs.
- **Voice Routines & Auto-Schedules:** Custom multi-action voice macros with daily time schedules and low-battery triggers.
- **Smart Reminders & INR Expense Ledger:** Voice-scheduled Android notification reminders and daily expense tracker + 1-tap JSON Backup/Restore.
- **Live Voice Translator:** 15-language real-time voice-to-voice interpreter.
- **5 Dynamic Themes & 17 Floating Avatars:** Sunset (default), Light, Dark, Red, and Custom HEX with native 120fps 3D Fibonacci Particle Sphere Orb, 4-tab curved dock, 17 draggable overlay companions, Quick Settings Tile, Default Assistant integration, and Home Screen Widgets (4×2 HUD + 1×1 Mini Orb).

## Build Instructions
```bash
chmod +x download-models.sh && ./download-models.sh
./gradlew assembleDebug
```

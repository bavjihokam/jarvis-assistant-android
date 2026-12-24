# JARVIS Assistant (Android — Kotlin + Jetpack Compose)

A privacy-first, native Android AI Assistant & Autonomous Personal OS powered by **Google Gemini Live & Direct REST API (BYOK)**, **Offline Vosk Wake-Word**, and **On-Device Kaldi x-vector Owner Voice Biometrics**.

## Highlights (v5.2.0 — Deep Full-Control Personal OS)
- **Ultra-Low Latency Gemini Live Voice (`BidiGenerateContent`):** Instant phone-call responsiveness with Adaptive Ambient Noise Gate, 200ms pre-roll, automatic `audioStreamEnd: true` turn-commit (`640ms` silence), `thinkingBudget: 0`, sliding-window context compression, `40ms` far-field `VOICE_RECOGNITION` streaming, dedicated low-latency audio queue, true speaker-playback Echo Gate, 5 Gemini voices, 5 personas, and 11 Indian languages + English.
- **95+ Deep Android OS Controls (Packed into 16 Lean Tools — Privacy Shield Protects Banking/Payment Apps):**
  - **Camera & Media:** Front/Rear Camera Selfie, Photo & Video auto-shutter capture, YouTube/Spotify playback & in-app actions, universal offline media controls, and Hands-Free Auto-Scroll Reels/Shorts mode.
  - **Calls, SMS & Notifications:** Answer/End incoming calls, Speakerphone toggle, Call Log reader, SMS & instant OTP reader (auto-copy to clipboard), Clear/Read/App-specific notifications, and inline voice reply.
  - **Deep Hardware & Quick Settings:** Flashlight & Torch Blink, Brightness, Volume, Ringer Silent/Vibrate/Normal, DND, Screen Timeout, Keep Screen Awake, Alarm Dismiss/Snooze, Phone Finder Ring, Lock Screen, Close All Background Apps, Split Screen, Power Menu, Screenshot, and Quick Settings tile toggles (Wi-Fi, Bluetooth, Mobile Data, Hotspot, Airplane, Location, Dark Mode, Battery Saver, Auto-Rotate, Eye Comfort, Screen Record, NFC).
  - **Automation & Utilities:** Instant Screen Text Reader & Explainer (without Screen Share), Long-Press/Double-Tap/Swipe UI automation, Sleep Timer & Delayed Actions, App Info/Cache shortcut, Downloads opener, Share Latest Photo, Google Maps turn-by-turn navigation, Calendar events, and 0.01s Offline Calculator & Unit Converter.
- **100% Offline Wake-Word + Owner Voice Biometrics:** Always-on Vosk wake phrases (`Hey Jarvis`, `Sun Jarvis`, `Suno Jarvis`) gated by Kaldi x-vector speaker verification (3-sample enrollment).
- **Personal OS Suite (v5.0):** Smart Bill/Receipt/Document Scanner (Gemini Vision OCR → 1-tap Expense/Contact/Reminder/Memory), Emergency SOS & Guardian Mode (offline GPS SMS + siren + strobe), Driving & Bike Hands-Free HUD (live GPS km/h speedometer + media deck + 1-tap nav), Daily Habits & Streaks Tracker (7-day heatmap), AI Message & Email Composer Studio, Biometric Private Vault (Fingerprint/PIN locked AES-256-GCM safe, zero AI exposure), and Battery Guardian & Device Health Monitor (live thermals, voltage, mA, RAM/storage & charge-limit alerts).
- **Productivity Suite (v4.0):** Daily AI Spoken Briefing (+ India RSS news), Focus/Pomodoro Companion (auto DND), Voice Memos & AI Summaries, Contact Aliases, Screen Time Analytics, Smart Clipboard History, Voice Routines with Daily/Battery triggers, Reminders & INR Expense Ledger + 1-tap JSON Backup/Restore, 15-Language Live Voice Translator, Live SSE Streaming Multi-Session Chat & Code + Android `Share → JARVIS` (text/image/PDF), Quick Settings Tile, Default Digital Assistant, Home Widgets (4×2 HUD + 1×1 Mini Orb), and GitHub Actions Auto-APK CI.
- **Visual Design:** 5 Dynamic Themes (Sunset default, Light, Dark, Red, Custom HEX), Serif typography, native 120fps Jetpack Compose 3D Fibonacci Particle Sphere Orb, 4-tab curved bottom dock, and 17 pastel floating overlay avatars.

## Build Instructions
```bash
chmod +x download-models.sh && ./download-models.sh
./gradlew assembleDebug
```

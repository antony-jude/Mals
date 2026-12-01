# Mals
JARVIS-inspired Android companion with a floating animated holographic orb and voice automation.

## Prototype v0.1.0
- Draggable, user-enabled overlay with foreground notification and Stop action.
- Tap-to-talk or type commands; local command router and Android text-to-speech.
- Open apps, battery, time/date, timer, local notes and NetSwitch launching.
- No always-on microphone, no root, no API keys or remote LLM yet.
- Female voice preferred when identified by installed TTS engine; voice availability varies.

## Install
Open Actions > Build Mals APK > successful run > Mals-debug-APK. Extract the ZIP and install app-debug.apk. Allow installation from your chosen file manager if prompted. Open Mals, grant microphone permission when requested and enable display over other apps in settings. Return and tap Enable floating orb again. Stop from app or foreground notification.

Target: stock Android 15 / Moto G45 5G. Physical device testing pending. Commands include "open WhatsApp", "battery", "timer 5", "remember my exam is Monday", "what do you remember", and "open NetSwitch". Network mode selection remains manual within NetSwitch. Speech recognition may use the installed speech provider's network service. Notes are local and can be cleared.

## Build
Java 17, Android SDK 35, Gradle 8.9; run `gradle :app:assembleDebug`. CI builds debug APKs. Never commit secrets.

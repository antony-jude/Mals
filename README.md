# Mals 2.0.1 — Hybrid + Offline Controls

A JARVIS-inspired Android companion for Android 15, with a floating animated orb, voice interaction and local phone commands.

## What's new
- Configurable Groq, Gemini and OpenAI chat APIs.
- Hybrid routes ordinary prompts to Groq first; longer or analytical prompts prefer Gemini. Only configured providers are eligible. OpenAI is third in the order. Explicit provider mode and Local only are available.
- Cross-provider failover is OFF by default; opt in if you agree to sharing prompts with multiple providers and possible charges. No LLM-generated text is executed as a device command.
- Recent conversation context (up to 12 previous messages), session-only by default. Optional on-device history persistence, history viewer, new conversation and clear controls.
- Provider API keys encrypted at rest using Android Keystore AES-GCM; not in source or APK. Use personal restricted API keys and provider usage limits. This is a personal-client implementation; production distribution should use an authenticated backend rather than embedding developer keys.
- Default Android TTS with female voice preference where available. Friend voice cloning explicitly deferred.

## Set up
1. Download the debug APK artifact from the successful GitHub Actions run. Extract the ZIP.
2. Install and open Mals. If Android rejects an update due to a different CI-generated debug signing key, uninstall the old build first (this deletes its local data).
3. Open AI & privacy settings. Add your own provider API key and model ID from the provider dashboard. Groq defaults to openai/gpt-oss-20b; Gemini and OpenAI require selecting an available model ID from your account. Model availability and charges vary.
4. Select Hybrid, a single provider, or Local only. Enable cross-provider fallback only if desired. Save.
5. Tap to talk or type. Try "Explain recursion with an example" or "Remember my exam is Monday" (the latter stays local).
6. Enable the floating orb after granting display-over-other-apps and notification permissions.

Keys: https://console.groq.com/keys | https://aistudio.google.com/apikey | https://platform.openai.com/api-keys

## Privacy and limits
Cloud chat sends the prompt and recent chat turns to the selected provider. Local notes are not automatically included. Saved chat history is in private app storage, not end-to-end encrypted. Clear local conversation history does not remove provider-side records. Android's speech recognition provider may use its network service. No background microphone, no root, no accessibility automation. NetSwitch launch does not change network mode by itself. The app does not have web search, remote device control, shared device sync or desktop companion yet.

## Build
Java 17 / Gradle 8.9 / Android SDK 35. Run gradle :app:assembleDebug or use GitHub Actions. Device and live API testing require the user's phone and provider keys.

## Roadmap
2.1 browser companion and secure user-owned hub; 2.2 explicit device pairing and sync; later opt-in proactive actions and consent-based custom voice.

## Offline and lock-screen mode (2.0.1)
Offline speech defaults to Android on-device recognition; a supported downloaded speech model is required. Typed local commands work with no internet. Local-only mode disables cloud chat. Offline TTS requires an installed offline English voice. New commands: charging, flashlight on/off (grant camera permission while unlocked), volume up/down. To enable lock controls, open Offline & lock-screen settings, opt in, save, and enable the floating orb again. Tap the Mals lock-screen notification or its Lock controls action if Android permits. The separate screen supports only time/date/battery/charging/flashlight and never accesses private chat, notes, credentials or app launching. Android may require unlocking to open notifications depending on device settings. No always-listening microphone or screen-lock bypass. Test on Moto G45; lock-screen behavior varies by OEM and notification configuration. Disable lock controls to revoke access; stop the orb to remove its notification.

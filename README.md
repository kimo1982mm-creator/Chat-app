# ChatApp Android 4.2 project

This project packages the supplied HTML chat page in an Android WebView.

## GitHub APK build
1. Create a GitHub repository and upload the **contents** of this ZIP to its root.
2. Open **Actions** > **Build Android APK** > **Run workflow** (or push to trigger it).
3. After success, download the `ChatApp-Android42-debug-apk` artifact.
4. Extract `app-debug.apk` and install it on your Android device.

## Compatibility warning
The APK sets minSdkVersion 17 (Android 4.2), so it can be installed on that OS. However, the supplied HTML uses modern JavaScript syntax, WebRTC, WebSocket, TextEncoder, MediaRecorder and other APIs unavailable in Android 4.2's stock WebView. The chat, file transfers, and voice recording will **not function correctly** on stock Android 4.2 without a major rewrite or a compatible browser engine. Newer Android versions may also need a secure origin for certain features. The app is a packaging project, not a functional Android 4.2 chat port.

The included signaling broker is public. Do not use this prototype for confidential messages.

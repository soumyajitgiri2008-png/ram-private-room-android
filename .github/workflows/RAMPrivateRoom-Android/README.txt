RAM Private Room for Android

What this is:
- A native Android app project, not a browser or WebView app.
- Direct peer-to-peer TCP room: one phone taps Host, the other taps Join.
- Shared room account verifies that both people know the same private room key.
- Messages are encrypted after an ephemeral X25519 key exchange.
- Message and attachment buffers are kept in app RAM and pruned after token/RAM limits.
- Closing the app clears the app's active in-memory list and closes sockets.
- Android backups are disabled in the manifest.

Important truth:
No normal Android app can guarantee zero digital footprint across the entire phone. Android, the keyboard app, screenshots, notifications, crash reporting, malware, file providers, memory pressure, or system logs may create traces outside this app's control. This app does not intentionally save chat history or attachments.

How to build a free APK:
Option A: Build in GitHub without installing Android Studio
1. Create a free GitHub account if you do not already have one.
2. Create a new repository.
3. Upload all files from this RAMPrivateRoom-Android folder into the repository.
4. Open the repository's Actions tab.
5. Click "Build Android APK".
6. Click "Run workflow".
7. When it finishes, open the run and download the artifact named RAMPrivateRoom-debug-apk.
8. Inside that downloaded artifact is app-debug.apk.

Option B: Build locally with Android Studio
1. Install Android Studio from Google. It is free.
2. Open this RAMPrivateRoom-Android folder in Android Studio.
3. Let Android Studio install the suggested Android SDK and Gradle plugin.
4. Click Build > Build Bundle(s) / APK(s) > Build APK(s).
5. The APK will be created under app/build/outputs/apk/debug.

How users install it:
1. Send them the APK file.
2. They may need to allow "Install unknown apps" for the app they use to open it.
3. Android may warn because it is not Play Store signed. That does not mean it is paid.

Network limits:
- Same Wi-Fi/LAN is easiest.
- Mobile networks usually block incoming direct connections. For two phones on the internet, you may need VPN, hotspot/LAN, or a relay server. A relay server would reduce the "no server" condition, even if messages stayed encrypted.

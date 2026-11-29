# Resilio Android development in GitHub Codespaces

This repository uses GitHub's default Codespaces Linux image with pinned Java 17 and Android SDK 37 features for **Android SDK + Gradle builds**. The default image also provides the SSH server used by authenticated remote shell access.

## What is included

- JDK 17
- Android SDK platform 37.0 and Build Tools 37.0.0
- Android platform tools (ADB)
- VS Code browser editor with Java/Kotlin extensions
- The default Codespaces image's built-in OpenSSH server for authenticated remote shell access
- VS Code tasks for debug builds, unit tests, lint and full verification

## Create the Codespace

1. Open the repository on GitHub.
2. Select **Code → Codespaces → Create codespace on feature/resilio-ai-engine**.
3. Choose a 2-core machine initially to conserve included Codespaces compute.
4. Wait for the dev container setup to complete.

The first environment build downloads the Android SDK, so it takes longer than later resumes.

## First-time setup

In the Codespaces terminal, accept the Android SDK terms:

```bash
yes | sdkmanager --licenses
```

Then run the full verification:

```bash
./gradlew testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug --no-daemon --max-workers=1
```

The Debug APK is created at:

```
app/build/outputs/apk/debug/app-debug.apk
```

## VS Code tasks

Open **Terminal → Run Task** and select one of:

- Android: Build Debug APK
- Android: Unit Tests
- Android: Lint
- Android: Full Verification

## Important limitations

This setup is designed to offload code editing, Gradle builds, unit tests and lint from the laptop. It opens in browser-based VS Code; it does **not** install the Android Studio desktop GUI.

A Codespace does not automatically provide a hardware-accelerated Android emulator or access to a USB-connected phone. GitHub Actions runs the Android instrumentation suite on a hosted emulator, so routine device-side regression tests do not need to run on your laptop.

Physical-phone validation is still required for hardware-specific behaviour, OEM Usage Access differences and final real-device UX.

## Stop the Codespace when finished

Use **Codespaces → Stop codespace** from GitHub. Stopping it prevents further compute-time charges; persistent storage remains billable while the Codespace exists. Delete it when you no longer need its workspace.

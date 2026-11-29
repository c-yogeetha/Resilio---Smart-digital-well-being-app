#!/usr/bin/env bash
set -euo pipefail

echo "Checking Resilio Android development environment..."
java -version
if ! command -v sdkmanager >/dev/null 2>&1; then
  echo "ERROR: sdkmanager was not installed by the Android SDK feature." >&2
  exit 1
fi

echo "Android SDK manager:"
sdkmanager --version

if ! command -v sshd >/dev/null 2>&1; then
  echo "ERROR: OpenSSH server is missing; Codespaces remote shell access cannot be enabled." >&2
  exit 1
fi
echo "OpenSSH server binary: $(command -v sshd)"
echo "Installed Android SDK packages:"
sdkmanager --list_installed

echo
echo "Next steps:"
echo "  1. Accept Android SDK licences if prompted: yes | sdkmanager --licenses"
echo "  2. Build: ./gradlew assembleDebug --no-daemon --max-workers=1"
echo "  3. Test:  ./gradlew testDebugUnitTest lintDebug --no-daemon --max-workers=1"

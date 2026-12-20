#!/usr/bin/env bash
# Fails when the debug APK is not signed with the debug keystore committed in the repository:
# the CI artifact must install over a debug build from any other machine (`adb install -r`).
# The expected certificate digest (not the keystore file digest) lives next to the
# keystore, in config/signing/debug-cert.sha256.
set -euo pipefail

apk_dir="app/build/outputs/apk/debug"
keystore="config/signing/debug.keystore"
cert_digest_file="config/signing/debug-cert.sha256"

apk=$(find "$apk_dir" -maxdepth 1 -name '*.apk' 2>/dev/null | sort | sed -n '1p' || true)
if [ -z "$apk" ]; then
  echo "::error::No debug APK in $apk_dir"
  exit 1
fi

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
apksigner=$(ls -d "$sdk"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -n 1 || true)
if [ -z "$apksigner" ] || [ ! -x "$apksigner" ]; then
  echo "::error::apksigner not found under the Android SDK ($sdk)"
  exit 1
fi

normalize() { tr -d '[:space:]:' | tr '[:upper:]' '[:lower:]'; }

expected=$(normalize < "$cert_digest_file")
actual=$("$apksigner" verify --print-certs "$apk" 2>/dev/null |
  sed -n 's/^Signer #1 certificate SHA-256 digest: //p' | normalize || true)

echo "APK: $apk"
echo "Debug APK signer SHA-256: ${actual:-none}"
echo "Expected SHA-256:        $expected"

if [ -z "$actual" ] || [ "$actual" != "$expected" ]; then
  echo "::error::Debug APK is not signed with $keystore: expected $expected, got ${actual:-none}"
  exit 1
fi
echo "Debug APK is signed with the repository debug keystore."

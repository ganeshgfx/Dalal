#!/usr/bin/env bash
# install-release.sh — build and install Dalal (release) on a connected Android device
#
# Usage:
#   ./scripts/install-release.sh [-s SERIAL] [-l|--logs] [-c|--clean]
#
# Examples:
#   ./scripts/install-release.sh
#   ./scripts/install-release.sh -s emulator-5554
#   ./scripts/install-release.sh --clean
#   ./scripts/install-release.sh --logs

set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

# ── Args ──────────────────────────────────────────────────────────────────────
DEVICE="${ANDROID_SERIAL:-}"
SHOW_LOGS=false
CLEAN_INSTALL=false

while [[ $# -gt 0 ]]; do
    case "$1" in
        -s|--serial)
            [[ $# -ge 2 ]] || { echo "ERROR: $1 requires a device serial."; exit 1; }
            DEVICE="$2"
            shift 2
            ;;
        -l|--logs)
            SHOW_LOGS=true
            shift
            ;;
        -c|--clean)
            CLEAN_INSTALL=true
            shift
            ;;
        -h|--help)
            sed -n '2,12p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
            exit 0
            ;;
        *)
            echo "ERROR: Unknown argument: $1"
            exit 1
            ;;
    esac
done

# ── Locate adb ────────────────────────────────────────────────────────────────
find_adb() {
    if command -v adb >/dev/null 2>&1; then
        command -v adb
        return
    fi

    local sdk_dir=""
    if [[ -f local.properties ]]; then
        sdk_dir=$(sed -n 's/^sdk\.dir=//p' local.properties | head -1 | tr -d '\r')
    fi
    sdk_dir="${sdk_dir:-${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}}"

    if [[ -n "$sdk_dir" && -x "$sdk_dir/platform-tools/adb" ]]; then
        echo "$sdk_dir/platform-tools/adb"
        return
    fi

    echo "ERROR: 'adb' not found on PATH or in Android SDK (local.properties / ANDROID_HOME)." >&2
    exit 1
}

ADB="$(find_adb)"

# ── Select device ─────────────────────────────────────────────────────────────
if [[ -z "$DEVICE" ]]; then
    mapfile -t DEVICES < <("$ADB" devices | awk 'NR>1 && $2=="device" {print $1}')
    if [[ ${#DEVICES[@]} -eq 0 ]]; then
        echo "ERROR: No connected, authorized Android device found."
        "$ADB" devices
        exit 1
    elif [[ ${#DEVICES[@]} -gt 1 ]]; then
        echo "ERROR: Multiple devices connected. Specify one with -s <serial> or ANDROID_SERIAL:"
        printf '  %s\n' "${DEVICES[@]}"
        exit 1
    fi
    DEVICE="${DEVICES[0]}"
fi

APP_ID=$(sed -n 's/.*applicationId = "\([^"]*\)".*/\1/p' app/build.gradle.kts | head -1)
APP_ID="${APP_ID:-ganesh.gfx.dalal}"

if [[ ! -f "keystore.properties" ]]; then
    echo "WARNING: keystore.properties not found; release APK will be unsigned and may fail to install." >&2
fi

# ── Build & install ───────────────────────────────────────────────────────────
echo "▶ Building release APK …"
./gradlew assembleRelease --quiet

APK_FILE="app/build/outputs/apk/release/app-release.apk"
if [[ ! -f "$APK_FILE" ]]; then
    APK_FILE=$(find app/build/outputs/apk/release -name "*.apk" | head -1)
fi
if [[ -z "${APK_FILE:-}" || ! -f "$APK_FILE" ]]; then
    echo "ERROR: Release APK not found in app/build/outputs/apk/release"
    exit 1
fi

if [[ "$CLEAN_INSTALL" == true ]]; then
    echo "▶ Uninstalling existing ${APP_ID} …"
    "$ADB" -s "$DEVICE" uninstall "$APP_ID" || true
fi

echo "▶ Installing on $DEVICE …"
if ! INSTALL_OUT=$("$ADB" -s "$DEVICE" install -r "$APK_FILE" 2>&1); then
    echo "$INSTALL_OUT"
    if [[ "$INSTALL_OUT" == *"INSTALL_FAILED_UPDATE_INCOMPATIBLE"* ]]; then
        echo "▶ Signature mismatch — uninstalling existing ${APP_ID} and reinstalling …"
        "$ADB" -s "$DEVICE" uninstall "$APP_ID"
        "$ADB" -s "$DEVICE" install -r "$APK_FILE"
    else
        exit 1
    fi
else
    echo "$INSTALL_OUT"
fi

echo "✅ Installed release build on $DEVICE."

if [[ "$SHOW_LOGS" == true ]]; then
    PID=$("$ADB" -s "$DEVICE" shell pidof -s "$APP_ID" 2>/dev/null || true)
    echo "▶ Streaming logcat (Ctrl+C to stop) …"
    if [[ -n "$PID" ]]; then
        exec "$ADB" -s "$DEVICE" logcat --pid="$PID"
    else
        exec "$ADB" -s "$DEVICE" logcat
    fi
fi

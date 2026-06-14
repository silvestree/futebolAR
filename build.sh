#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────────────────────
# futAR — Build script
#
# Usage:
#   ./build.sh            # debug APK (default)
#   ./build.sh release    # release APK (unsigned)
#   ./build.sh test       # unit tests only
#   ./build.sh clean      # clean build outputs
#   ./build.sh all        # test → debug build → verify APK
#   ./build.sh install    # build + install on connected device/emulator
#   ./build.sh run        # build + install + launch MainActivity
#   ./build.sh logcat     # stream app logs (Ctrl+C to stop)
#
# Output APK: app/build/outputs/apk/debug/app-debug.apk
# ─────────────────────────────────────────────────────────────────────────────
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

GRADLEW="./gradlew"
APK_DEBUG="app/build/outputs/apk/debug/app-debug.apk"
APK_RELEASE="app/build/outputs/apk/release/app-release-unsigned.apk"

log()  { echo "[build.sh] $*"; }
fail() { echo "[build.sh] ERROR: $*" >&2; exit 1; }

verify_apk() {
    local apk="$1"
    [[ -f "$apk" ]] || fail "APK not found: $apk"
    local size
    size=$(du -sh "$apk" | cut -f1)
    log "APK size: $size  →  $apk"

    if command -v unzip &>/dev/null; then
        # grep -c reads all stdin before exiting (avoids SIGPIPE on echo with pipefail)
        local listing
        listing=$(unzip -l "$apk" 2>/dev/null || true)
        local n_native n_cv
        n_native=$(echo "$listing" | grep -c "libfutar_native.so" || true)
        n_cv=$(echo "$listing" | grep -c "libopencv_java4.so" || true)
        if [[ "$n_native" -gt 0 ]]; then
            log "✓ Native lib libfutar_native.so present in APK"
        else
            log "⚠ libfutar_native.so NOT found in APK"
        fi
        if [[ "$n_cv" -gt 0 ]]; then
            log "✓ OpenCV libopencv_java4.so present in APK"
        else
            log "⚠ libopencv_java4.so NOT found in APK"
        fi
    fi
}

# ── Verify Gradle wrapper ────────────────────────────────────────────────────
[[ -x "$GRADLEW" ]] || fail "gradlew not found or not executable. Run: chmod +x gradlew"

# ── Android SDK ──────────────────────────────────────────────────────────────
if [[ -z "${ANDROID_HOME:-}" ]]; then
    if [[ -f local.properties ]]; then
        SDK_FROM_LOCAL=$(grep '^sdk.dir=' local.properties | cut -d= -f2-)
        export ANDROID_HOME="$SDK_FROM_LOCAL"
        log "ANDROID_HOME set from local.properties: $ANDROID_HOME"
    else
        fail "ANDROID_HOME not set and local.properties missing."
    fi
fi

MODE="${1:-debug}"

case "$MODE" in
    debug)
        log "Building debug APK…"
        $GRADLEW assembleDebug --stacktrace
        log "✓ Debug APK: $APK_DEBUG"
        verify_apk "$APK_DEBUG"
        ;;
    release)
        log "Building release APK (unsigned)…"
        $GRADLEW assembleRelease --stacktrace
        log "✓ Release APK: $APK_RELEASE"
        verify_apk "$APK_RELEASE"
        ;;
    test)
        log "Running unit tests…"
        $GRADLEW test --stacktrace
        log "✓ Tests passed"
        ;;
    clean)
        log "Cleaning build outputs…"
        $GRADLEW clean
        log "✓ Clean done"
        ;;
    all)
        log "=== Running full pipeline: test → build → verify ==="
        $GRADLEW test --stacktrace
        log "✓ Unit tests passed"
        $GRADLEW assembleDebug --stacktrace
        log "✓ Debug APK built"
        verify_apk "$APK_DEBUG"
        ;;
    install)
        log "Building and installing on device…"
        $GRADLEW assembleDebug
        ADB="${ANDROID_HOME}/platform-tools/adb"
        [[ -x "$ADB" ]] || fail "adb not found at $ADB"
        device=$("$ADB" devices | awk 'NR>1 && $2=="device"{print $1; exit}')
        [[ -n "$device" ]] || fail "No device/emulator connected. Run: adb devices"
        log "Installing on: $device"
        "$ADB" -s "$device" install -r "$APK_DEBUG"
        log "✓ Installed — launch manually or run: ./build.sh run"
        ;;
    run)
        log "Building, installing and launching…"
        $GRADLEW assembleDebug
        ADB="${ANDROID_HOME}/platform-tools/adb"
        device=$("$ADB" devices | awk 'NR>1 && $2=="device"{print $1; exit}')
        [[ -n "$device" ]] || fail "No device/emulator connected. Run: adb devices"
        "$ADB" -s "$device" install -r "$APK_DEBUG"
        "$ADB" -s "$device" shell am start -n "com.futar/.MainActivity"
        log "✓ App launched on $device"
        ;;
    logcat)
        ADB="${ANDROID_HOME}/platform-tools/adb"
        device=$("$ADB" devices | awk 'NR>1 && $2=="device"{print $1; exit}')
        [[ -n "$device" ]] || fail "No device/emulator connected."
        log "Streaming logs from $device  (Ctrl+C to stop)"
        "$ADB" -s "$device" logcat \
            -s "JniBridge:I" "BallDetector:I" "GoalCalibrator:I" \
               "KickAnalyzer:I" "NativeProcessor:I" "CameraScreen:E" \
               "CalibScreen:E" "*:E"
        ;;
    *)
        echo "Usage: $0 [debug|release|test|clean|all|install|run|logcat]" >&2
        exit 1
        ;;
esac


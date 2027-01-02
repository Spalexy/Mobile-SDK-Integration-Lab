#!/usr/bin/env bash
set -euo pipefail

usage() {
    echo 'Usage: bash scripts/verify.sh [--offline] [--emulator SERIAL AVD_NAME]'
}

offline=0
serial=
avd=
while [[ $# -gt 0 ]]; do
    case "$1" in
        --offline) offline=1; shift ;;
        --emulator)
            [[ $# -ge 3 && "$2" =~ ^emulator-[0-9]+$ && -n "$3" ]] || { usage >&2; exit 2; }
            serial=$2
            avd=$3
            shift 3
            ;;
        --help) usage; exit 0 ;;
        *) usage >&2; exit 2 ;;
    esac
done

cd "$(dirname "$0")/.."
tasks=(
    :feedback-sdk:assembleDebug :host-app:assembleDebug :host-app:assembleRelease
    :feedback-sdk:testDebugUnitTest :host-app:testDebugUnitTest lintDebug
)

assert_target() {
    local name
    name=$("$adb" -s "$serial" emu avd name | sed -n '1p' | tr -d '\r')
    if [[ "$name" != "$avd" ]]; then
        echo "Expected $avd on $serial, got $name" >&2
        exit 3
    fi
}

if [[ -n "$serial" ]]; then
    sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
    adb=${sdk:+$sdk/platform-tools/}adb
    assert_target
    if [[ $("$adb" -s "$serial" shell getprop sys.boot_completed | tr -d '\r') != 1 ]]; then
        echo "Wait for $avd to finish booting." >&2
        exit 3
    fi
    api=$("$adb" -s "$serial" shell getprop ro.build.version.sdk | tr -d '\r')
    [[ "$api" =~ ^[0-9]+$ ]] && (( api >= 23 )) || { echo 'Android API 23 or later required.' >&2; exit 3; }
    echo "Test target: $avd ($serial), API $api"
    tasks+=(:feedback-sdk:assembleUiTestAndroidTest :host-app:assembleDebugAndroidTest)
fi

# Fast offline tests of the instrumentation gate run even without a device.
python3 -B scripts/test_instrumentation_gate.py

# The default run has no device dependency.
if (( offline )); then
    ./gradlew --offline "${tasks[@]}"
else
    ./gradlew "${tasks[@]}"
fi
[[ -n "$serial" ]] || exit 0

install_apk() {
    assert_target
    "$adb" -s "$serial" install -r "$1"
}

instrument() {
    local output
    assert_target
    if ! output=$("$adb" -s "$serial" shell am instrument -w -r -e class "$4" "$3/androidx.test.runner.AndroidJUnitRunner"); then
        printf '%s\n' "$output" >&2
        echo "Instrumentation command failed for $1 ($2)" >&2
        exit 4
    fi
    if ! printf '%s\n' "$output" | python3 -B scripts/instrumentation_gate.py check --api "$api" --suite "$1" --build "$2"; then
        printf '%s\n' "$output" >&2
        exit 4
    fi
}

install_apk host-app/build/outputs/apk/debug/host-app-debug.apk
install_apk host-app/build/outputs/apk/androidTest/debug/host-app-debug-androidTest.apk
install_apk feedback-sdk/build/outputs/apk/androidTest/uiTest/feedback-sdk-uiTest-androidTest.apk
instrumentation_plan=$(python3 -B scripts/instrumentation_gate.py plan --api "$api")
validated_transcript=
while IFS='|' read -r suite build runner selection; do
    # adb must not consume the remaining plan lines as its stdin.
    validated=$(instrument "$suite" "$build" "$runner" "$selection" </dev/null)
    printf '%s\n' "$validated"
    validated_transcript+=$validated$'\n'
done <<< "$instrumentation_plan"
printf '%s' "$validated_transcript" | python3 -B scripts/instrumentation_gate.py summary --api "$api"

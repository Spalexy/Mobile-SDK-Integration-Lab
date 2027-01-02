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
    output=$("$adb" -s "$serial" shell am instrument -w -e class "$2" "$1/androidx.test.runner.AndroidJUnitRunner")
    printf '%s\n' "$output"
    if grep -q 'FAILURES!!!' <<< "$output" || ! grep -qE '^OK \([1-9][0-9]* test' <<< "$output"; then
        echo "Instrumentation failed or returned no completed result for $2" >&2
        exit 4
    fi
}

host_runner=dev.mobilesdklab.host.test
host_http=dev.mobilesdklab.host.HttpPlaygroundTest
install_apk host-app/build/outputs/apk/debug/host-app-debug.apk
install_apk host-app/build/outputs/apk/androidTest/debug/host-app-debug-androidTest.apk
install_apk feedback-sdk/build/outputs/apk/androidTest/uiTest/feedback-sdk-uiTest-androidTest.apk
instrument dev.mobilesdklab.feedback.test \
    dev.mobilesdklab.feedback.FeedbackFormUiTest,dev.mobilesdklab.feedback.LocalFeedbackSchedulerTest
instrument "$host_runner" dev.mobilesdklab.host.PlaygroundTest
if (( api >= 24 )); then
    instrument "$host_runner" "$host_http"
else
    instrument "$host_runner" "$host_http#buildsWithoutHttpCapabilityOfferWorkingLocalFallback"
fi
instrument "$host_runner" dev.mobilesdklab.host.MobileIntegrationTest
instrument "$host_runner" dev.mobilesdklab.host.MobileIntegrationAccessTest

#!/usr/bin/env bash
set -euo pipefail

usage() {
    echo 'Usage: bash scripts/verify-release.sh [--offline] [--emulator SERIAL AVD_NAME]'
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
gradle=(./gradlew)
if (( offline )); then
    gradle+=(--offline)
fi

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
fi

sdk_versions=(1.0.0 1.1.0)
# hostVersion:sdkVersion:hostVersionCode
matrix=(
    "1.0.0:1.0.0:1"
    "1.0.0:1.1.0:1"
    "1.1.0:1.0.0:2"
    "1.1.0:1.1.0:2"
)

rm -rf local-maven/dev/mobilesdklab/feedback-sdk
baseline=release-baselines/feedback-sdk-1.0.0
echo 'Checking frozen SDK 1.0.0 baseline checksums'
(cd "$baseline" && shasum -a 256 -c SHA256SUMS)
echo 'Publishing SDK 1.0.0 from frozen baseline'
"${gradle[@]}" -p "$baseline" publishReleasePublicationToLocalRepository
echo 'Publishing SDK 1.1.0 from current feedback-sdk source'
"${gradle[@]}" :feedback-sdk:publishReleasePublicationToLocalRepository

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

checksum_value() {
    local algorithm=$1
    local file=$2
    case "$algorithm" in
        md5) openssl dgst -md5 "$file" | awk '{print $NF}' ;;
        sha1) shasum -a 1 "$file" | awk '{print $1}' ;;
        sha256) shasum -a 256 "$file" | awk '{print $1}' ;;
        sha512) shasum -a 512 "$file" | awk '{print $1}' ;;
        *) echo "Unsupported checksum algorithm: $algorithm" >&2; exit 4 ;;
    esac
}

verify_checksums() {
    local file=$1
    local algorithm expected actual
    for algorithm in md5 sha1 sha256 sha512; do
        if [[ ! -f "$file.$algorithm" ]]; then
            echo "Missing checksum $file.$algorithm" >&2
            exit 4
        fi
        expected=$(tr -d '[:space:]' < "$file.$algorithm" | tr '[:upper:]' '[:lower:]')
        actual=$(checksum_value "$algorithm" "$file" | tr '[:upper:]' '[:lower:]')
        if [[ "$expected" != "$actual" ]]; then
            echo "Checksum mismatch for $file ($algorithm)" >&2
            exit 4
        fi
    done
}

for version in "${sdk_versions[@]}"; do
    base="local-maven/dev/mobilesdklab/feedback-sdk/$version/feedback-sdk-$version"
    for extension in aar pom module; do
        [[ -f "$base.$extension" ]] || { echo "Missing $base.$extension" >&2; exit 4; }
        verify_checksums "$base.$extension"
    done
    for expected in \
        '<groupId>dev.mobilesdklab</groupId>' \
        '<artifactId>feedback-sdk</artifactId>' \
        "<version>$version</version>" \
        '<packaging>aar</packaging>'; do
        if ! grep -Fq "$expected" "$base.pom"; then
            echo "SDK $version POM is missing $expected" >&2
            exit 4
        fi
    done
    for expected in \
        '"group": "dev.mobilesdklab"' \
        '"module": "feedback-sdk"' \
        "\"version\": \"$version\"" \
        "\"feedback-sdk-$version.aar\""; do
        if ! grep -Fq "$expected" "$base.module"; then
            echo "SDK $version module metadata is missing $expected" >&2
            exit 4
        fi
    done

    unzip -p "$base.aar" AndroidManifest.xml > "$tmp/manifest-$version.xml"
    manifest=$(tr '\n' ' ' < "$tmp/manifest-$version.xml")
    if ! grep -Eq '<manifest[^>]*package="dev\.mobilesdklab\.feedback"' <<< "$manifest"; then
        echo "SDK $version manifest does not declare package dev.mobilesdklab.feedback" >&2
        exit 4
    fi
    if ! grep -Eq '<uses-sdk[^>]*android:minSdkVersion="23"' <<< "$manifest"; then
        echo "SDK $version manifest does not declare minSdkVersion 23" >&2
        exit 4
    fi
    if grep -Eq '<(application|activity|service|receiver|provider|uses-permission)' <<< "$manifest"; then
        echo "SDK $version manifest contains an app component or permission" >&2
        exit 4
    fi
    unzip -p "$base.aar" classes.jar > "$tmp/classes-$version.jar"
    classes=$(unzip -Z1 "$tmp/classes-$version.jar")
    grep -qx 'dev/mobilesdklab/feedback/FeedbackSdk.class' <<< "$classes"
    if grep -q '^dev/mobilesdklab/host/' <<< "$classes"; then
        echo "SDK $version contains Host classes" >&2
        exit 4
    fi
    unzip -p "$tmp/classes-$version.jar" dev/mobilesdklab/feedback/BuildConfig.class \
        | strings | grep -Fxq "$version"
    echo "Validated SDK $version AAR, manifest, checksums, metadata and version"
done

metadata=local-maven/dev/mobilesdklab/feedback-sdk/maven-metadata.xml
[[ -f "$metadata" ]] || { echo "Missing $metadata" >&2; exit 4; }
for expected in \
    '<groupId>dev.mobilesdklab</groupId>' \
    '<artifactId>feedback-sdk</artifactId>' \
    '<version>1.0.0</version>' \
    '<version>1.1.0</version>'; do
    if ! grep -Fq "$expected" "$metadata"; then
        echo "Aggregate Maven metadata is missing $expected" >&2
        exit 4
    fi
done
verify_checksums "$metadata"

javap_bin=${JAVA_HOME:+$JAVA_HOME/bin/}javap
bash scripts/check-jvm-abi.sh "$tmp/classes-1.0.0.jar" "$tmp/classes-1.1.0.jar"
for version in "${sdk_versions[@]}"; do
    "$javap_bin" -public -classpath "$tmp/classes-$version.jar" dev.mobilesdklab.feedback.FeedbackSdk \
        > "$tmp/sdk-api-$version.txt"
done
if grep -Fq ' openWithInitialRating(' "$tmp/sdk-api-1.0.0.txt"; then
    echo 'Frozen SDK 1.0.0 unexpectedly contains the 1.1.0 API' >&2
    exit 4
fi
if ! grep -Fq ' openWithInitialRating(' "$tmp/sdk-api-1.1.0.txt"; then
    echo 'SDK 1.1.0 is missing the additive openWithInitialRating API' >&2
    exit 4
fi
echo 'Validated owner-qualified JVM ABI and additive FeedbackSdk.openWithInitialRating'

echo 'Compiling a legacy JVM consumer once against SDK 1.0.0'
"${gradle[@]}" --init-script scripts/release-probe/classpath.gradle \
    :feedback-sdk:writeReleaseProbeClasspath -PreleaseProbeClasspath="$tmp/probe-classpath"
probe_classpath=$(cat "$tmp/probe-classpath")
mkdir "$tmp/probe"
"${JAVA_HOME:+$JAVA_HOME/bin/}javac" -cp "$tmp/classes-1.0.0.jar:$probe_classpath" \
    -d "$tmp/probe" scripts/release-probe/LegacySdkProbe.java
for version in "${sdk_versions[@]}"; do
    "${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp "$tmp/probe:$tmp/classes-$version.jar:$probe_classpath" \
        LegacySdkProbe "$tmp/classes-$version.jar"
done

deps=$("${gradle[@]}" :host-app:dependencies --configuration debugRuntimeClasspath \
    -PuseMavenSdk=true -PfeedbackSdkVersion=1.1.0)
grep -q 'dev.mobilesdklab:feedback-sdk:1.1.0' <<< "$deps"
if grep -q 'project :feedback-sdk' <<< "$deps"; then
    echo 'Host still resolves the SDK project instead of local Maven' >&2
    exit 4
fi
echo 'Host resolves dev.mobilesdklab:feedback-sdk from local Maven'

matrix_root=build/release-matrix
rm -rf "$matrix_root"
for entry in "${matrix[@]}"; do
    IFS=: read -r host_version sdk_version host_code <<< "$entry"
    target="$matrix_root/host-$host_version-sdk-$sdk_version"
    mkdir -p "$target"
    echo "Building Host $host_version ($host_code) with SDK $sdk_version"
    "${gradle[@]}" :host-app:assembleDebug :host-app:assembleDebugAndroidTest \
        -PuseMavenSdk=true \
        -PfeedbackSdkVersion="$sdk_version" \
        -PhostVersionCode="$host_code" \
        -PhostVersionName="$host_version"
    cp host-app/build/outputs/apk/debug/host-app-debug.apk "$target/"
    cp host-app/build/outputs/apk/androidTest/debug/host-app-debug-androidTest.apk "$target/"
done

if [[ -z "$serial" ]]; then
    echo "Release artifacts and host compatibility matrix built in $matrix_root"
    exit 0
fi

install_apk() {
    assert_target
    "$adb" -s "$serial" install -r "$1" >/dev/null
}

run_compat() {
    local host_version=$1
    local sdk_version=$2
    local output
    assert_target
    output=$("$adb" -s "$serial" shell am instrument -w -r \
        -e class dev.mobilesdklab.host.ReleaseCompatibilityTest#bundledSdkVersionOpensFormAndReturnsOneSubmittedResult \
        -e expectedHostVersion "$host_version" \
        -e expectedHostVersionCode "${3}" \
        -e expectedSdkVersion "$sdk_version" \
        dev.mobilesdklab.host.test/androidx.test.runner.AndroidJUnitRunner)
    if ! printf '%s\n' "$output" | python3 -B scripts/instrumentation_gate.py release-check; then
        printf '%s\n' "$output" >&2
        echo "Compatibility check failed for Host $host_version and SDK $sdk_version" >&2
        exit 5
    fi
    echo "PASS release compatibility: Host $host_version / SDK $sdk_version"
}

for entry in "${matrix[@]}"; do
    IFS=: read -r host_version sdk_version host_code <<< "$entry"
    target="$matrix_root/host-$host_version-sdk-$sdk_version"
    echo "Device compatibility: Host $host_version + SDK $sdk_version"
    "$adb" -s "$serial" uninstall dev.mobilesdklab.host >/dev/null 2>&1 || true
    "$adb" -s "$serial" uninstall dev.mobilesdklab.host.test >/dev/null 2>&1 || true
    "$adb" -s "$serial" install "$target/host-app-debug.apk" >/dev/null
    "$adb" -s "$serial" install "$target/host-app-debug-androidTest.apk" >/dev/null
    run_compat "$host_version" "$sdk_version" "$host_code"
done

baseline="$matrix_root/host-1.0.0-sdk-1.0.0"
current="$matrix_root/host-1.1.0-sdk-1.1.0"
old_sdk="$matrix_root/host-1.1.0-sdk-1.0.0"

echo 'Device update: Host 1.0.0 / SDK 1.0.0 -> Host 1.1.0 / SDK 1.1.0'
assert_target
"$adb" -s "$serial" uninstall dev.mobilesdklab.host >/dev/null 2>&1 || true
"$adb" -s "$serial" uninstall dev.mobilesdklab.host.test >/dev/null 2>&1 || true
"$adb" -s "$serial" install "$baseline/host-app-debug.apk" >/dev/null
"$adb" -s "$serial" install "$baseline/host-app-debug-androidTest.apk" >/dev/null
run_compat 1.0.0 1.0.0 1
assert_target
"$adb" -s "$serial" install -r "$current/host-app-debug.apk" >/dev/null
install_apk "$current/host-app-debug-androidTest.apk"
run_compat 1.1.0 1.1.0 2

echo 'Device SDK rollback: Host 1.1.0 / SDK 1.1.0 -> Host 1.1.0 / SDK 1.0.0'
assert_target
"$adb" -s "$serial" install -r "$old_sdk/host-app-debug.apk" >/dev/null
install_apk "$old_sdk/host-app-debug-androidTest.apk"
run_compat 1.1.0 1.0.0 2

echo 'Device SDK re-upgrade: Host 1.1.0 / SDK 1.0.0 -> Host 1.1.0 / SDK 1.1.0'
assert_target
"$adb" -s "$serial" install -r "$current/host-app-debug.apk" >/dev/null
install_apk "$current/host-app-debug-androidTest.apk"
run_compat 1.1.0 1.1.0 2

echo 'Device rollback: Host 1.1.0 / SDK 1.1.0 -> Host 1.0.0 / SDK 1.0.0'
assert_target
"$adb" -s "$serial" install -r -d "$baseline/host-app-debug.apk" >/dev/null
install_apk "$baseline/host-app-debug-androidTest.apk"
run_compat 1.0.0 1.0.0 1

echo 'Release verification passed'

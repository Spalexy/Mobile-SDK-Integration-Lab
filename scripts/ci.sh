#!/usr/bin/env bash
set -euo pipefail
usage() { echo 'Usage: bash scripts/ci.sh {checks|device|release} [--offline] [--emulator SERIAL AVD_NAME]'; }

profile=${1:-}
case "$profile" in
    checks|device|release) shift ;;
    --help|-h) usage; exit 0 ;;
    *) usage >&2; exit 2 ;;
esac
args=()
device=0
while [[ $# -gt 0 ]]; do
    case "$1" in
        --offline) args+=(--offline); shift ;;
        --emulator)
            [[ $# -ge 3 && "$2" =~ ^emulator-[0-9]+$ && -n "$3" && "$device" -eq 0 && "$profile" != checks ]] ||
                { usage >&2; exit 2; }
            args+=(--emulator "$2" "$3"); device=1; shift 3 ;;
        *) usage >&2; exit 2 ;;
    esac
done
[[ "$profile" != device || "$device" -eq 1 ]] || { usage >&2; exit 2; }

cd "$(dirname "$0")/.."
evidence="build/ci-evidence/$profile"
rm -rf "$evidence"
mkdir -p "$evidence"
log=$(mktemp)
bundle=
phase=initialization
finish() {
    local code=$? status=PASS
    if [[ "$code" != 0 ]]; then status=FAIL; fi
    printf '%s %s (phase: %s, exit: %s)\n' "$status" "$profile" "$phase" "$code" | tee "$evidence/result.txt"
    rm -f "$log"
    if [[ -n "$bundle" ]]; then rm -rf "$bundle"; fi
    exit "$code"
}
trap finish EXIT
git rev-parse HEAD > "$evidence/revision.txt"
if [[ -n "$(git status --porcelain)" ]]; then
    echo 'modified worktree' > "$evidence/worktree.txt"
else
    echo 'clean worktree' > "$evidence/worktree.txt"
fi
if [[ "$device" -eq 0 ]]; then
    echo 'SKIP Android device checks: no emulator selected for this profile.' | tee "$evidence/device-status.txt"
fi

case "$profile" in
    checks|device)
        phase=build-and-regression
        bash scripts/verify.sh ${args[@]+"${args[@]}"} 2>&1 | tee "$log"
        phase=evidence
        python3 -B scripts/ci-evidence.py "$evidence"
        if [[ "$device" -eq 1 ]]; then
            # Only the validated status lines, without logcat, paths or raw runner output.
            grep -E '^Instrumentation total: [0-9]+ PASS, [0-9]+ SKIP, 0 FAIL$' "$log" > "$evidence/device-status.txt"
        fi
        ;;
    release)
        phase=offline-release-gates
        bash scripts/test-jvm-abi.sh
        python3 -B scripts/test_instrumentation_gate.py GateTests.test_release_cli_rejects_skip_and_wrong_test_even_with_ok_summary
        phase=release-verification
        bash scripts/verify-release.sh ${args[@]+"${args[@]}"} 2>&1 | tee "$log"
        if [[ "$device" -eq 1 ]]; then
            grep -Fxq 'Release verification passed' "$log"
            count=$(grep -Ec '^PASS release compatibility: Host [0-9.]+ / SDK [0-9.]+$' "$log")
            [[ "$count" -eq 9 ]]
            echo 'Release compatibility: 9 PASS, 0 SKIP, 0 FAIL' > "$evidence/device-status.txt"
        fi
        phase=release-artifacts
        bundle=$(mktemp -d)
        cp local-maven/dev/mobilesdklab/feedback-sdk/1.1.0/feedback-sdk-1.1.0.aar "$bundle/"
        cp build/release-matrix/host-1.1.0-sdk-1.1.0/host-app-debug.apk "$bundle/"
        (cd "$bundle" && shasum -a 256 feedback-sdk-1.1.0.aar host-app-debug.apk > SHA256SUMS && shasum -a 256 -c SHA256SUMS)
        mv "$bundle" "$evidence/candidate"
        bundle=
        ;;
esac
phase=complete

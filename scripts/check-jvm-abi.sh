#!/usr/bin/env bash
set -euo pipefail
export LC_ALL=C

if [[ $# -ne 2 ]]; then
    echo 'Usage: bash scripts/check-jvm-abi.sh BASELINE.jar CANDIDATE.jar' >&2
    exit 2
fi

javap_bin=${JAVA_HOME:+$JAVA_HOME/bin/}javap
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

extract_api() {
    local jar=$1 inventory entry owner
    inventory=$(unzip -Z1 "$jar")
    while IFS= read -r entry; do
        [[ "$entry" == *.class && "$entry" != META-INF/* && "$entry" != module-info.class ]] || continue
        owner=${entry%.class}
        owner=${owner//\//.}
        "$javap_bin" -public -s -classpath "$jar" "$owner" | awk -v owner="$owner" '
            / \{$/ { print owner " | class | " $0; classes++; next }
            /^  [^ ]/ {
                if (member != "") exit 2
                member = substr($0, 3)
                next
            }
            /^    descriptor: / {
                if (member == "") exit 2
                print owner " | " member " | " substr($0, 17)
                member = ""
            }
            END { if (classes != 1 || member != "") exit 2 }
        ' || { echo "Could not extract ABI for $owner from $jar" >&2; return 4; }
    done <<< "$inventory"
}

extract_api "$1" > "$tmp/baseline.raw"
extract_api "$2" > "$tmp/candidate.raw"
[[ -s "$tmp/baseline.raw" && -s "$tmp/candidate.raw" ]] || { echo 'Empty JVM ABI input' >&2; exit 4; }
sort -u "$tmp/baseline.raw" > "$tmp/baseline"
sort -u "$tmp/candidate.raw" > "$tmp/candidate"
comm -23 "$tmp/baseline" "$tmp/candidate" > "$tmp/missing"
if [[ -s "$tmp/missing" ]]; then
    echo 'Missing baseline JVM declarations (owner | declaration | descriptor):' >&2
    cat "$tmp/missing" >&2
    exit 4
fi

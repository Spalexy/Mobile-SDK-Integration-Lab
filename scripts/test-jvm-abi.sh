#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
javac_bin=${JAVA_HOME:+$JAVA_HOME/bin/}javac
jar_bin=${JAVA_HOME:+$JAVA_HOME/bin/}jar
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

mkdir -p "$tmp/src"
cat > "$tmp/src/Other.java" <<'JAVA'
package fixture;
public class Other {
    public int shared(String value) { return value.length(); }
}
JAVA

build_fixture() {
    local name=$1
    mkdir -p "$tmp/$name"
    "$javac_bin" -d "$tmp/$name" "$tmp/src/"*.java
    "$jar_bin" cf "$tmp/$name.jar" -C "$tmp/$name" .
}

cat > "$tmp/src/Owner.java" <<'JAVA'
package fixture;
public class Owner {
    public int shared(String value) { return value.length(); }
}
JAVA
build_fixture baseline
cat > "$tmp/src/Owner.java" <<'JAVA'
package fixture;
public class Owner {
    public int shared(String value) { return value.length(); }
    public int added() { return 1; }
}
JAVA
build_fixture additive
bash scripts/check-jvm-abi.sh "$tmp/baseline.jar" "$tmp/additive.jar"

cat > "$tmp/src/Owner.java" <<'JAVA'
package fixture;
public class Owner {
    public int shared(Object value) { return 0; }
}
JAVA
build_fixture removed
if bash scripts/check-jvm-abi.sh "$tmp/baseline.jar" "$tmp/removed.jar" > "$tmp/error" 2>&1; then
    echo 'Expected the missing Owner method to fail, even with its twin in Other' >&2
    exit 1
else
    [[ $? -eq 4 ]]
fi
grep -Fxq 'fixture.Owner | public int shared(java.lang.String); | (Ljava/lang/String;)I' "$tmp/error"
echo 'JVM ABI regression passed: additive method accepted, missing owner signature rejected'

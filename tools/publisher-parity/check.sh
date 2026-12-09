#!/usr/bin/env bash
# Checks the publisher's TypeScript rules code against the Kotlin core, via rules-cli.
# For every fixture proposal, both must print the same lines, exit the same way and
# (when they write a file) write the same bytes. Also: a file signed by the TypeScript
# code must pass the Kotlin signature check.
# Needs: deno on PATH (or DENO=/path/to/deno), JDK 17+. Run from anywhere.
set -euo pipefail
cd "$(dirname "$0")/../.."
DENO="${DENO:-deno}"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

./gradlew -q --no-daemon :rules-cli:installDist
KT=rules-cli/build/install/rules-cli/bin/rules-cli
V2=core/src/main/resources/scam_rules_v2.json

"$KT" migrate-v1 core/src/main/resources/scam_rules.json "$WORK/v1-migrated.json" > /dev/null

run() { # side base proposal out
  local side=$1 base=$2 prop=$3 out=$4 code=0
  # The JVM may print "Picked up JAVA_TOOL_OPTIONS ..." on some machines: not part of the output.
  if [ "$side" = kt ]; then
    "$KT" apply "$base" "$prop" "$out" "$VER" > "$out.raw" 2>&1 || code=$?
    grep -v '^Picked up ' "$out.raw" > "$out.log" || true
  else "$DENO" run -q --allow-read --allow-write tools/publisher-parity/ts_cli.ts apply "$base" "$prop" "$out" "$VER" > "$out.log" 2>&1 || code=$?
  fi
  echo "$code" > "$out.code"
}

fail=0
check() { # name base proposal
  local name=$1 base=$2 prop=$3
  run kt "$base" "$prop" "$WORK/$name.kt.json"
  run ts "$base" "$prop" "$WORK/$name.ts.json"
  local kc tc
  kc=$(cat "$WORK/$name.kt.json.code"); tc=$(cat "$WORK/$name.ts.json.code")
  if [ "$kc" != "$tc" ] || ! diff -q "$WORK/$name.kt.json.log" "$WORK/$name.ts.json.log" > /dev/null; then
    echo "DIFFERENT  $name (exit kotlin $kc, typescript $tc)"; diff "$WORK/$name.kt.json.log" "$WORK/$name.ts.json.log" || true; fail=1; return
  fi
  if [ "$kc" = 0 ] && ! cmp -s "$WORK/$name.kt.json" "$WORK/$name.ts.json"; then
    echo "DIFFERENT  $name (files differ)"; diff "$WORK/$name.kt.json" "$WORK/$name.ts.json" | head -20; fail=1; return
  fi
  echo "same       $name: $(head -1 "$WORK/$name.kt.json.log")"
}

# Each approved proposal sets the next version, as the publisher does.
VER=2 check approved-0002-on-v1 "$WORK/v1-migrated.json" proposals/applied/0002-mobile-categories.json
VER=3 check approved-0003-on-0002 "$WORK/approved-0002-on-v1.ts.json" proposals/applied/0003-fewer-false-alarms.json
# The approved proposals, in order, must rebuild the bundled rules file (version 3).
cmp -s "$WORK/approved-0003-on-0002.ts.json" "$V2" \
  && echo "same       TypeScript rebuilds the bundled rules file exactly" \
  || { echo "DIFFERENT  TypeScript does not rebuild the bundled rules file"; fail=1; }

for f in tools/publisher-parity/fixtures/*.json; do
  VER=4 check "$(basename "$f" .json)" "$V2" "$f"
done

# Cross-signing: TypeScript signs, Kotlin verifies.
"$KT" keygen "$WORK/private.key" "$WORK/public.key" > /dev/null
"$DENO" run -q --allow-read --allow-write tools/publisher-parity/ts_cli.ts sign "$V2" "$WORK/private.key" "$WORK/v2.sig"
if "$KT" verify "$V2" "$WORK/v2.sig" "$WORK/public.key" > /dev/null; then echo "same       TypeScript signature passes the Kotlin check"
else echo "DIFFERENT  Kotlin refuses the TypeScript signature"; fail=1; fi

[ "$fail" = 0 ] && echo "Publisher parity: all same" || { echo "Publisher parity: FAILED"; exit 1; }

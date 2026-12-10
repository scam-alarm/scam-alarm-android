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

# Scoring: every test-set message and every tricky case, with the bundled rules and with
# a blocklist added, must give the same score, level and findings.
same_lines() { # name, then the command for each side runs with output files $WORK/name.kt / .ts
  local name=$1; shift
  grep -v '^Picked up ' "$WORK/$name.kt" > "$WORK/$name.kt.clean" || true
  if diff -q "$WORK/$name.kt.clean" "$WORK/$name.ts" > /dev/null; then echo "same       $name"
  else echo "DIFFERENT  $name"; diff "$WORK/$name.kt.clean" "$WORK/$name.ts" | head -20; fail=1; fi
}
VER=4 run kt "$V2" tools/publisher-parity/fixtures/blocklist.json "$WORK/with-blocklist.json"
for rules in "$V2" "$WORK/with-blocklist.json"; do
  for msgs in testset/testset.json tools/publisher-parity/score-cases/cases.json; do
    name="scores-$(basename "$rules" .json)-$(basename "$msgs" .json)"
    "$KT" explain-all "$rules" "$msgs" > "$WORK/$name.kt" 2>&1 || true
    "$DENO" run -q --allow-read tools/publisher-parity/ts_cli.ts explain-all "$rules" "$msgs" > "$WORK/$name.ts" 2>&1 || true
    same_lines "$name"
  done
done

# Test-set evaluation of every proposal: same lines, same exit code.
for f in proposals/applied/*.json proposals/*.json tools/publisher-parity/fixtures/*.json; do
  [ -e "$f" ] || continue
  name="evaluate-$(basename "$f" .json)"
  kc=0; tc=0
  "$KT" evaluate "$V2" testset/testset.json "$f" > "$WORK/$name.kt" 2>&1 || kc=$?
  "$DENO" run -q --allow-read tools/publisher-parity/ts_cli.ts evaluate "$V2" testset/testset.json "$f" > "$WORK/$name.ts" 2>&1 || tc=$?
  [ "$kc" = 2 ] && [ "$tc" = 2 ] && { echo "same       $name: both refuse it"; continue; }
  [ "$kc" != "$tc" ] && { echo "DIFFERENT  $name (exit kotlin $kc, typescript $tc)"; fail=1; }
  same_lines "$name"
done

# Download: the real publisher writes a bucket; the phone's Kotlin downloader accepts it,
# and refuses it when the file is changed or signed by another key.
"$KT" keygen "$WORK/dl.key" "$WORK/dl.pub" > /dev/null
"$KT" keygen "$WORK/other.key" "$WORK/other.pub" > /dev/null
"$DENO" run -q --allow-read --allow-write tools/publisher-parity/ts_cli.ts publish-dir "$WORK/bucket" "$WORK/dl.key" "$V2" tools/publisher-parity/fixtures/add-remove-weight.json > /dev/null
want="Updated to version $(( $(grep -m1 '"version"' "$V2" | tr -dc 0-9) + 1 ))"
got=$("$KT" check-download "$WORK/bucket" "$WORK/dl.pub" 2>&1 | grep -v '^Picked up ' || true)
[ "$got" = "$want" ] && echo "same       phone downloads what the publisher wrote" || { echo "DIFFERENT  download: $got (wanted $want)"; fail=1; }
"$KT" check-download "$WORK/bucket" "$WORK/other.pub" > /dev/null 2>&1 \
  && { echo "DIFFERENT  download accepted another key"; fail=1; } || echo "same       phone refuses another key"
for f in "$WORK"/bucket/v*/rules.json; do :; done
printf ' ' >> "$f"
"$KT" check-download "$WORK/bucket" "$WORK/dl.pub" > /dev/null 2>&1 \
  && { echo "DIFFERENT  download accepted a changed file"; fail=1; } || echo "same       phone refuses a changed file"

# Cross-signing: TypeScript signs, Kotlin verifies.
"$KT" keygen "$WORK/private.key" "$WORK/public.key" > /dev/null
"$DENO" run -q --allow-read --allow-write tools/publisher-parity/ts_cli.ts sign "$V2" "$WORK/private.key" "$WORK/v2.sig"
if "$KT" verify "$V2" "$WORK/v2.sig" "$WORK/public.key" > /dev/null; then echo "same       TypeScript signature passes the Kotlin check"
else echo "DIFFERENT  Kotlin refuses the TypeScript signature"; fail=1; fi

[ "$fail" = 0 ] && echo "Publisher parity: all same" || { echo "Publisher parity: FAILED"; exit 1; }

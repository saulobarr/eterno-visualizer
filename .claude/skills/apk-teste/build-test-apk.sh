#!/usr/bin/env bash
# Builds the "Eterno Teste" APK: same code as the branch, but package com.eterno.visualizer.teste
# and its own name, so it installs NEXT TO the Beta (never over it). Restores both files after.
set -euo pipefail
root="$(git rev-parse --show-toplevel)"; cd "$root"
out="${1:-$root/app/build/outputs/apk/teste}"
version=$(sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' app/build.gradle.kts | head -1)
short=$(printf '%s' "$version" | cut -d- -f1)
label="Eterno Teste ${short}"
backup=$(mktemp -d)
cp app/build.gradle.kts "$backup/"; cp app/src/debug/res/values/strings.xml "$backup/"
restore() { cp "$backup/build.gradle.kts" app/build.gradle.kts; cp "$backup/strings.xml" app/src/debug/res/values/strings.xml; rm -rf "$backup"; }
trap restore EXIT
sed -i 's/applicationIdSuffix = ".beta"/applicationIdSuffix = ".teste"/' app/build.gradle.kts
sed -i "s/>Eterno Studio Beta</>${label}</" app/src/debug/res/values/strings.xml
./gradlew --no-daemon -q :app:assembleDebug
mkdir -p "$out"
dest="$out/Eterno-Teste-${short}.apk"
cp app/build/outputs/apk/debug/app-debug.apk "$dest"
echo "$dest"

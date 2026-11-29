#!/usr/bin/env bash
# Builds the web app with Gradle, one build at a time (several people / agents may share this
# checkout and the PC has little free memory). Usage, from anywhere:
#   web/build.sh :app:compileKotlinWasmJs        compile check of the screens
#   web/build.sh :core:wasmJsNodeTest            the Android unit tests on the web engine
#   web/build.sh :app:wasmJsBrowserDistribution  the site, in web/app/build/dist/wasmJs/productionExecutable
LOCK="${TMPDIR:-/tmp}/skyward-web-build.lock"
until mkdir "$LOCK" 2>/dev/null; do
  # a lock older than 30 minutes was left by a build that died
  if [ -n "$(find "$LOCK" -maxdepth 0 -mmin +30 2>/dev/null)" ]; then rmdir "$LOCK" 2>/dev/null; continue; fi
  sleep 5
done
trap 'rmdir "$LOCK" 2>/dev/null' EXIT
cd "$(dirname "$0")/.." || exit 1
export JAVA_HOME="${JAVA_HOME:-C:/Program Files/Eclipse Adoptium/jdk-17.0.21.9-hotspot}"
./gradlew.bat -p web --console=plain "$@" 2>&1 | grep -vE "^w: |^warning:" 
exit "${PIPESTATUS[0]}"

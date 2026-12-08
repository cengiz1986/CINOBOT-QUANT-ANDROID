#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$(realpath "$0")")"
# Do not execute accidentally on a local/live host.
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted && "${RUNNER_OS:-}" == Linux && "${RUNNER_ARCH:-}" == X64 ]] || { echo 'BLOCK: standard GitHub hosted Linux x64 runner required'; exit 2; }
[[ "${GITHUB_REPOSITORY:-}" == cengiz1986/CINOBOT-QUANT-ANDROID && "${GITHUB_EVENT_NAME:-}" == push && "${GITHUB_REF:-}" == refs/heads/research/v8-java-only-20261208 && "${PUBLIC_REPOSITORY_CONFIRMED:-}" == true ]] || { echo 'BLOCK: public target/isolated push guard'; exit 2; }
python3 - <<'GUARD'
import json,os
with open(os.environ['GITHUB_EVENT_PATH']) as f: e=json.load(f)
assert e['before']=='b156655ec1477d3aa871fb16f66b6a9211eee7d9' and e['ref']=='refs/heads/research/v8-java-only-20261208' and e['repository']['private'] is False and not e.get('deleted'), 'Unexpected event'
GUARD
sha256sum -c SOURCE_SHA256SUMS.txt
[[ -n "${RUNNER_TEMP:-}" && -d "$RUNNER_TEMP" ]]
work=$(mktemp -d "$RUNNER_TEMP/cinobot-v8-java.XXXXXX")
trap 'rm -rf -- "$work"' EXIT
export JAVA_HOME="${JAVA_HOME_17_X64:?JDK 17 missing}"
export PATH="$JAVA_HOME/bin:$PATH"
export GRADLE_USER_HOME="$work/gradle-home"
java -version
java -version 2>&1 | grep -q 'version "17\.'
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
[[ -n "$sdk" ]] || { echo 'BLOCK: Android SDK root absent'; exit 2; }
export ANDROID_HOME="$sdk" ANDROID_SDK_ROOT="$sdk"
# Only obtain missing SDK components from official SDK manager.
if [[ ! -s "$sdk/platforms/android-35/android.jar" || ! -d "$sdk/build-tools/35.0.0" ]]; then
  command -v sdkmanager >/dev/null || { echo 'BLOCK: official sdkmanager missing'; exit 2; }
  sdkmanager --install 'platforms;android-35' 'build-tools;35.0.0'
fi
test -s "$sdk/platforms/android-35/android.jar"
sha256sum "$sdk/platforms/android-35/android.jar"
# Fixed official distribution hash, no persistent cache.
curl --proto '=https' --proto-redir '=https' --fail --silent --show-error --location --max-time 180 https://services.gradle.org/distributions/gradle-8.9-bin.zip -o "$work/gradle.zip"
printf '%s  %s\n' d725d707bfabd4dfdc958c624003b3c80accc03f7037b5122c4b1d0ef15cecab "$work/gradle.zip" | sha256sum -c -
unzip -q "$work/gradle.zip" -d "$work"
# Build in a scratch tree; no surrounding existing project or user Gradle init scripts.
mkdir "$work/project"
cp -R app settings.gradle build.gradle gradle.properties SOURCE_SHA256SUMS.txt "$work/project/"
cd "$work/project"
set +e
"$work/gradle-8.9/bin/gradle" --no-daemon --no-build-cache --no-configuration-cache --max-workers=2 --console=plain -Pandroid.builder.sdkDownload=false :app:compileDebugJavaWithJavac :app:auditResolvedCompileClasspath
rc=$?
set -e
if find . -type f \( -iname '*.apk' -o -iname '*.aab' -o -iname '*.dex' \) -print -quit | grep -q .; then echo 'BLOCK: prohibited output detected'; exit 3; fi
if (( rc != 0 )); then echo "JAVA_COMPILE_OR_AUDIT_FAILED=$rc"; exit "$rc"; fi
count=$(find app/build -type f -name '*.class' | wc -l)
(( count > 0 )) || { echo 'BLOCK: no compiled classes'; exit 4; }
find app/build -type f -name '*.class' -print0 | sort -z | xargs -0 sha256sum
printf 'JAVA_COMPILE_AND_AUDIT_OK classes=%s APK=0 AAB=0 DEX=0\n' "$count"

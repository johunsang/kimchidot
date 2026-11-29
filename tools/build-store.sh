#!/bin/bash
# Google Play 스토어판 AAB (buildType store: docs/store/PLAY-POLICY.md 대로 권한·기능 뺌, 업로드 키 서명)
# 업로드 키 _secrets/apps/kimchi/kimchi-upload.jks, 비밀번호는 키체인 kimchi-android-upload 에서만 읽는다.
# 버전은 app/build.gradle.kts 의 versionCode(올릴 때마다 증가)·versionName
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME=${JAVA_HOME:-/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home}
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
export KIMCHI_KEYSTORE="$HOME/Documents/dev/_secrets/apps/kimchi/kimchi-upload.jks"
export KIMCHI_KEYSTORE_PASSWORD="$(security find-generic-password -a kimchi -s kimchi-android-upload -w)"
./gradlew :app:bundleStore -q
VER=$(grep -o 'versionName = "[^"]*"' app/build.gradle.kts | cut -d'"' -f2); VC=$(grep -o 'versionCode = [0-9]*' app/build.gradle.kts | awk '{print $3}')
mkdir -p release && rm -f release/kimchi-store-*.aab
cp app/build/outputs/bundle/store/app-store.aab release/kimchi-store-$VER-$VC.aab
echo "AAB: release/kimchi-store-$VER-$VC.aab"

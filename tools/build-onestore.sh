#!/bin/bash
# 원스토어 심사판 APK (buildType onestore: 스토어판 구성 + 패키지 com.kekestudio.kimchi.one, 문자는 기본 어시스턴트 지정 없이, 자동 업데이트 없음)
# 서명은 Play 업로드 키와 같은 키(_secrets/apps/kimchi/kimchi-upload.jks), 비밀번호는 키체인 kimchi-android-upload 에서만 읽는다.
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME=${JAVA_HOME:-/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home}
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
export KIMCHI_KEYSTORE="$HOME/Documents/dev/_secrets/apps/kimchi/kimchi-upload.jks"
export KIMCHI_KEYSTORE_PASSWORD="$(security find-generic-password -a kimchi -s kimchi-android-upload -w)"
./gradlew :app:assembleOnestore -q
VER=$(grep -o 'versionName = "[^"]*"' app/build.gradle.kts | cut -d'"' -f2); VC=$(grep -o 'versionCode = [0-9]*' app/build.gradle.kts | awk '{print $3}')
mkdir -p release && rm -f release/kimchi-onestore-*.apk
cp app/build/outputs/apk/onestore/app-onestore.apk release/kimchi-onestore-$VER-$VC.apk
echo "APK: release/kimchi-onestore-$VER-$VC.apk"

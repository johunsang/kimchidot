#!/bin/bash
# 홈페이지 직접 설치판 APK (buildType direct: 원스토어판 + 자동 업데이트·앞 서비스, 패키지 com.kekestudio.kimchi.one). Play·원스토어에 올리지 않는다
# 서명은 Play 업로드 키와 같은 키(_secrets/apps/kimchi/kimchi-upload.jks), 비밀번호는 키체인 kimchi-android-upload 에서만 읽는다.
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME=${JAVA_HOME:-/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home}
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
export KIMCHI_KEYSTORE="$HOME/Documents/dev/_secrets/apps/kimchi/kimchi-upload.jks"
export KIMCHI_KEYSTORE_PASSWORD="$(security find-generic-password -a kimchi -s kimchi-android-upload -w)"
./gradlew :app:assembleDirect -q
VER=$(grep -o 'versionName = "[^"]*"' app/build.gradle.kts | cut -d'"' -f2); VC=$(grep -o 'versionCode = [0-9]*' app/build.gradle.kts | awk '{print $3}')
mkdir -p release && rm -f release/kimchi-direct-*.apk
cp app/build/outputs/apk/direct/app-direct.apk release/kimchi-direct-$VER-$VC.apk
echo "APK: release/kimchi-direct-$VER-$VC.apk"

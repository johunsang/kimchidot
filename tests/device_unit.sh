#!/bin/zsh
# 기기 테스트(앱을 지우지 않음): ./tests/device_unit.sh [기기]
D=${1:-DEVICE_SERIAL}; cd "$(dirname $0)/.."
./gradlew -q assembleDebug assembleDebugAndroidTest || exit 1
adb -s $D install -r app/build/outputs/apk/debug/app-debug.apk >/dev/null && adb -s $D install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk >/dev/null
adb -s $D shell am instrument -w com.kekestudio.kimchi.test/androidx.test.runner.AndroidJUnitRunner

#!/bin/bash
# Cần: JDK, aapt, apksigner, zipalign, dalvik-exchange, junit4 và android.jar (gói Ubuntu cùng tên).
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_TOOL_OPTIONS=
SDK=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
JU=/usr/share/java/junit4.jar:/usr/share/java/hamcrest-all.jar
rm -rf out/{classes,test,dex}; mkdir -p out/{classes,test,dex,dist}
javac -nowarn -Xlint:-options -encoding UTF-8 -source 8 -target 8 -bootclasspath "$SDK" -d out/classes $(find src/main -name '*.java')
javac -nowarn -encoding UTF-8 -cp out/classes:"$SDK":$JU -d out/test $(find src/test -name '*.java')
java -cp out/test:out/classes:$JU:"$SDK" org.junit.runner.JUnitCore com.thuattn.ex2.Ex2Test
dalvik-exchange --dex --min-sdk-version=26 --output=out/dex/classes.dex out/classes
# Gói phủ giữ app chạy nền, nằm trong APK chính.
aapt package -f -M giu-app/AndroidManifest.xml -S giu-app/res -I "$SDK" -F out/giu-raw.apk
zipalign -f 4 out/giu-raw.apk out/giu-aligned.apk
apksigner sign --key keys/platform.pk8 --cert keys/platform.x509.pem --min-sdk-version 28 --out res/raw/keep_apps.apk out/giu-aligned.apk
aapt package -f -M AndroidManifest.xml -S res -I "$SDK" -F out/raw.apk out/dex
zipalign -f 4 out/raw.apk out/aligned.apk
apksigner sign --key keys/platform.pk8 --cert keys/platform.x509.pem --min-sdk-version 28 --out out/dist/HUE-EX2.apk out/aligned.apk
apksigner verify --verbose --print-certs --min-sdk-version 28 out/dist/HUE-EX2.apk | head -8

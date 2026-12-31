#!/bin/bash
# Dựng hai gói nghe ngoại tuyến (chạy trong Git Bash trên Windows).
# Cần: out/giong/lib/{s,v,j} (giải nén AAR sherpa-onnx, vosk-android, jna), out/giong/mo-hinh (mô hình), xem NGUON.txt.
# ./nghe/build.sh a arm64-v8a  ->  out/dist/HUE-EX2-nghe-a-arm64-v8a.apk
set -eo pipefail
cd "$(dirname "$0")/.."
K=$1; ABI=${2:-arm64-v8a}; G=out/giong; O=out/nghe-$K-$ABI-$(date +%s)
SDK="$LOCALAPPDATA/Android/Sdk/platforms/android-34/android.jar"; BT="$LOCALAPPDATA/Android/Sdk/build-tools/34.0.0"
KT="$(cygpath -m "$(find "$HOME/.gradle/wrapper/dists" -name 'kotlin-stdlib-1.9*.jar' | head -1)")"
mkdir -p $O/c $O/root/lib/$ABI $O/assets out/dist
if [ $K = a ]; then
  LIBS=("$G/lib/s/classes.jar" "$KT"); cp $G/lib/s/jni/$ABI/{libonnxruntime,libsherpa-onnx-jni}.so $O/root/lib/$ABI/
  M=$G/mo-hinh/sherpa-onnx-zipformer-vi-30M-int8-2026-02-09; cp $M/{encoder.int8.onnx,decoder.onnx,joiner.int8.onnx,tokens.txt} $O/assets/
else
  LIBS=("$G/lib/v/classes.jar" "$G/lib/j/classes.jar"); cp $G/lib/v/jni/$ABI/*.so $G/lib/j/jni/$ABI/*.so $O/root/lib/$ABI/
  cp -r $G/mo-hinh/vosk-model-small-vn-0.4 $O/assets/vosk
fi
cp nghe/NGUON.txt $O/assets/
javac -nowarn -Xlint:-options -encoding UTF-8 --release 8 -cp "$SDK;${LIBS[0]};${LIBS[1]}" -d $O/c $(find nghe/chung nghe/$K -name '*.java')
(cd $O/c && jar cf ../c.jar .)
# d8 của bản 34 lỗi với JNA.
java -cp "$BT/../36.0.0/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 28 --lib "$SDK" --output $O/root $O/c.jar "${LIBS[@]}"
"$BT/aapt.exe" package -f -M nghe/$K/AndroidManifest.xml -A $O/assets -I "$SDK" -F $O/raw.apk $O/root
"$BT/zipalign.exe" -f 4 $O/raw.apk $O/al.apk
java -jar "$BT/lib/apksigner.jar" sign --key keys/platform.pk8 --cert keys/platform.x509.pem --min-sdk-version 28 --out out/dist/HUE-EX2-nghe-$K-$ABI.apk $O/al.apk
ls -la out/dist/HUE-EX2-nghe-$K-$ABI.apk

#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk=${THOR_SDK:-../thorsdk}
tools=${BUILD_TOOLS:-$sdk/android-14}
android=${ANDROID_JAR:-$sdk/android-34/android.jar}
key=${THOR_KEYDIR:-../sign-thorfit}
r8=${R8_JAR:-$sdk/r8.jar}
if [ ! -e "$r8" ]; then
    mkdir -p build
    r8=build/r8-8.7.18.jar
    if [ ! -e "$r8" ]; then
        curl -fLsS https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.7.18/r8-8.7.18.jar -o "$r8"
    fi
fi
python3 - "$r8" <<'CHECK'
import hashlib, sys
if hashlib.sha256(open(sys.argv[1],"rb").read()).hexdigest() != "58366f77067207c39a17d469de7b05701d2877212a9c55201bcb0af43e59e903":
    sys.exit("R8 8.7.18 checksum mismatch")
CHECK
main=app/src/main
out=build
mkdir -p "$out"
rm -rf "$out/classes" "$out/gen" "$out/libs"
mkdir -p "$out/classes" "$out/gen" "$out/libs"
for mod in aidl api shared provider; do
    unzip -p "vendor/$mod.aar" classes.jar > "$out/libs/$mod.jar"
done
"$tools/aapt2" compile --dir "$main/res" -o "$out/res.zip"
"$tools/aapt2" link -o "$out/base.apk" -I "$android" --manifest "$main/AndroidManifest.xml" -A "$main/assets" --java "$out/gen" "$out/res.zip"
java -m jdk.compiler/com.sun.tools.javac.Main -g:source,lines -source 8 -target 8 -encoding UTF-8 -bootclasspath "$android:$tools/core-lambda-stubs.jar" -cp "$out/libs/api.jar:$out/libs/aidl.jar:$out/libs/shared.jar:$out/libs/provider.jar" -d "$out/classes" $(find "$main/java" "$out/gen" -name '*.java')
java -cp "$r8" com.android.tools.r8.D8 --min-api 33 --lib "$android" --output "$out" $(find "$out/classes" -name '*.class') "$out"/libs/*.jar
(cd "$out"; zip -q -0 base.apk classes.dex)
"$tools/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
"$tools/apksigner" sign --ks "$key/key.p12" --ks-key-alias thorfit --ks-pass "file:$key/pass" --out "$out/ThorFit-1.0.apk" "$out/aligned.apk"
"$tools/apksigner" verify --verbose --print-certs "$out/ThorFit-1.0.apk"
"$tools/zipalign" -c 4 "$out/ThorFit-1.0.apk"

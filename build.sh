#!/bin/sh
# ./build.sh full   reads notifications, install by USB    -> LCD-Home-usb.apk
# ./build.sh tap    no notification access, install by tap -> LCD-Home-tap.apk
# Ubuntu packages: aapt apksigner zipalign dalvik-exchange libandroid-23-java, JDK 11+
set -e
cd "$(dirname "$0")"
KIND=${1:-full}
case $KIND in full) OUT=LCD-Home-usb.apk ;; tap) OUT=LCD-Home-tap.apk ;; *) echo "use: full or tap"; exit 1 ;; esac
JAR=${ANDROID_JAR:-/usr/share/java/com.android.android-23.jar}
S=app/src/main; K=app/src/$KIND; O=build/$KIND-$(date +%s); mkdir -p $O/classes $O/gen
if [ -f $K/AndroidManifest.xml ]; then
    sed -n '/<service/,/<\/service>/p' $K/AndroidManifest.xml > $O/service.xml
    awk -v f=$O/service.xml '/<\/application>/ { while ((getline l < f) > 0) print l } { print }' $S/AndroidManifest.xml > $O/AndroidManifest.xml
else
    cp $S/AndroidManifest.xml $O/AndroidManifest.xml
fi
aapt package -f -m -J $O/gen -M $O/AndroidManifest.xml -S $S/res -A $S/assets -I "$JAR" -F $O/base.apk
javac -nowarn -source 8 -target 8 -bootclasspath "$JAR" -d $O/classes $O/gen/com/prasannar/lcdhome/R.java \
    $S/java/com/prasannar/lcdhome/*.java $K/java/com/prasannar/lcdhome/*.java
dalvik-exchange --dex --min-sdk-version=26 --output=$O/classes.dex $O/classes
(cd $O && aapt add base.apk classes.dex >/dev/null)
zipalign -f 4 $O/base.apk $O/aligned.apk
# Your own key. Android only accepts an update signed with the same one, so keep it safe and out of the repository.
[ -f lcd-home.keystore ] || keytool -genkeypair -keystore lcd-home.keystore -storepass android -keypass android -alias lcd -keyalg RSA -keysize 2048 \
    -validity 10000 -dname "CN=LCD Home" >/dev/null 2>&1
apksigner sign --ks lcd-home.keystore --ks-pass pass:android --key-pass pass:android --ks-key-alias lcd --out $OUT $O/aligned.apk
apksigner verify --min-sdk-version 26 $OUT && echo "$OUT ready"

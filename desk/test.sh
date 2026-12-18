#!/bin/sh
# Draws every screen to /tmp/shots, plays taps, and runs the call logic against stand-in Android classes.
# Needs a JDK and python3.
D=$(cd "$(dirname "$0")" && pwd); S=$D/../app/src/main; J=$S/java/com/prasannar/lcdhome
A=$(mktemp -d); B=$(mktemp -d); mkdir -p /tmp/shots
# Battery rule: the app may never wake a sleeping phone or keep it awake. The ear sensor during a call is the only lock.
if grep -rnE "_WAKEUP|setExact|AllowWhileIdle|setAlarmClock|PARTIAL_WAKE_LOCK|IGNORE_BATTERY|startForeground" $D/../app/src --include=*.java --include=*.xml; then
    echo "FAIL  this would cost battery while the phone sleeps"; exit 1
fi
echo "ok    nothing can wake the phone"
javac -nowarn -d "$A" $D/Desk.java $J/Ui.java $J/LockPage.java $J/Panel.java $J/SettingsPages.java $J/PhonePages.java $J/Nav.java $J/Pen.java $J/Days.java $J/Sys.java $J/Ink.java $J/Icons.java $J/Wall.java $J/Dots.java $J/Words.java $J/Kinds.java || exit 1
java -Djava.awt.headless=true -cp "$A" com.prasannar.lcdhome.Desk $S/assets /tmp/shots || exit 1
python3 $D/fake/gen.py "$B/src" || exit 1
javac -nowarn -d "$B/out" $(find "$B/src" -name '*.java') $J/CallCore.java $J/CallService.java $J/CallReceiver.java $J/Channels.java $J/Crash.java $J/Bus.java $J/Sys.java $J/Panel.java $J/Pen.java $J/Ink.java $J/Icons.java $J/Wall.java $J/Nav.java $J/Ui.java $J/LockPage.java $J/SettingsPages.java $J/PhonePages.java $J/Days.java $J/Words.java $J/Kinds.java || exit 1
java -cp "$B/out" com.prasannar.lcdhome.CallTest
[ $? = 0 ] || exit 1
C=$(mktemp -d); python3 $D/fake/lock.py "$C/src" || exit 1
javac -nowarn -d "$C/out" $(find "$C/src" -name '*.java') $J/LockArt.java $J/Crash.java $J/Panel.java $J/Pen.java $J/Ink.java $J/Icons.java $J/Wall.java $J/Sys.java $J/Nav.java $J/Ui.java $J/LockPage.java $J/SettingsPages.java $J/PhonePages.java $J/Days.java $J/Words.java $J/Kinds.java || exit 1
java -cp "$C/out" com.prasannar.lcdhome.LockTest "$C"
[ $? = 0 ] || exit 1
E=$(mktemp -d); python3 $D/fake/notes.py "$E/src" || exit 1
U="$J/Panel.java $J/Pen.java $J/Ink.java $J/Icons.java $J/Wall.java $J/Sys.java $J/Nav.java $J/Ui.java $J/LockPage.java $J/SettingsPages.java $J/PhonePages.java $J/Days.java $J/Words.java $J/Kinds.java"
javac -nowarn -d "$E/out" $(find "$E/src" -name '*.java') $D/../app/src/full/java/com/prasannar/lcdhome/NoteService.java $J/Crash.java $J/Bus.java $U || exit 1
java -cp "$E/out" com.prasannar.lcdhome.NoteTest

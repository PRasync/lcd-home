#!/bin/sh
# What LCD Home costs on your phone. Needs a USB cable and adb.
#   ./desk/battery.sh reset    start counting, then unplug and use the phone for some hours
#   ./desk/battery.sh          plug in again and read the result
P=com.prasannar.lcdhome
if [ "$1" = reset ]; then
    adb shell dumpsys batterystats --reset >/dev/null && echo "Counting from now. Unplug the phone."
    exit
fi
echo "Wake-ups, locks and processor time since the last reset:"
adb shell dumpsys batterystats --charged $P | grep -iE "wake lock|wakeup|total cpu|foreground activities|background|mobile network|wi-fi network" | head -20
echo "Alarms that could wake the phone (should be none):"
adb shell dumpsys alarm | grep "$P" | grep -E "WAKEUP" || echo "none"

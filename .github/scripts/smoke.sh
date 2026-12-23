#!/bin/bash
# Testanruf im Emulator: planen, sperren, klingeln, abnehmen, vorlesen.
set -x
PKG=de.woller.weihnachtsanruf
mkdir -p shots
tap() { # $1 = Text oder content-desc
  adb shell uiautomator dump /sdcard/u.xml >/dev/null
  adb shell cat /sdcard/u.xml > shots/ui.xml
  xy=$(python3 - "$1" <<'P'
import re,sys
for n in re.findall(r'<node [^>]*>',open('shots/ui.xml',encoding='utf8').read()):
    if f'text="{sys.argv[1]}"' in n or f'content-desc="{sys.argv[1]}"' in n:
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n)[1])));print((a[0]+a[2])//2,(a[1]+a[3])//2);break
P
); [ -n "$xy" ] && adb shell input tap $xy; }
shot() { adb exec-out screencap -p > shots/$1.png; }
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity; sleep 8; shot 1_main
for i in 1 2 3 4; do adb shell input swipe 160 500 160 100 200; done; sleep 2; shot 2_main_unten
tap "Testanruf in 10 Sekunden"; sleep 1
adb shell input keyevent 26; sleep 14; shot 3_klingelt
adb shell dumpsys activity activities | grep -i "ResumedActivity" | tee shots/state.txt
adb shell dumpsys vibrator_manager | head -30 >> shots/state.txt
tap "Anruf annehmen"; sleep 4; shot 4_gespraech
tap "Lautsprecher umschalten"; sleep 1; shot 5_lautsprecher
adb exec-out run-as $PKG cat cache/anruf.wav > shots/anruf.wav
sleep 45; shot 6_ende
# zweiter Anruf bei entsperrtem Handy: Banner oben
adb shell input keyevent 82; adb shell wm dismiss-keyguard
adb shell am start -W -n $PKG/.MainActivity; sleep 3
for i in 1 2 3 4; do adb shell input swipe 160 500 160 100 200; done; sleep 1
tap "Testanruf in 10 Sekunden"; adb shell input keyevent 3; sleep 13; shot 7_banner
adb logcat -d -s Weihnachtsanruf:V AndroidRuntime:E ActivityTaskManager:I > shots/log.txt
cat shots/log.txt | tail -60
exit 0

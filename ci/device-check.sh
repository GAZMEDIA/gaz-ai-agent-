#!/bin/bash
# Temporary: drives the app on an emulator and saves screenshots.
mkdir -p shots; n=0
shot(){ n=$((n+1)); adb exec-out screencap -p > "shots/$(printf %02d $n)-$1.png"; }
taptext(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb pull -q /sdcard/u.xml u.xml >/dev/null
 python3 - "$1" <<'P'
import re,sys,subprocess,xml.etree.ElementTree as E
for n in E.parse('u.xml').iter('node'):
    if sys.argv[1].lower() in n.get('text','').lower() and (sys.argv[1]!='Send' or n.get('text')=='Send'):
        a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds'))); subprocess.run(['adb','shell','input','tap',str((a+c)//2),str((b+d)//2)]); print('tapped',n.get('text')); break
else: print('NOT FOUND',sys.argv[1])
P
}
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm list packages | grep -i messag
adb logcat -c
P=com.replyassistant
adb shell am start -W -n $P/.FriendActivity; sleep 4; shot home
taptext Settings; sleep 3; shot settings
adb shell input swipe 540 1800 540 700; sleep 1; shot settings2
taptext "Download offline"; for i in $(seq 1 40); do sleep 10; adb shell run-as $P ls -l files 2>/dev/null | grep -q litertlm && break; done
sleep 8; shot downloaded; adb shell run-as $P ls -l files
adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1
adb shell am start -W -n $P/.FriendActivity; sleep 2
taptext "need someone"; sleep 5; shot thinking; for i in $(seq 1 24); do sleep 10; adb shell run-as $P cat shared_prefs/gaz_ai_friend.xml | grep -q '&quot;me&quot;:false' && break; done; shot friend-answer
adb shell run-as $P cat shared_prefs/gaz_ai_friend.xml
adb shell cmd package query-activities -a android.intent.action.SENDTO -d sms:5551234 | grep packageName | sort -u
adb emu sms send 5551234 "Hey, are you coming to my birthday on Saturday?"; sleep 4
adb shell am start -a android.intent.action.SENDTO -d sms:5551234; sleep 6; shot sms-open
adb shell settings put secure enabled_accessibility_services $P/$P.ChatAssistService
adb shell settings put secure accessibility_enabled 1; sleep 5; shot bubble
adb emu sms send 5551234 "Everyone will be there, please say yes"; 
sleep 60; shot ready
adb shell input tap 1010 1075; sleep 3; shot window
adb shell input tap 400 1082; sleep 4; shot typing
adb shell input text "this%sis%snot%sit,%smake%sit%sshorter%sand%sfunny"; sleep 1; shot typed
adb shell input tap 900 1082; sleep 45; shot feedback
adb shell input tap 150 943; sleep 5; shot sent
sleep 20; shot after
adb shell input tap 1010 1075; sleep 3; shot reopen
adb shell input keyevent HOME; sleep 2; shot homescreen
adb shell run-as $P cat shared_prefs/gaz_ai_voice.xml
adb shell run-as $P cat shared_prefs/gaz_ai_recent_chat.xml
adb root; sleep 5; adb wait-for-device
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb shell am force-stop $P; at=$(( ($(date +%s)+60)*1000 ))
echo "<map><string name=\"items\">[{&quot;at&quot;:$at,&quot;title&quot;:&quot;Call the supplier&quot;}]</string></map>" > plan.xml
echo '<map><boolean name="online" value="true"/><string name="api_key">gsk_bad</string></map>' > set.xml
for f in plan:gaz_ai_plan set:gaz_ai_settings; do adb push ${f%%:*}.xml /data/local/tmp/x.xml; adb shell chmod 666 /data/local/tmp/x.xml; adb shell "run-as $P cp /data/local/tmp/x.xml shared_prefs/${f##*:}.xml"; done
adb shell am start -W -n $P/.PlanActivity; sleep 3; shot plan
adb shell am broadcast -n $P/.PlanReceiver; adb shell dumpsys alarm | grep -A4 "$P" | head -8
adb shell am start -W -n $P/.FriendActivity; sleep 2; adb shell input tap 400 2253; sleep 2; adb shell input text "how%sfar"; sleep 1; taptext Send; sleep 10; shot online-error
adb shell input keyevent HOME; sleep 150; adb shell cmd statusbar expand-notifications; sleep 2; shot reminder
adb logcat -d | grep -E "FATAL|AndroidRuntime: (at|java|Caused|Process)|E .replyassistant" | tail -40 > shots/log.txt
echo LOGCAT_BEGIN; cut -c1-300 shots/log.txt; echo LOGCAT_END
pip install -q pillow; python3 - <<'P'
import glob,io,base64
from PIL import Image
for f in sorted(glob.glob('shots/*.png')):
    b=io.BytesIO(); Image.open(f).convert('RGB').resize((432,960)).save(b,'JPEG',quality=60)
    d=base64.b64encode(b.getvalue()).decode()
    for i in range(0,len(d),4000): print('SHOT',f[6:],d[i:i+4000])
P
exit 0

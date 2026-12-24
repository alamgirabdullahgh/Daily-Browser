#!/usr/bin/env bash
# এমুলেটরে অ্যাপ ও আসল Chrome-এর একই পর্দার ছবি তোলে (UI মেলানোর জন্য)
set -u
mkdir -p shots
APP=com.rahcare.termuxbrowser
dismiss(){ for i in 1 2 3 4; do taptext "Wait" 1 || taptext "পরে" 1 || break; done; }   # ANR / আপডেট ডায়ালগ সরাই
shot(){ [ "${DISM:-0}" = 1 ] && dismiss; adb exec-out screencap -p > "shots/$1.png"; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb pull /sdcard/ui.xml "shots/$1.xml" >/dev/null 2>&1 || true; }
tap(){ adb shell input tap "$1" "$2"; sleep "${3:-2}"; }
# লেখা/ডেসক্রিপশন দিয়ে ট্যাপ (uiautomator ডাম্পে text|content-desc|resource-id মিললে); না মিললে 1 ফেরত
taptext(){
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1 || return 1
  python3 - "$1" <<'PY' > /tmp/xy.txt
import re,sys
t=sys.argv[1].lower(); x=open('/tmp/u.xml',encoding='utf-8').read()
for m in re.finditer(r'<node [^>]*>',x):
    n=m.group(0)
    g=lambda k:(re.search(k+r'="([^"]*)"',n) or [0,''])[1].lower()
    if t in (g('text'),g('content-desc'),g('resource-id').split('/')[-1]) or (len(t)>3 and t in g('text')):
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
        if b:
            a=[int(v) for v in b.groups()]; print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
  [ -s /tmp/xy.txt ] || return 1
  read X Y < /tmp/xy.txt; adb shell input tap $X $Y; sleep "${2:-2}"
}

adb shell settings put global hide_error_dialogs 1   # লঞ্চারের ANR পপআপ যেন ছবি না ঢাকে
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant com.rahcare.termuxbrowser android.permission.POST_NOTIFICATIONS || true
adb shell pm grant com.android.chrome android.permission.POST_NOTIFICATIONS || true
adb shell wm size > shots/wm-size.txt; adb shell wm density >> shots/wm-size.txt
adb logcat -c

# ---- আমাদের অ্যাপ ----
adb shell am start -n $APP/.MainActivity; sleep 20
DISM=1
shot app-00-dialog
taptext "পরে" 2 || true         # আপডেট-ডায়ালগ
shot app-01-home
adb shell am start -n $APP/.MainActivity >/dev/null 2>&1; sleep 3
tap 1005 198 2; shot app-02-menu
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell am start -n $APP/.MainActivity >/dev/null 2>&1; sleep 3
adb shell dumpsys window | grep -i mCurrentFocus >> shots/notes.txt
tap 903 198 3; shot app-03-tabs
adb shell dumpsys activity activities | grep -m3 -i "mResumedActivity\|topResumed" > shots/app-resumed.txt || true
adb shell dumpsys window | grep -i mCurrentFocus > shots/app-focus.txt || true
adb logcat -d -b crash -t 150 > shots/crash.txt 2>&1 || true
adb shell input keyevent KEYCODE_BACK; sleep 1
# ওয়েবসাইট খোলা অবস্থা + তার মেনু
adb shell am start -a android.intent.action.VIEW -d https://example.com -n $APP/.MainActivity >/dev/null 2>&1; sleep 10
shot app-04-page
# ঠিকানা-বার ফোকাস + সাজেশন
taptext "example.com" 3 || true
shot app-06-address
adb shell input text "exa"; sleep 2; shot app-07-suggest
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell am start -n $APP/.MainActivity >/dev/null 2>&1; sleep 3
tap 1015 200 2; shot app-05-pagemenu
adb shell input keyevent KEYCODE_BACK; sleep 1
# অ্যাপের ভেতরের পাতা (ইতিহাস / বুকমার্ক)
app_inner(){ tap 1015 200 2; taptext "$1" 3 || { adb shell input swipe 800 1600 800 600 300; sleep 1; taptext "$1" 3; } || echo "app menu item not found: $1" >> shots/notes.txt; shot "$2"; adb shell input keyevent KEYCODE_BACK; sleep 1; }
app_inner "History" app-page-history
app_inner "Find in page" app-page-find
app_inner "Bookmarks" app-page-bookmarks
app_inner "Downloads" app-page-downloads
app_inner "Settings" app-page-settings
# সেটিংসের ভেতরের দুটি পাতা
tap 1015 200 2; taptext "Settings" 3 || { adb shell input swipe 800 1600 800 600 300; sleep 1; taptext "Settings" 3; }
taptext "Autofill and passwords" 3; shot app-settings-autofill; adb shell input keyevent KEYCODE_BACK; sleep 1
taptext "Appearance" 3; shot app-settings-appearance; adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell input keyevent KEYCODE_BACK; sleep 1
# হোমের মেনু আবার যাচাই + আমাদের অ্যাপ বাংলা লোকেলে
focus(){ echo "$1: $(adb shell dumpsys window | grep -m1 -i mCurrentFocus)" >> shots/notes.txt; }
adb shell am force-stop $APP; adb logcat -c
adb shell am start -n $APP/.MainActivity >/dev/null 2>&1; sleep 12; taptext "পরে" 2 || true
tap 1015 200 1; taptext "New tab" 3 || true
focus before-home-menu; shot app-08-newtab
tap 1005 198 3; focus after-home-menu; shot app-09-homemenu
adb logcat -d -t 400 | grep -iE "FATAL|AndroidRuntime|rahcare" | tail -60 > shots/menu-log.txt || true
adb shell cmd locale set-app-locales $APP --locales bn >> shots/notes.txt 2>&1 || true
adb shell am force-stop $APP; adb shell am start -n $APP/.MainActivity >/dev/null 2>&1; sleep 12; taptext "পরে" 2 || true
shot appbn-01-home
tap 1015 200 3; shot appbn-02-menu; adb shell input keyevent KEYCODE_BACK; sleep 1
tap 903 198 3; shot appbn-03-tabs; adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell cmd locale set-app-locales $APP --locales en >/dev/null 2>&1 || true
DISM=0

# ---- ট্যাব-গ্রুপ: দুটি ট্যাব, একটির কার্ড টেনে অন্যটির মাঝে ----
adb shell am force-stop $APP; adb shell am start -n $APP/.MainActivity >/dev/null 2>&1; sleep 12; taptext "পরে" 2 || true
tap 1015 200 2; taptext "New tab" 3 || true
tap 903 198 3; shot app-10-tabs2
adb shell input draganddrop 810 770 280 770 2500; sleep 3; shot app-11-grouped
tap 280 770 3; shot app-12-group-open
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1

# ---- Inactive tabs: সব ট্যাবের শেষ-ব্যবহার পুরনো করে ----
adb shell am start -n $APP/.MainActivity >/dev/null 2>&1; sleep 5
for u in https://example.org https://example.net; do adb shell am start -a android.intent.action.VIEW -d $u -n $APP/.MainActivity >/dev/null 2>&1; sleep 8; done
adb shell input keyevent KEYCODE_HOME; sleep 3   # onStop-এ সেশন জমা হয়
adb shell am force-stop $APP
adb exec-out run-as $APP cat shared_prefs/browser.xml > /tmp/p.xml
python3 - <<'PY'
import re,json,html
s=open('/tmp/p.xml').read()
m=re.search(r'<string name="tabused">(.*?)</string>',s)
if m: s=s[:m.start(1)]+json.dumps([1]*len(json.loads(html.unescape(m.group(1)))))+s[m.end(1):]
open('/tmp/p.xml','w').write(s)
PY
adb shell "run-as $APP sh -c 'cat > shared_prefs/browser.xml'" < /tmp/p.xml
adb shell am start -n $APP/.MainActivity >/dev/null 2>&1; sleep 12; taptext "পরে" 2 || true
tap 903 198 3; shot app-13-inactive-card
taptext "inactive tab" 3 || echo "no inactive card" >> shots/notes.txt; shot app-14-inactive-list
adb shell am force-stop $APP; adb shell am start -n $APP/.MainActivity >/dev/null 2>&1; sleep 12; taptext "পরে" 2 || true
tap 1015 200 2; taptext "Settings" 3 || { adb shell input swipe 800 1600 800 600 300; sleep 1; taptext "Settings" 3; }
taptext "Tabs" 3; shot app-settings-tabs
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1

# ---- ডার্ক থিম (debug বিল্ডে run-as দিয়ে পছন্দ বদল) ----
theme(){ adb shell am force-stop $APP
  adb exec-out run-as $APP cat shared_prefs/browser.xml > /tmp/p.xml
  python3 - "$1" <<'PY'
import re,sys
s=open('/tmp/p.xml').read()
s=re.sub(r'\s*<int name="theme"[^>]*/>','',s).replace('<map />','<map>\n</map>')
s=s.replace('</map>','    <int name="theme" value="%s" />\n</map>'%sys.argv[1])
open('/tmp/p.xml','w').write(s)
PY
  adb shell "run-as $APP sh -c 'cat > shared_prefs/browser.xml'" < /tmp/p.xml
  adb shell am start -n $APP/.MainActivity >/dev/null 2>&1; sleep 12; taptext "পরে" 2 || true; }
DISM=1
theme 2
shot appdark-01-home
tap 1015 200 3; shot appdark-02-menu; adb shell input keyevent KEYCODE_BACK; sleep 1
tap 903 198 3; shot appdark-03-tabs; adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell am start -a android.intent.action.VIEW -d https://example.com -n $APP/.MainActivity >/dev/null 2>&1; sleep 8
shot appdark-04-page
taptext "example.com" 3 || true; shot appdark-05-address
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
app_inner "History" appdark-page-history
app_inner "Bookmarks" appdark-page-bookmarks
app_inner "Downloads" appdark-page-downloads
app_inner "Settings" appdark-page-settings
app_inner "Find in page" appdark-page-find
theme 1
DISM=0

# ---- আসল Chrome ----
adb shell input keyevent KEYCODE_HOME; sleep 1
adb shell 'echo "_ --no-first-run --disable-fre --no-default-browser-check" > /data/local/tmp/chrome-command-line; chmod 755 /data/local/tmp/chrome-command-line' || true
adb shell pm clear com.android.chrome >/dev/null 2>&1
adb shell pm grant com.android.chrome android.permission.POST_NOTIFICATIONS || true
adb shell am start -n com.android.chrome/com.google.android.apps.chrome.Main > shots/chrome-start.txt 2>&1
sleep 12
taptext "no thanks" 2 || true
shot chrome-01-ntp
tap 1007 201 2; shot chrome-02-menu
adb shell input keyevent KEYCODE_BACK; sleep 1
tap 901 201 3; shot chrome-03-tabs
adb shell input keyevent KEYCODE_BACK; sleep 1
# মেনু থেকে ভেতরের পাতা খোলা (chrome:// ইন্টেন্ট কাজ করে না)
chrome_inner(){  # $1=মেনুর লেখা  $2=ফাইলের নাম
  adb shell am force-stop com.android.chrome; adb shell am start -n com.android.chrome/com.google.android.apps.chrome.Main >/dev/null 2>&1; sleep 8
  tap 1007 201 2
  taptext "$1" 4 || { adb shell input swipe 800 1400 800 500 300; sleep 1; taptext "$1" 4; } || { echo "menu item not found: $1" >> shots/notes.txt; adb shell input keyevent KEYCODE_BACK; return; }
  shot "$2"
  adb shell input swipe 540 1800 540 700 300; sleep 1; shot "$2-b"
  adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
}
chrome_inner "History" chrome-page-history
chrome_inner "Downloads" chrome-page-downloads
chrome_inner "Bookmarks" chrome-page-bookmarks
chrome_inner "Settings" chrome-page-settings
# Chrome-এ ওয়েবসাইট + মেনু
adb shell am start -a android.intent.action.VIEW -d https://example.com -n com.android.chrome/com.google.android.apps.chrome.Main >/dev/null 2>&1; sleep 10
shot chrome-04-page
tap 1007 201 2; shot chrome-05-pagemenu

# ---- Chrome বাংলা লোকেলে (আসল বাংলা লেখা পেতে) ----
adb shell cmd locale set-app-locales com.android.chrome --locales bn >> shots/notes.txt 2>&1 || true
adb shell am force-stop com.android.chrome; sleep 2
adb shell am start -n com.android.chrome/com.google.android.apps.chrome.Main >/dev/null 2>&1; sleep 10
shot chromebn-01-ntp
tap 1007 201 2; shot chromebn-02-menu
adb shell input keyevent KEYCODE_BACK; sleep 1
tap 901 201 3; shot chromebn-03-tabs
adb shell input keyevent KEYCODE_BACK; sleep 1

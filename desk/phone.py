"""Installs LCD Home on a running emulator or phone and walks through it. It finds buttons by their screen reader words.

python3 desk/phone.py LCD-Home-usb.apk folder-for-pictures
The call test needs an emulator. On a real phone it is skipped.
"""
import os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

APK, OUT = sys.argv[1], sys.argv[2]
P = 'com.prasannar.lcdhome'
bad = []
os.makedirs(OUT, exist_ok=True)


def adb(*a):
    r = subprocess.run(['adb', *a], capture_output=True, timeout=180)
    return (r.stdout + r.stderr).decode('utf-8', 'replace')


def sh(c):
    return adb('shell', c)


def nodes():
    """All (words, box) pairs on the screen."""
    for _ in range(5):
        sh('rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml')
        x = adb('exec-out', 'cat', '/sdcard/ui.xml')
        if '<hierarchy' in x:
            out = []
            for n in ET.fromstring(x[x.index('<hierarchy'):x.rindex('>') + 1]).iter('node'):
                w = n.get('content-desc') or n.get('text') or ''
                if w:
                    out.append((w, [int(v) for v in re.findall(r'-?\d+', n.get('bounds'))]))
            return out
        time.sleep(1)
    return []


def find(words, wait=8):
    end = time.time() + wait
    while True:
        hits = [n for n in nodes() if n[0].lower().startswith(words.lower())]
        if hits:
            return min(hits, key=lambda n: (n[1][2] - n[1][0]) * (n[1][3] - n[1][1]))
        if time.time() > end:
            return None


def shot(name):
    with open(os.path.join(OUT, name + '.png'), 'wb') as f:
        f.write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True, timeout=60).stdout)


def expect(words, what, wait=8):
    ok = find(words, wait) is not None
    print('ok    ' if ok else 'FAIL  ', what)
    if not ok:
        bad.append(what)
        print('      on screen:', [n[0] for n in nodes()][:40])
        shot('fail-%d' % len(bad))
    return ok


def tap(words):
    n = find(words)
    if n is None:
        bad.append('no button "%s"' % words)
        print('FAIL   no button', words)
        return
    l, t, r, b = n[1]
    sh('input tap %d %d' % ((l + r) // 2, (t + b) // 2))
    time.sleep(1.2)


def key(k):
    sh('input keyevent ' + k)
    time.sleep(1.2)


print(adb('install', '-r', '-g', APK).strip())
sh('logcat -c')
sh('cmd role add-role-holder android.app.role.HOME ' + P)
sh('cmd role add-role-holder android.app.role.DIALER ' + P)
sh('appops set %s GET_USAGE_STATS allow' % P)
sh('appops set %s WRITE_SETTINGS allow' % P)
sh('cmd notification allow_listener %s/%s.NoteService' % (P, P))
w, h = [int(v) for v in re.findall(r'(\d+)x(\d+)', sh('wm size'))[-1]]

key('HOME')
time.sleep(4)
expect('Settings', 'home opens', 20)
shot('01-home')
tap('Apps')
expect('Search', 'all apps')
shot('02-apps')
key('BACK')

tap('Settings')
for page in ['Look and feel', 'Lock screen', 'Apps, ', 'Widgets', 'Grid', 'App lock', 'Insights', 'Permissions']:
    tap(page)
    expect('Back', page.strip(', ') + ' page')
    shot('03-' + page.strip(', ').lower().replace(' ', '-'))
    key('BACK')

tap('Lock screen')
tap('Put it on')
expect('Take it off', 'lock picture is set', 25)
tap('Take it off')
expect('Put it on', 'lock picture is taken off', 25)
key('HOME')

tap('Phone')
expect('2, ABC', 'keypad')
for d in ['5, JKL', '2, ABC']:
    tap(d)
shot('04-keypad')
key('HOME')

sh("cmd notification post -t 'Bank' lcdtest 'Your OTP is 482913'")
time.sleep(2)
sh('input swipe %d %d %d %d 250' % (w // 2, h // 3, w // 2, h * 2 // 3))
time.sleep(1.5)
shot('05-notifications')
expect('Copy 482 913', 'a login code can be copied')
key('HOME')

if 'emulator' in adb('get-serialno'):
    adb('emu', 'gsm', 'call', '5550100')
    expect('Answer', 'incoming call screen', 20)
    shot('06-ringing')
    time.sleep(1)
    tap('Answer')
    expect('Mute', 'call is answered', 15)
    tap('Speaker')
    shot('07-call')
    tap('Hang up')
    time.sleep(4)
    expect('Settings', 'back on home after the call', 15)

waking = [l for l in sh('dumpsys alarm').splitlines() if P in l and 'WAKEUP' in l and 'RTC ' not in l]
print('ok     no alarm can wake the phone' if not waking else 'FAIL   waking alarms: ' + str(waking[:3]))
if waking:
    bad.append('an alarm can wake the phone')

log = sh('logcat -d -v brief')
mine = [l for l in log.splitlines() if 'LcdHome' in l and l.startswith('E') or 'FATAL EXCEPTION' in l or ('AndroidRuntime' in l and P in l)]
if mine:
    bad.append('errors in the log')
    lines = log.splitlines()
    crash = [i for i, l in enumerate(lines) if 'FATAL EXCEPTION' in l]
    print('\n'.join(lines[crash[0]:crash[0] + 60]) if crash else '\n'.join(mine[:60]))
print('all good' if not bad else 'FAILED: ' + '; '.join(bad))
sys.exit(1 if bad else 0)

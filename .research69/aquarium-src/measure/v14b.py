def snap(n): subprocess.run(f"adb exec-out screencap -p > /tmp/ctlout/out/aq14_{n}.png", shell=True)
def ui(): sh("uiautomator dump /sdcard/u.xml"); return sh("cat /sdcard/u.xml")
def find(rx, x=None):
    m = re.search(r'(?:text|content-desc)="(?:' + rx + r')"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x or ui())
    return None if not m else list(map(int, m.groups()))
def tap(rx):
    a = find(rx)
    if not a: return False
    sh(f"input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}"); return True
def scroll_to(rx, n=40):
    for _ in range(n):
        a = find(rx)
        if a and a[3] < 2050: return a
        sh("input swipe 540 2050 540 1150 250"); time.sleep(0.6)
    return None
sh(f"appops set {PKG} SYSTEM_ALERT_WINDOW allow; pm grant {PKG} android.permission.POST_NOTIFICATIONS"); clock("1200")
sh("logcat -c -b crash; logcat -c")
E = dict(season=5)
def openapp(kv, w=6): prefs({**BASE, **E, **kv}); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(w)
openapp({"running": False}, 5); print("fish tab:", tap("Fish")); time.sleep(1.5)
print("schools section:", scroll_to("Schools of tiny fish")); sh("input swipe 540 1900 540 1300 400"); time.sleep(1.5); snap("schools")
print("blue off:", tap("Blue, on")); time.sleep(1); print("red on:", tap("Red, off")); time.sleep(1.5); snap("schools2")
print("saved:", sh(f"cat /data/data/{PKG}/shared_prefs/aquarium69.xml | grep -o 'schoolColors.>[^<]*'"))
print("settings tab:", tap("Settings")); time.sleep(1.5); print("pixel style:", scroll_to("Real pixels")); snap("pixstyle"); print(tap("Real pixels")); time.sleep(3); snap("pixstyle2")
print("thanks:", scroll_to("Nagomi by Mayank Kadam", 45)); snap("thanks")
for n, kv in (("edge", dict(edgeRing=True, pixel=4, pixelMode=1)), ("half", dict(areaBottom=0.5, schools=3))):
    openapp(kv, 4); sh("input keyevent HOME"); time.sleep(12); snap(n)
openapp({"pixel": 4, "pixelMode": 1, "species2": "cory,pleco,guppy,puffer,ray", "count": 14}, 4); sh("input keyevent HOME"); time.sleep(8); snap("dots")
for q in range(4):
    sh("am force-stop %s" % PKG); time.sleep(2); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(3)
print("crashes:", sh("logcat -d -b crash | grep -A14 gor69 | tail -24"))
print("errors:", sh("logcat -d *:E | grep -i 'gor69\\|aquarium' | tail -8"))

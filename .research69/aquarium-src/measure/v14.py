def snap(n): subprocess.run(f"adb exec-out screencap -p > /tmp/ctlout/out/aq14_{n}.png", shell=True)
def ui(): sh("uiautomator dump /sdcard/u.xml"); return sh("cat /sdcard/u.xml")
def find(rx, x=None):
    m = re.search(r'(?:text|content-desc)="(?:' + rx + r')"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x or ui())
    return None if not m else list(map(int, m.groups()))
def tap(rx):
    a = find(rx)
    if not a: return False
    sh(f"input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}"); return True
def scroll_to(rx, n=14):
    for _ in range(n):
        a = find(rx)
        if a and a[3] < 2050: return a
        sh("input swipe 540 1900 540 1250 350"); time.sleep(1.2)
    return None
sh(f"appops set {PKG} SYSTEM_ALERT_WINDOW allow; pm grant {PKG} android.permission.POST_NOTIFICATIONS"); clock("1200")
sh("logcat -c -b crash; logcat -c")
E = dict(season=5)
run("a old: no schools, no new things", {**E, "schools": 0, "rippleBend": False, "motLively": False, "kiss": False})
run("b no schools, rest new", {**E, "schools": 0})
run("c default v14 (2x16)", E); snap("home_smooth")
run("d 4 schools of 30", {**E, "schools": 4, "schoolSize": 30})
run("e real pixels 4, default", {**E, "pixel": 4, "pixelMode": 1}); snap("home_pixel")
run("f real pixels 4, no schools", {**E, "pixel": 4, "pixelMode": 1, "schools": 0})
run("g pixel filter 4", {**E, "pixel": 4, "pixelMode": 0}); snap("home_filter")
run("h real pixels 3", {**E, "pixel": 3, "pixelMode": 1}); snap("home_pixel3")
run("i side view", {**E, "viewMode": 1}); snap("home_side")
clock("2230"); run("j real pixels at night", {**E, "pixel": 4, "pixelMode": 1, "visitors": True}); snap("home_night"); clock("1200")
def openapp(kv, w=6): prefs({**BASE, **E, **kv}); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(w)
openapp({"pixel": 4, "pixelMode": 1, "touchStyle": 2, "previewFrac": 0.5}); snap("app")
sh("input tap 540 500"); time.sleep(0.5); snap("tap1"); time.sleep(1); snap("tap2"); time.sleep(1.2); snap("tap3")
openapp({}, 5); print("fish tab:", tap("Fish")); time.sleep(1.5)
print("schools section:", scroll_to("Schools of tiny fish")); sh("input swipe 540 1900 540 1300 400"); time.sleep(1.5); snap("schools")
print("blue off:", tap("Blue, on")); time.sleep(1); print("red on:", tap("Red, off")); time.sleep(1.5); snap("schools2")
print("saved:", sh(f"cat /data/data/{PKG}/shared_prefs/aquarium69.xml | grep -o 'schoolColors.>[^<]*'"))
print("settings tab:", tap("Settings")); time.sleep(1.5); print("pixel style:", scroll_to("Real pixels")); snap("pixstyle"); print(tap("Real pixels")); time.sleep(3); snap("pixstyle2")
print("thanks:", scroll_to("Nagomi by Mayank Kadam", 26)); snap("thanks")
for n, kv in (("edge", dict(edgeRing=True, pixel=4, pixelMode=1)), ("half", dict(areaBottom=0.5, schools=3))):
    openapp(kv, 4); sh("input keyevent HOME"); time.sleep(12); snap(n)
print("crashes:", sh("logcat -d -b crash | grep -A14 gor69 | tail -24"))
print("errors:", sh("logcat -d *:E | grep -i 'gor69\\|aquarium' | tail -8"))

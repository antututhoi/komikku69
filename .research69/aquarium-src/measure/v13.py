def snap(n): subprocess.run(f"adb exec-out screencap -p > /tmp/ctlout/out/aq13_{n}.png", shell=True)
def note(): return " | ".join(re.findall(r"android\.(?:title|text)=String \(([^)]*)\)", sh(f"dumpsys notification --noredact | grep -A60 'pkg={PKG}' | grep -E 'android.(title|text)='"))[:2])
def acts(): return re.findall(r'\[\d+\] "([^"]*)"', sh(f"dumpsys notification --noredact | grep -A90 'pkg={PKG}' | grep -E '\\[[0-9]\\] \"'"))[:3]
def tap(rx):
    sh("uiautomator dump /sdcard/u.xml"); x = sh("cat /sdcard/u.xml")
    m = re.search(r'(?:text|content-desc)="(?:' + rx + r')"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
    if not m: return False
    a = list(map(int, m.groups())); sh(f"input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}"); return True
sh(f"appops set {PKG} SYSTEM_ALERT_WINDOW allow; pm grant {PKG} android.permission.POST_NOTIFICATIONS"); clock("1200")
L = dict(fishFx=False, shadowOn=False, rays=0, glints=False, bubbles=0, count=8, season=5)
A = f"{PKG}/{PKG}.AquaAccessibilityService"
def openapp(kv, w=6): prefs({**BASE, **L, **kv}); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(w)
for full in (0, 1):
    print("=== full visibility" if full else "=== normal mode")
    if full: sh(f"settings put secure enabled_accessibility_services {A}; settings put secure accessibility_enabled 1")
    openapp({"fullMode": bool(full), "opacity": 1.0 if full else 0.8}); snap(f"app{full}")
    print("swimming:", note(), acts()); sh("input keyevent HOME"); time.sleep(3)
    sh("cmd statusbar expand-notifications"); time.sleep(3); print("tap Pause:", tap("Pause|PAUSE")); time.sleep(3); print("after pause:", note(), acts()); snap(f"paused{full}")
    a = frames(); time.sleep(4); print("frames while paused:", frames() - a)
    print("tap Resume:", tap("Resume|RESUME")); time.sleep(3); print("after resume:", note(), acts()); sh("cmd statusbar collapse"); time.sleep(2)
    a = frames(); time.sleep(4); print("frames after resume:", frames() - a)
sh("settings delete secure enabled_accessibility_services; settings put secure accessibility_enabled 0")
print("=== stop / start keeps the pond"); openapp({}); snap("s1"); print(tap("Stop aquarium")); time.sleep(2); snap("s2"); print(tap("Start aquarium")); time.sleep(2); snap("s3")
for n, kv in (("side", dict(viewMode=1)), ("edge", dict(edgeRing=True)), ("half", dict(areaBottom=0.5)), ("pixel", dict(pixel=4, pixelMode=1)), ("fx", dict(fishFx=True, shadowOn=True, rays=4, glints=True)), ("eye", dict(hideInApp=True))):
    openapp(kv); snap(n)
sh("input tap 540 420"); time.sleep(1); snap("feed")
a = frames(); time.sleep(5); print("frames in app:", frames() - a)
print("crashes:", sh("logcat -d -b crash | grep -A14 gor69 | tail -24"))

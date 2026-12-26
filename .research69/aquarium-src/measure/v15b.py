def snap(n): subprocess.run(f"adb exec-out screencap -p > /tmp/ctlout/out/aq15_{n}.png", shell=True)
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
def saved(k): return sh(f"grep -o '\"{k}\"[^/]*' /data/data/{PKG}/shared_prefs/aquarium69.xml").strip()
def openapp(kv, w=6): prefs({**BASE, **E, **kv}); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(w)

def players(): return re.findall("state:(\\w+)", sh(f"dumpsys audio | grep -i 'u/pid' | grep $(stat -c %u /data/data/{PKG})"))
openapp({"running": False, "sound": True}, 5)
print("in app, every 3 s for 60 s:", [(players(), time.sleep(3))[0] for _ in range(20)])
print("search", tap("Search settings")); time.sleep(2); sh("input text rain"); time.sleep(2); snap("search2"); sh("input keyevent BACK; input keyevent BACK"); time.sleep(1)
openapp({"running": False, "weather": 5, "wind": 9}, 5); tap("Water & touch"); time.sleep(1.5); print("weather group", scroll_to("Reset Weather")); print(tap("Reset Weather")); time.sleep(3); print("left:", saved("weather"), saved("wind"))
openapp({"weather": 5}, 4); sh("input keyevent HOME"); time.sleep(8); snap("rain2")
sh(f"settings put secure sysui_qs_tiles 'custom({PKG}/.ScatterTileService),internet,bt'"); time.sleep(3); sh("cmd statusbar expand-settings"); time.sleep(3); snap("qs"); print("tile tap", tap("Scatter the fish.*")); time.sleep(1); print("ping", saved("scatterPing")); sh("cmd statusbar collapse"); time.sleep(0.3); snap("scatter2")
prefs({**BASE, **E, "running": False, "pixel": 4, "pixelMode": 1, "weather": 5})
sh(f"am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT {PKG}/.AquaWallpaper"); time.sleep(12); tap("Set wallpaper"); time.sleep(2); tap("Home screen"); time.sleep(3); sh("input keyevent HOME"); time.sleep(7); snap("wall2")
print("crashes:", sh("logcat -d -b crash | grep -A14 gor69 | tail -30"))

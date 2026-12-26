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


C=f"{PKG}/.ScatterTileService"
openapp({"weather": 5}, 4); sh("input keyevent HOME"); time.sleep(5)
for q in (f"cmd statusbar click-tile {C}", "cmd statusbar expand-settings"):
    print(q, sh(q)); time.sleep(3); print("ping", saved("scatterPing"))
x=ui(); a=find("Scatter the fish.*", x); print(a); print(re.findall(r'<node[^>]*Scatter the fish[^>]*>', x)[:3])
sh(f"input tap {a[0]+60} {(a[1]+a[3])//2}"); time.sleep(2); print("ping after tap", saved("scatterPing"))
print(sh("dumpsys statusbar | grep -i -A3 scatter | head -20")); print(sh("logcat -d | grep -i 'ScatterTile\\|TileService' | tail -12"))
sh("cmd statusbar collapse"); openapp({"running": False, "weather": 5, "wind": 9}, 5); print(tap("Water &amp; touch")); time.sleep(1.5); print("group", scroll_to("Reset Weather", 25)); print(tap("Reset Weather")); time.sleep(3); print("left:", saved("weather"), saved("wind"))
print("crashes:", sh("logcat -d -b crash | grep -A14 gor69 | tail -30"))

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
N = dict(butterflies=0, bird=False, wind=0, deepWobble=False, foodThief=False)
run("a like v14", {**E, **N}); 
run("b default v16", E); snap("home")
run("c rain", {**E, "weather": 5}); snap("home_rain")
run("d storm + light lines 5", {**E, "weather": 6, "waterLight": 5}); snap("home_storm")
run("e real pixels rain", {**E, "pixel": 4, "pixelMode": 1, "weather": 5}); snap("home_pixrain")
run("f side smooth", {**E, "viewMode": 1})
run("g side real pixels", {**E, "viewMode": 1, "pixel": 4, "pixelMode": 1}); snap("home_sidepix")
run("h side pixels rain", {**E, "viewMode": 1, "pixel": 4, "pixelMode": 1, "weather": 5, "waterLevel": 20}); snap("home_siderain")
def saved(k): return sh(f"grep -o '\"{k}\"[^/]*' /data/data/{PKG}/shared_prefs/aquarium69.xml").strip()
def openapp(kv, w=6): prefs({**BASE, **E, **kv}); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(w)
openapp({"running": False}, 6); snap("app")
print("search btn", tap("Search settings")); time.sleep(2); sh("input text rain"); time.sleep(2); snap("search")
print("hit", tap("How much rain")); time.sleep(2.5); snap("found")
print("reset weather", tap("Reset Weather")); time.sleep(2)
print("scatter", tap("Scatter the fish")); time.sleep(0.3); snap("scatter")
def players(): return sh(f"dumpsys audio | grep -i 'u/pid' | grep $(stat -c %u /data/data/{PKG}) | cut -c1-190 | tail -3")
print("sound", tap("Water sound on or off")); time.sleep(4); print(saved("sound"), "|", players()); snap("sound")
sh("input keyevent HOME"); time.sleep(5); print("after leaving the app (not running):", players())
sh(f"am start -n {PKG}/.MainActivity"); time.sleep(3); tap("Water sound on or off"); time.sleep(4); print("off:", players())
tap("Fish"); time.sleep(1.5); print("type section", scroll_to("Colors of one type")); sh("input swipe 540 1900 540 1200 500"); time.sleep(2); snap("type1")
print("body", tap("Body")); time.sleep(2); snap("type2")
b = find("OK|Save|Use"); print("ok btn", b); sh("input tap 540 2320" if not b else f"input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}"); time.sleep(2); snap("type3"); print(saved("typeColors"))
print("undo", tap("Undo the last change")); time.sleep(3); print("after undo:", saved("typeColors")); snap("undo")
openapp({"running": False, "count": 40, "palette": "Ocean"}, 6); tap("Fish"); time.sleep(1.5); print("reset fish", tap("Reset Fish")); time.sleep(3); print("count", saved("count"), "palette", saved("palette"))
print("undo", tap("Undo the last change")); time.sleep(3); print("count back", saved("count"))
# running overlay + sound + rain, then pause / screen off
openapp({"sound": True, "weather": 5}, 6); sh("input keyevent HOME"); time.sleep(6); print("overlay sound + rain:", players()); snap("overlay")
sh("input keyevent POWER"); time.sleep(5); print("screen off:", players()); sh("input keyevent WAKEUP; wm dismiss-keyguard"); time.sleep(5); print("screen on:", players())
# wallpaper
for n, kv in (("w1", {}), ("w2", {"pixel": 4, "pixelMode": 1, "weather": 5}), ("w3", {"viewMode": 1, "weather": 3})):
    prefs({**BASE, **E, "running": False, **kv})
    sh(f"am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT {PKG}/.AquaWallpaper"); time.sleep(9); snap("wall_" + n)
    if n == "w1": print(tap("Set wallpaper|SET WALLPAPER|Set on.*")); time.sleep(2); print(tap("Home screen|HOME SCREEN|Home and lock screens")); time.sleep(3)
    sh("input keyevent HOME"); time.sleep(5); snap("wallhome_" + n)
sh(f"cmd statusbar add-tile {PKG}/.ScatterTileService"); time.sleep(1); print("tiles:", sh("settings get secure sysui_qs_tiles")[-160:])
openapp({}, 4); sh("input keyevent HOME"); time.sleep(3); sh(f"cmd statusbar click-tile {PKG}/.ScatterTileService"); time.sleep(1); snap("tile")
print("crashes:", sh("logcat -d -b crash | grep -A14 gor69 | tail -30"))
print("errors:", sh("logcat -d *:E | grep -i 'gor69\\|aquarium' | tail -8"))

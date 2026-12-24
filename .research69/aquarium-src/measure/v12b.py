sh(f"appops set {PKG} SYSTEM_ALERT_WINDOW allow"); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(6); sh(f"cmd package compile -m speed -f {PKG}", t=200)
srv = subprocess.Popen([sys.executable, "-m", "http.server", "8765", "--bind", "127.0.0.1"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL); adb("reverse", "tcp:8765", "tcp:8765")
sh("echo 'chrome --disable-fre --no-default-browser-check --no-first-run' > /data/local/tmp/chrome-command-line; chmod 644 /data/local/tmp/chrome-command-line; settings put global debug_app com.android.chrome")
def vis():
    o = sh("dumpsys window | grep -E 'mCurrentFocus|mTopFullscreenOpaqueWindowState|mStatusBar=|type=statusBars.*visible=(true|false)'")
    m = re.findall(r"type=statusBars[^\n]*?visible=(true|false)", o); f = re.search(r"mCurrentFocus=\S+ \S+ ([^}\n]*)", o)
    return f"status bar visible={m[:3]} focus={f.group(1) if f else '?'}"
def busy(name, secs=12): run(name, {}, secs=secs, fresh=False)
def tap(rx):
    sh("uiautomator dump /sdcard/u.xml"); x = sh("cat /sdcard/u.xml")
    m = re.search(r'(?:text|content-desc)="[^"]*(?:' + rx + r')[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
    if not m: return False
    a = list(map(int, m.groups())); sh(f"input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}"); return True
prefs({**BASE, "fishFx": False, "shadowOn": False, "rays": 0, "smartFps": False, "fullMode": True, "opacity": 1.0}); A = f"{PKG}/{PKG}.AquaAccessibilityService"; sh(f"settings put secure enabled_accessibility_services {A}; settings put secure accessibility_enabled 1"); time.sleep(3); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(5); sh("input keyevent HOME"); time.sleep(4)
print("full mode windows:", sh("dumpsys window windows | grep -E '69-Aquarium' | head -3").strip()[:300]); print("full mode type:", sh("dumpsys window windows | grep -A4 '69-Aquarium}' | grep -o 'ty=[A-Z_]*' | sort | uniq -c").split())
print(vis()); busy("home screen")
print(sh("am start -n com.android.chrome/com.google.android.apps.chrome.Main -a android.intent.action.VIEW -d http://localhost:8765/fs.html").strip()[:200]); time.sleep(14)
for rx in ("Use without an account", "Accept", "No thanks", "Got it", "Allow"): 
    if tap(rx): print("tapped", rx); time.sleep(4)
adb("exec-out", "true"); subprocess.run("adb exec-out screencap -p > /tmp/ctlout/out/aq12_ff0.png", shell=True)
print("before:", vis()); busy("chrome, normal page")
print("go full:", tap("GO FULL") or bool(sh("input tap 540 700") or True)); time.sleep(3)
subprocess.run("true")
for rx in ("Got it", "GOT IT"):
    if tap(rx): print("tapped", rx)
time.sleep(3)
subprocess.run("adb exec-out screencap -p > /tmp/ctlout/out/aq12_ff1.png", shell=True)
print("after:", vis()); busy("chrome, FULL screen")
sh("input keyevent HOME"); time.sleep(5); print(vis()); busy("home again")

sh("input keyevent KEYCODE_BACK"); srv.terminate()

print("---- lock screen in full mode")
print(sh("locksettings set-pin 1234").strip()); sh("input keyevent SLEEP"); time.sleep(5); busy("full mode, screen off")
sh("input keyevent WAKEUP"); time.sleep(4); time.sleep(3); print(vis()); busy("full mode, lock screen"); subprocess.run("adb exec-out screencap -p > /tmp/ctlout/out/aq12_ff2.png", shell=True)
sh("wm dismiss-keyguard"); time.sleep(2); sh("input text 1234; input keyevent ENTER"); time.sleep(3); print(sh("locksettings clear --old 1234").strip())

sh("settings delete secure enabled_accessibility_services; settings put secure accessibility_enabled 0")
print("---- normal mode with PIN"); prefs({**BASE, "fishFx": False, "shadowOn": False, "rays": 0, "smartFps": False}); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(5); sh("input keyevent HOME"); time.sleep(4); busy("normal, home")
print(sh("locksettings set-pin 1234").strip())
for n in range(2):
    sh("input keyevent SLEEP"); time.sleep(8); busy("normal, screen off", 6); sh("input keyevent WAKEUP"); time.sleep(4)
    print(sh("dumpsys window policy | grep -m2 -i showing").split()); busy("normal, lock screen")
    sh("wm dismiss-keyguard"); time.sleep(2); sh("input text 1234; input keyevent ENTER"); time.sleep(4); print(sh("dumpsys window policy | grep -m2 -i showing").split()); busy("normal, unlocked")
print(sh("locksettings clear --old 1234").strip())
print("---- normal mode full screen again"); srv = subprocess.Popen([sys.executable, "-m", "http.server", "8766", "--bind", "127.0.0.1"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL); adb("reverse", "tcp:8766", "tcp:8766")
sh("am start -n com.android.chrome/com.google.android.apps.chrome.Main -a android.intent.action.VIEW -d http://localhost:8766/fs.html"); time.sleep(10); sh("input tap 540 700"); time.sleep(6); print(vis()); busy("normal, FULL screen"); sh("input keyevent HOME"); time.sleep(4); busy("home again")
print("crashes:", sh("logcat -d -b crash | grep -A12 gor69 | tail -20"))

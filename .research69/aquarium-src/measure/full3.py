adb("push", "fs.html", "/sdcard/Download/fs.html")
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
prefs({**BASE, "fishFx": False, "shadowOn": False, "rays": 0}); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(5); sh("input keyevent HOME"); time.sleep(4)
print(vis()); busy("home screen")
print(sh("am start -n com.android.chrome/com.google.android.apps.chrome.Main -a android.intent.action.VIEW -d file:///sdcard/Download/fs.html").strip()[:200]); time.sleep(14)
for rx in ("Use without an account", "Accept", "No thanks", "Got it", "Allow"): 
    if tap(rx): print("tapped", rx); time.sleep(4)
adb("exec-out", "true"); subprocess.run("adb exec-out screencap -p > /tmp/ctlout/out/aq_fs0.png", shell=True)
print("before:", vis()); busy("chrome, normal page")
print("go full:", tap("GO FULL")); time.sleep(6)
subprocess.run("adb exec-out screencap -p > /tmp/ctlout/out/aq_fs1.png", shell=True)
print("after:", vis()); busy("chrome, FULL screen")
sh("input keyevent HOME"); time.sleep(5); print(vis()); busy("home again")

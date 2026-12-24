def st():
    return " ".join(sh("settings get global low_power; cmd power get-mode 2>/dev/null; dumpsys power | grep -E 'mBatterySaverEnabled|isPowerSaveMode|mLowPowerModeEnabled|Battery saver is' | head -4").split())
print("crashes:", sh("logcat -d -b crash | grep -v '^--' | tail -25"))
print("saver:", st())
print("log:", sh("logcat -d | grep -i -E 'aquarium' | grep -i -E 'start|died|kill|exception|denied|not allowed|ANR|crash' | tail -25"))
def drawn(s=6):
    a = frames(); time.sleep(s); return frames() - a
S = dict(viewMode=1)
NOFX = dict(fishFx=False, shadowOn=False, rays=0, glints=False, tankTint=0, season=5)
for i in range(6):
    kv = [{**S, "fishLink": False, "fishTint": 3, "fishBlur": 0}, {**S, **NOFX, "shadowOn": True}, S][i % 3]
    prefs({**BASE, **kv}); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(5)
    a = drawn(5); sh("input keyevent HOME"); time.sleep(6); b = drawn(6)
    svc = sh(f"dumpsys activity services {PKG} | grep -E 'ServiceRecord|isForeground|startRequested' | head -3").split()
    w = sh("dumpsys window windows | grep -c '69-Aquarium}'").strip()
    print(f"start {i}: in app {a} frames, home {b} frames | windows {w} | pid {sh('pidof '+PKG).strip()} | saver {sh('settings get global low_power').strip()} | {' '.join(svc)[:140]}", flush=True)

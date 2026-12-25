src = open("v13.py").read(); exec(src[:src.index("for full in (0, 1):")])
PA = f"am broadcast -n {PKG}/.NotifReceiver -a com.gor69.aquarium.PAUSE"
for full in (0, 1):
    print("=== full visibility" if full else "=== normal mode")
    openapp({"fullMode": bool(full), "opacity": 1.0 if full else 0.8}, 4)
    if full: sh(f"settings put secure enabled_accessibility_services {A}; settings put secure accessibility_enabled 1"); time.sleep(5)
    sh("input keyevent HOME"); time.sleep(3); a = frames(); time.sleep(4); print("swimming:", note(), acts(), "frames", frames() - a)
    sh(PA); time.sleep(3); a = frames(); time.sleep(4); print("paused:", note(), acts(), "frames", frames() - a)
    sh("cmd statusbar expand-notifications"); time.sleep(3)
    sh("uiautomator dump /sdcard/u.xml"); x = sh("cat /sdcard/u.xml"); m = re.search(r'text="69-Aquarium[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
    if m:
        y = int(m.group(2)); sh(f"input swipe 500 {y} 500 {y+500} 400"); time.sleep(2)
    snap(f"shade{full}"); print("tap Resume in the notification:", tap("Resume|RESUME")); time.sleep(3)
    print("resumed:", note(), acts()); snap(f"shadeb{full}"); sh("cmd statusbar collapse"); time.sleep(2); a = frames(); time.sleep(4); print("frames", frames() - a)
sh("settings delete secure enabled_accessibility_services; settings put secure accessibility_enabled 0")
print("=== side view"); openapp(dict(viewMode=1), 5)
for i in range(4): snap(f"side{i}"); time.sleep(4)
sh("input keyevent HOME"); time.sleep(3); snap("sidehome")
print("crashes:", sh("logcat -d -b crash | grep -A14 gor69 | tail -24"))

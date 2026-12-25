src = open("v13b.py").read(); exec(src[:src.index("for full in (0, 1):")])
openapp({"fullMode": True, "opacity": 1.0}, 4); sh(f"settings put secure enabled_accessibility_services {A}; settings put secure accessibility_enabled 1"); time.sleep(5); sh("input keyevent HOME"); time.sleep(3)
for i in range(4): sh(PA); time.sleep(3); a = frames(); time.sleep(3); print(note(), acts(), "frames", frames() - a)
print("crashes:", sh("logcat -d -b crash | grep -A14 gor69 | tail -24"))

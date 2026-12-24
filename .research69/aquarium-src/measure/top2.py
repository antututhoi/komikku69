clock("1200")
NOFX = dict(fishFx=False, shadowOn=False, rays=0, glints=False, season=5)
BARE = {**NOFX, "plantCount": 0, "decorCount": 0}
run("1 default", {})
run("2 fish look: color only", dict(fishLink=False, fishTint=3, fishBlur=0))
run("3 fish look: blur only", dict(fishLink=False, fishTint=0, fishBlur=1))
run("4 linked, floor blur 0", dict(floorBlur=0))
run("5 sharp shadow", dict(shadowBlur=0.0))
run("6 bare 12 fish detailed", BARE)
run("7 bare 12 fish minimal", {**BARE, "style": 1})
run("8 bare + plants detailed", {**BARE, "plantCount": 8})
run("9 bare + plants minimal", {**BARE, "plantCount": 8, "style": 1})
run("10 bare + floor", {**BARE, "decorCount": 6})
run("11 no fx + both shadows", {**NOFX, "shadowOn": True})
run("12 no fx + fish shadow only", {**NOFX, "shadowOn": True, "plantShade": False})
run("13 only fish look off", dict(fishFx=False))
run("14 fish look+plant shade off", dict(fishFx=False, plantShade=False))
q = qemu(); names = {}
for t in os.listdir(f"/proc/{q}/task"):
    s = open(f"/proc/{q}/task/{t}/stat").read(); n = s[s.index("(") + 1:s.rindex(")")]; f = s[s.rindex(")") + 2:].split()
    names[n] = names.get(n, 0) + (int(f[11]) + int(f[12])) / HZ
print("emulator threads:", ", ".join(f"{k} {v:.0f}s" for k, v in sorted(names.items(), key=lambda x: -x[1])[:14]))

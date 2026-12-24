
clock("1200")
NOFX = dict(fishFx=False, shadowOn=False, rays=0, glints=False, season=5)
for nm, kv in [("default", {}), ("fish look off", dict(fishFx=False)), ("fish look: color only", dict(fishLink=False, fishTint=3, fishBlur=0)), ("no shadow", dict(shadowOn=False)),
    ("fish look + plant shade off", dict(fishFx=False, plantShade=False)), ("no fx", NOFX), ("no fx minimal", {**NOFX, "style": 1}), ("minimal", dict(style=1)), ("1 fish", dict(count=1)), ("30 fish", dict(count=30))]:
    run(nm, kv)
clock("2300"); run("night default", {}); run("night, day colors off", dict(dayCycle=False)); clock("1200")
S = dict(viewMode=1)
for nm, kv in [("side default", S), ("side color only", {**S, "fishLink": False, "fishTint": 3, "fishBlur": 0}), ("side no fx + shadow", {**S, **NOFX, "tankTint": 0, "shadowOn": True}), ("side no fx", {**S, **NOFX, "tankTint": 0})]:
    run(nm, kv)

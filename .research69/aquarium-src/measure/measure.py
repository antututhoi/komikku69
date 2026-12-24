#!/usr/bin/env python3
"""Measures what one frame of 69-Aquarium costs on the virtual phone, per setting.
CPU  = time of the app's own threads inside the phone (root), per frame
GPU  = host time of the emulator's graphics threads (software GPU = work it does), per frame
Only for comparing settings with each other, not real battery numbers."""
import subprocess, time, re, sys, os, json
PKG = "com.gor69.aquarium"
def adb(*a, t=90):
    try: return subprocess.run(["adb", *a], capture_output=True, text=True, timeout=t, stdin=subprocess.DEVNULL).stdout
    except Exception as e: return "ERR " + str(e)
def sh(c, t=90): return adb("shell", c, t=t)

def prefs(kv):
    x = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map>"
    for k, v in kv.items():
        if isinstance(v, bool): x += f"<boolean name='{k}' value='{str(v).lower()}' />"
        elif isinstance(v, int) and k.endswith("Seed"): x += f"<long name='{k}' value='{v}' />"
        elif isinstance(v, int): x += f"<int name='{k}' value='{v}' />"
        elif isinstance(v, float): x += f"<float name='{k}' value='{v}' />"
        else: x += f"<string name='{k}'>{v}</string>"
    x += "</map>"
    open("/tmp/p.xml", "w").write(x)
    adb("push", "/tmp/p.xml", "/data/local/tmp/p.xml")
    d = f"/data/data/{PKG}/shared_prefs"
    sh(f"am force-stop {PKG}"); time.sleep(2)
    sh(f"mkdir -p {d}; cp /data/local/tmp/p.xml {d}/aquarium69.xml; chown $(stat -c %u:%g /data/data/{PKG}) {d} {d}/aquarium69.xml; chmod 771 {d}; chmod 660 {d}/aquarium69.xml; restorecon -R {d}")

BASE = dict(running=True, popSeed=5, fishSeed=5, plantSeed=5, floorSeed=5, growth=0, visitors=False, rareVisitor=False, koiJump=False)

def qemu():
    o = subprocess.run("pgrep -f 'qemu-system-x86_64' | head -1", shell=True, capture_output=True, text=True).stdout.split()
    return o[0] if o else None
HZ = os.sysconf("SC_CLK_TCK")
def host():
    """(graphics threads, phone cpu threads) seconds"""
    q = qemu(); g = c = 0.0
    if not q: return 0, 0
    for t in os.listdir(f"/proc/{q}/task"):
        try:
            s = open(f"/proc/{q}/task/{t}/stat").read(); n = s[s.index("(") + 1:s.rindex(")")]; f = s[s.rindex(")") + 2:].split()
            v = (int(f[11]) + int(f[12])) / HZ
        except Exception: continue
        if n.startswith("qemu"): c += v
        else: g += v
    return g, c
def guest():
    """seconds per thread name of the app, plus surfaceflinger"""
    o = sh(f"P=$(pidof {PKG}); S=$(pidof surfaceflinger); for f in /proc/$P/task/*/stat; do cat $f; done; echo ===; for f in /proc/$S/task/*/stat; do cat $f; done")
    r = {}; sf = 0.0; part = 0
    for l in o.splitlines():
        if l.startswith("==="): part = 1; continue
        if "(" not in l: continue
        n = l[l.index("(") + 1:l.rindex(")")]; f = l[l.rindex(")") + 2:].split()
        v = (int(f[11]) + int(f[12])) / 100.0
        if part: sf += v
        else: r[n] = r.get(n, 0) + v
    r["_sf"] = sf
    return r
def frames():
    o = sh(f"dumpsys gfxinfo {PKG}")
    m = re.search(r"Total frames rendered: (\d+)", o)
    return int(m.group(1)) if m else 0

def run(name, kv, secs=14, home=True, fresh=True):
    if fresh:
        prefs({**BASE, **kv}); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(5)
        if home: sh("input keyevent HOME")
        time.sleep(7)
    f0 = frames(); g0 = guest(); h0 = host(); t0 = time.time()
    time.sleep(secs)
    f1 = frames(); g1 = guest(); h1 = host(); dt = time.time() - t0
    n = max(1, f1 - f0)
    main = "or69.aquarium"
    th = {k: g1.get(k, 0) - g0.get(k, 0) for k in g1}
    ui = sum(v for k, v in th.items() if k in (main, PKG, PKG[-15:]))
    rt = th.get("RenderThread", 0); sf = th.get("_sf", 0)
    other = sum(v for k, v in th.items() if k not in (main, PKG, PKG[-15:], "RenderThread", "_sf"))
    print(f"{name:34s} frames {f1-f0:4d} fps {(f1-f0)/dt:5.1f} | per frame ms: ui {ui/n*1000:6.1f} render {rt/n*1000:6.1f} other {other/n*1000:5.1f} sf {sf/n*1000:5.1f} GPU {(h1[0]-h0[0])/n*1000:7.1f} | per sec: app {(ui+rt+other)/dt*1000:6.0f} GPU {(h1[0]-h0[0])/dt*1000:6.0f} phonecpu {(h1[1]-h0[1])/dt*1000:6.0f}", flush=True)
    return th

def clock(hhmm):
    sh("settings put global auto_time 0"); sh(f"date 0626{hhmm}2026.00"); sh("am broadcast -a android.intent.action.TIME_SET")

if __name__ == "__main__":
    print(adb("root").strip(), adb("wait-for-device").strip(), sh("id").strip()[:30]); time.sleep(2)
    print("host cpus", os.cpu_count(), "| dumpable:", sh(f"dumpsys package {PKG} | grep -m1 -o 'flags=\\[[^]]*\\]'").strip())
    exec(open(sys.argv[1]).read())

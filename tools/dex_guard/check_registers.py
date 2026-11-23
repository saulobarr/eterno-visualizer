#!/usr/bin/env python3
"""Fail when any method in the APK needs more than 255 dex registers.

22/11 the Redmi rejected VisualizerEditor with a VerifyError ("register v5 has
type Composer but expected Integer"): at 262 registers D8 mixed up two
registers. Large Compose functions must stay at or below 255.
usage: check_registers.py <app.apk> [limit]
"""
import glob, os, re, subprocess, sys, tempfile, zipfile

apk = sys.argv[1]
limit = int(sys.argv[2]) if len(sys.argv) > 2 else 255
sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or "/opt/android-sdk"
dexdumps = sorted(glob.glob(os.path.join(sdk, "build-tools", "*", "dexdump")))
if not dexdumps:
    sys.exit("dexdump not found under %s/build-tools" % sdk)
pattern = re.compile(r"name\s+: '([^']+)'\n\s+type\s+: '([^']*)'\n\s+access[^\n]*\n\s+code\s+-\n\s+registers\s+: (\d+)")
worst = []
with tempfile.TemporaryDirectory() as tmp, zipfile.ZipFile(apk) as z:
    for name in z.namelist():
        if not re.fullmatch(r"classes\d*\.dex", name):
            continue
        path = z.extract(name, tmp)
        out = subprocess.run([dexdumps[-1], "-d", path], capture_output=True).stdout.decode("latin-1")
        cls = None
        for line in out.splitlines():
            if "Class descriptor" in line:
                cls = line.split("'")[1]
        for m in pattern.finditer(out):
            worst.append((int(m.group(3)), m.group(1), m.group(2)[:60]))
worst.sort(reverse=True)
print("Most registers:", ", ".join("%s=%d" % (n, r) for r, n, _ in worst[:5]))
over = [w for w in worst if w[0] > limit]
if over:
    for r, n, t in over:
        print("ERROR: %s %s uses %d registers (limit %d): split it into smaller functions" % (n, t, r, limit))
    sys.exit(1)

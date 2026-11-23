#!/usr/bin/env python3
"""Compile and link every Avee effect shader pair in assets/avee_dummy_effects.json
as GLSL ES 1.00 (the GLES 3 context runs them unchanged). Fails CI on any error.
usage: check_avee_effects.py <avee_dummy_effects.json>"""
import json, os, subprocess, sys, tempfile

reg = json.load(open(sys.argv[1], encoding="utf-8"))
failed = 0
with tempfile.TemporaryDirectory() as tmp:
    for name, effect in reg.items():
        safe = "".join(c if c.isalnum() else "_" for c in name)
        vert = os.path.join(tmp, safe + ".vert"); frag = os.path.join(tmp, safe + ".frag")
        open(vert, "w").write("#version 100\n" + effect["vert"])
        open(frag, "w").write("#version 100\n" + effect["frag"])
        r = subprocess.run(["glslangValidator", "-l", vert, frag], capture_output=True, text=True)
        if r.returncode:
            failed += 1
            print("ERROR %s:\n%s" % (name, "\n".join(l for l in r.stdout.splitlines() if "ERROR" in l)))
print("Efeitos do Avee compilados e ligados: %d de %d" % (len(reg) - failed, len(reg)))
sys.exit(1 if failed else 0)

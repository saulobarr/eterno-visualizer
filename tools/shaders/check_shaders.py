#!/usr/bin/env python3
"""Compiles every GLSL ES shader embedded in the Kotlin sources.

Shaders live in Kotlin as triple-quoted `val` strings, sometimes
concatenated with shared chunks (`A + COMMON + ...`). This script resolves those strings,
writes each shader to a temporary .vert/.frag file and runs glslangValidator
on it (OpenGL ES profile). Any failure makes the script exit with status 1,
so a broken shader fails CI instead of reaching the phone as a black frame.

Usage: python3 tools/shaders/check_shaders.py [source-root] [--keep DIR]
"""
import os
import re
import shutil
import subprocess
import sys
import tempfile

DECL = re.compile(
    r'(?:const\s+)?val\s+(\w+)\s*(?::\s*String)?\s*=\s*'
    r'((?:"""[\s\S]*?"""|\w+)(?:\s*\+\s*(?:"""[\s\S]*?"""|\w+))*)')
TOKEN = re.compile(r'"""([\s\S]*?)"""|(\w+)')


def shaders_in(path):
    text = open(path, encoding="utf-8").read()
    if "#version 300 es" not in text:
        return []
    consts, found = {}, []
    for m in DECL.finditer(text):
        name, expr = m.group(1), m.group(2)
        if '"""' not in expr:
            continue
        parts, resolved = [], True
        for t in TOKEN.finditer(expr):
            if t.group(1) is not None:
                parts.append(t.group(1))
            elif t.group(2) in consts:
                parts.append(consts[t.group(2)])
            else:
                resolved = False
        src = "".join(parts)
        consts[name] = src
        if "#version 300 es" not in src:
            continue
        found.append((name, src, resolved and "$" not in src))
    return found


def main():
    args = sys.argv[1:]
    keep = None
    if "--keep" in args:
        keep = args[args.index("--keep") + 1]
        del args[args.index("--keep"):args.index("--keep") + 2]
    root = args[0] if args else "app/src/main/java"
    if shutil.which("glslangValidator") is None:
        print("glslangValidator não encontrado (apt install glslang-tools)")
        return 2
    out = keep or tempfile.mkdtemp(prefix="eterno-shaders-")
    os.makedirs(out, exist_ok=True)
    total, failed, skipped = 0, [], []
    for dirpath, _, files in os.walk(root):
        for f in sorted(files):
            if not f.endswith(".kt"):
                continue
            path = os.path.join(dirpath, f)
            for name, src, ok in shaders_in(path):
                label = f"{f}:{name}"
                if not ok:
                    skipped.append(label)
                    continue
                stage = "vert" if "gl_Position" in src else "frag"
                target = os.path.join(out, f"{f[:-3]}.{name}.{stage}")
                with open(target, "w", encoding="utf-8") as fh:
                    fh.write(src.lstrip())
                total += 1
                r = subprocess.run(["glslangValidator", target],
                                   capture_output=True, text=True)
                if r.returncode != 0:
                    failed.append((label, (r.stdout + r.stderr).strip()))
    print(f"Shaders compilados: {total - len(failed)} de {total}")
    for label in skipped:
        print(f"  ignorado (string montada em tempo de execução): {label}")
    for label, log in failed:
        print(f"FALHOU {label}\n{log}\n")
    if total == 0:
        print("Nenhum shader encontrado: o extrator está quebrado.")
        return 1
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())

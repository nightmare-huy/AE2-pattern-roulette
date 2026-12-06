#!/usr/bin/env python3
"""Turns the most relevant compiler/Gradle errors of a log into one GitHub Actions annotation (readable via the API)."""
import pathlib
import re
import sys

lines = pathlib.Path(sys.argv[1]).read_text(errors="replace").splitlines()
picked = []
for i, line in enumerate(lines):
    if re.search(r"\.java:\d+: error", line) or line.startswith("What went wrong"):
        picked.extend(lines[i:i + 3])
if not picked:
    picked = lines[-40:]
text = "\n".join(picked)[:3000]
text = text.replace("%", "%25").replace("\r", "").replace("\n", "%0A")
print("::error title=gradle-build-error::" + text)

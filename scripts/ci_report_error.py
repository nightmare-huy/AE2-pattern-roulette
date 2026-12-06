#!/usr/bin/env python3
"""Turns the most relevant errors of a log into one GitHub Actions annotation (readable via the GitHub API)."""
import pathlib
import re
import sys

PATTERNS = [
    r"\.java:\d+: error",
    r"What went wrong",
    r"GameTest.*(FAILED|failed|Failed)",
    r"Pattern pack|Pattern Pack|PatternPack",
    r"Exception",
]
lines = pathlib.Path(sys.argv[1]).read_text(errors="replace").splitlines()
picked = []
for i, line in enumerate(lines):
    if any(re.search(p, line) for p in PATTERNS):
        picked.extend(lines[i:i + (9 if ".java:" in line else 3)])
        if len(picked) > 60:
            break
if not picked:
    picked = lines[-40:]
text = "\n".join(picked)[:3000]
text = text.replace("%", "%25").replace("\r", "").replace("\n", "%0A")
level = "notice" if sys.argv[2:3] == ["gametest-summary"] else "error"
print("::" + level + " title=" + (sys.argv[2] if len(sys.argv) > 2 else "gradle-build-error") + "::" + text)

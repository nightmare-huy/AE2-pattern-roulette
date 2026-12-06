#!/usr/bin/env python3
"""Prints the tail of a log file as a single GitHub Actions error annotation (readable via the GitHub API)."""
import pathlib
import sys

path = pathlib.Path(sys.argv[1])
text = path.read_text(errors="replace")[-3000:]
text = text.replace("%", "%25").replace("\r", "").replace("\n", "%0A")
print("::error title=gradle-build-tail::" + text)

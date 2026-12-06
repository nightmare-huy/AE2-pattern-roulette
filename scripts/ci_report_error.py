#!/usr/bin/env python3
"""Prints the most relevant part of a log as one GitHub Actions error annotation (readable via the GitHub API)."""
import pathlib
import sys

path = pathlib.Path(sys.argv[1])
text = path.read_text(errors="replace")
marker = text.find("What went wrong")
if marker == -1:
    marker = max(0, len(text) - 3000)
text = text[marker:marker + 3000]
text = text.replace("%", "%25").replace("\r", "").replace("\n", "%0A")
print("::error title=gradle-build-error::" + text)

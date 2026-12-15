"""Verify the resolved Gradle buildscript path without running Android on this host."""

import pathlib
import re
import sys

report = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8")
for module in ("bcprov-jdk18on", "bcpkix-jdk18on", "bcutil-jdk18on"):
    matches = re.findall(
        rf"org\.bouncycastle:{module}:([0-9.]+)(?: -> ([0-9.]+))?",
        report,
    )
    selected = {replacement or requested for requested, replacement in matches}
    if selected != {"1.87"}:
        raise SystemExit(f"Unexpected resolved build classpath for {module}: {sorted(selected)}")
    print(f"Verified build classpath: {module} 1.87")

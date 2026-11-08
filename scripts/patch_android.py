#!/usr/bin/env python3
from pathlib import Path

root = Path(__file__).resolve().parents[1]
java_dir = root / "android/app/src/main/java/org/rems/rsdkv5"
java_dir.mkdir(parents=True, exist_ok=True)
installer = root / "TouchModInstaller.java"
(java_dir / "TouchModInstaller.java").write_text(installer.read_text())

rsdk = java_dir / "RSDK.java"
source = rsdk.read_text()
needle = "        super.onCreate(savedInstanceState);"
replacement = "        TouchModInstaller.install(this, basePath);\n" + needle
if "TouchModInstaller.install(this, basePath);" not in source:
    if source.count(needle) != 1:
        raise SystemExit("Could not safely locate RSDK.onCreate insertion point")
    rsdk.write_text(source.replace(needle, replacement, 1))

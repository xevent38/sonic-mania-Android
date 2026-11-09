#!/usr/bin/env python3
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_android.py PATH_TO_RSDKv5-Decompilation")

repo = Path(__file__).resolve().parents[1]
android_project = Path(sys.argv[1]).resolve()
java_dir = android_project / "android/app/src/main/java/org/rems/rsdkv5"
java_dir.mkdir(parents=True, exist_ok=True)
(java_dir / "VirtualControlsView.java").write_text((repo / "VirtualControlsView.java").read_text())

rsdk = java_dir / "RSDK.java"
source = rsdk.read_text()
needle = "        frameLayout.addView(loadingIcon);"
replacement = needle + "\n        frameLayout.addView(new VirtualControlsView(this));"
if "new VirtualControlsView(this)" not in source:
    if source.count(needle) != 1:
        raise SystemExit("Could not safely locate RSDK.onCreateSurfaceView insertion point")
    source = source.replace(needle, replacement, 1)
rsdk.write_text(source)

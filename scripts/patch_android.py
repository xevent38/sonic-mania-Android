#!/usr/bin/env python3
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_android.py PATH_TO_RSDKv5-Decompilation")

repo = Path(__file__).resolve().parents[1]
android_project = Path(sys.argv[1]).resolve()
java_dir = android_project / "android/app/src/main/java/org/rems/rsdkv5"
java_dir.mkdir(parents=True, exist_ok=True)

# The overlay forwards touch events to RSDK; the bundled mod converts those
# native touches into Sonic Mania controller inputs.
for name in ("VirtualControlsView.java", "TouchModInstaller.java"):
    (java_dir / name).write_text((repo / name).read_text())

rsdk = java_dir / "RSDK.java"
source = rsdk.read_text()

# Install and enable the touch mod in the selected game data folder. This also
# copies the compiled libManiaTouchControls.so from the APK's native library dir.
install_needle = "        pathString = DocumentFile.fromTreeUri(getApplicationContext(), basePath).getUri().getEncodedPath()"
install_call = "        TouchModInstaller.install(this, basePath);\n\n" + install_needle
if "TouchModInstaller.install(this, basePath);" not in source:
    if source.count(install_needle) != 1:
        raise SystemExit("Could not safely locate RSDK basePath initialization")
    source = source.replace(install_needle, install_call, 1)

# Put the touch overlay above the game's SurfaceView and loading indicator.
view_needle = "        frameLayout.addView(loadingIcon);"
view_call = view_needle + "\n        frameLayout.addView(new VirtualControlsView(this), new FrameLayout.LayoutParams(\n                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));"
if "new VirtualControlsView(this)" not in source:
    if source.count(view_needle) != 1:
        raise SystemExit("Could not safely locate RSDK.onCreateSurfaceView insertion point")
    source = source.replace(view_needle, view_call, 1)


# Expose a native virtual-key bridge so touch buttons work in menus and gameplay.
decl = "    public static native void nativeOnVirtualKey(int keyCode, boolean down);"
if "nativeOnVirtualKey" not in source:
    touch_decl = "    public static native void nativeOnTouch(int fingerID, int action, float x, float y);"
    if source.count(touch_decl) != 1:
        raise SystemExit("Could not safely locate nativeOnTouch declaration")
    source = source.replace(touch_decl, touch_decl + "\n" + decl, 1)

# Install the supplied transparent Xbox controller artwork as an Android drawable.
import base64
drawable_dir = android_project / "android/app/src/main/res/drawable-nodpi"
drawable_dir.mkdir(parents=True, exist_ok=True)
artwork_b64 = repo / "assets/xbox_touch.png.b64"
if not artwork_b64.is_file():
    raise SystemExit("Missing assets/xbox_touch.png.b64 controller artwork")
(drawable_dir / "xbox_touch.png").write_bytes(base64.b64decode(artwork_b64.read_text().strip()))

rsdk.write_text(source)

# Inject the JNI bridge into the Android engine source.
native_cpp = android_project / "dependencies/android/androidHelpers.cpp"
cpp = native_cpp.read_text()
if "nativeOnVirtualKey, RSDK" not in cpp:
    needle = "JNIEXPORT jbyteArray JNICALL jnifunc(nativeLoadFile, RSDK, jstring file)"
    bridge = """extern "C" JNIEXPORT void JNICALL jnifunc(nativeOnVirtualKey, RSDK, jint keyCode, jboolean down)
{
    // ESC is special in AndroidKeyDownCallback: it opens/closes the native Dev Menu.
    // Reproduce that behavior instead of only changing the key-state array.
    if (keyCode == VK_ESCAPE) {
        if (down) {
            engine.devMenu = true;
#if RETRO_REV0U
            if (sceneInfo.state == ENGINESTATE_DEVMENU || RSDK::Legacy::gameMode == RSDK::Legacy::ENGINE_DEVMENU)
#else
            if (sceneInfo.state == ENGINESTATE_DEVMENU)
#endif
                CloseDevMenu();
            else
                OpenDevMenu();
        }
        return;
    }

    if (down)
        SKU::UpdateKeyState(keyCode);
    else
        SKU::ClearKeyState(keyCode);
}

"""
    if cpp.count(needle) != 1:
        raise SystemExit("Could not safely locate nativeLoadFile JNI insertion point")
    cpp = cpp.replace(needle, bridge + needle, 1)
    native_cpp.write_text(cpp)

# Declare the JNI symbol with C linkage, matching the existing nativeOnTouch API.
native_header = android_project / "dependencies/android/androidHelpers.hpp"
header = native_header.read_text()
header_decl = 'extern "C" JNIEXPORT void JNICALL jnifunc(nativeOnVirtualKey, RSDK, jint keyCode, jboolean down);'
if "nativeOnVirtualKey" not in header:
    touch_header = 'extern "C" JNIEXPORT void JNICALL jnifunc(nativeOnTouch, RSDK, jint finger, jint action, jfloat x, jfloat y);'
    if header.count(touch_header) != 1:
        raise SystemExit("Could not safely locate nativeOnTouch declaration in androidHelpers.hpp")
    header = header.replace(touch_header, touch_header + "\n" + header_decl, 1)
    native_header.write_text(header)

rsdk.write_text(source)

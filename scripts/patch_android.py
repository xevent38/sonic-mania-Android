#!/usr/bin/env python3
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_android.py PATH_TO_RSDKv5-Decompilation")

repo = Path(__file__).resolve().parents[1]
android_project = Path(sys.argv[1]).resolve()
java_dir = android_project / "android/app/src/main/java/org/rems/rsdkv5"
java_dir.mkdir(parents=True, exist_ok=True)

# The overlay draws the virtual controller and forwards button presses to native key input.
for name in ("VirtualControlsView.java", "TouchModInstaller.java"):
    (java_dir / name).write_text((repo / name).read_text())

rsdk = java_dir / "RSDK.java"
source = rsdk.read_text()

# Install the widescreen mod and enable the native Dev Menu in the selected game data folder.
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

# Read actual rendered frames from the native engine loop.
fps_java_decl = "    public static native int nativeGetFPS();"
if "nativeGetFPS" not in source:
    if source.count(decl) != 1:
        raise SystemExit("Could not safely locate nativeOnVirtualKey declaration for FPS bridge")
    source = source.replace(decl, decl + "\n" + fps_java_decl, 1)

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

# Expose a thread-safe frame-rate value from the Android engine to Java.
helper_cpp = android_project / "dependencies/android/androidHelpers.cpp"
cpp = helper_cpp.read_text()
if "#include <atomic>" not in cpp:
    if cpp.count("#include <pthread.h>") != 1:
        raise SystemExit("Could not safely add atomic include to androidHelpers.cpp")
    cpp = cpp.replace("#include <pthread.h>", "#include <pthread.h>\\n#include <atomic>", 1)
if "std::atomic<int> androidFPSValue" not in cpp:
    setup_anchor = "static struct JNISetup _jni_setup = { 0 };"
    if cpp.count(setup_anchor) != 1:
        raise SystemExit("Could not safely declare androidFPSValue")
    cpp = cpp.replace(setup_anchor, setup_anchor + "\\nstd::atomic<int> androidFPSValue{0};", 1)
if "nativeGetFPS" not in cpp:
    touch_anchor = "JNIEXPORT void JNICALL jnifunc(nativeOnTouch, RSDK, jint finger, jint action, jfloat x, jfloat y)"
    fps_jni = """JNIEXPORT jint JNICALL jnifunc(nativeGetFPS, RSDK)
{
    return static_cast<jint>(androidFPSValue.load(std::memory_order_relaxed));
}

"""
    if cpp.count(touch_anchor) != 1:
        raise SystemExit("Could not safely locate nativeOnTouch for FPS JNI bridge")
    cpp = cpp.replace(touch_anchor, fps_jni + touch_anchor, 1)
helper_cpp.write_text(cpp)

# Count completed game frames after the actual renderer presents each frame.
engine_cpp = android_project / "RSDKv5/RSDK/Core/RetroEngine.cpp"
engine = engine_cpp.read_text()
android_includes = """#if RETRO_PLATFORM == RETRO_ANDROID
#include <atomic>
#include <chrono>
extern std::atomic<int> androidFPSValue;
#endif
"""
engine_anchor = '#include "RSDK/Core/RetroEngine.hpp"\\n'
if "extern std::atomic<int> androidFPSValue;" not in engine:
    if engine.count(engine_anchor) != 1:
        raise SystemExit("Could not safely locate RetroEngine.hpp include")
    engine = engine.replace(engine_anchor, engine_anchor + android_includes, 1)

fps_window = """#if RETRO_PLATFORM == RETRO_ANDROID
    auto androidFpsWindowStart = std::chrono::steady_clock::now();
    int androidFpsWindowFrames = 0;
#endif

"""
fps_cap_anchor = "    RenderDevice::InitFPSCap();\\n"
if "androidFpsWindowStart" not in engine:
    if engine.count(fps_cap_anchor) != 1:
        raise SystemExit("Could not safely locate engine FPS cap initialization")
    engine = engine.replace(fps_cap_anchor, fps_cap_anchor + "\\n" + fps_window, 1)

flip_anchor = "            RenderDevice::FlipScreen();\\n"
fps_update = """            RenderDevice::FlipScreen();

#if RETRO_PLATFORM == RETRO_ANDROID
            ++androidFpsWindowFrames;
            const auto androidFpsNow = std::chrono::steady_clock::now();
            const auto androidFpsElapsed = std::chrono::duration_cast<std::chrono::milliseconds>(
                    androidFpsNow - androidFpsWindowStart).count();
            if (androidFpsElapsed >= 500) {
                androidFPSValue.store(
                        static_cast<int>((androidFpsWindowFrames * 1000 + androidFpsElapsed / 2) / androidFpsElapsed),
                        std::memory_order_relaxed);
                androidFpsWindowFrames = 0;
                androidFpsWindowStart = androidFpsNow;
            }
#endif
"""
if "++androidFpsWindowFrames" not in engine:
    if engine.count(flip_anchor) != 1:
        raise SystemExit("Could not safely locate RenderDevice::FlipScreen")
    engine = engine.replace(flip_anchor, fps_update, 1)
engine_cpp.write_text(engine)

rsdk.write_text(source)

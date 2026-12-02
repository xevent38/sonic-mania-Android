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

# Export nativeGetFPS with C linkage so JNI can resolve its unmangled name.
fps_header_decl = 'extern "C" JNIEXPORT jint JNICALL jnifuncN(nativeGetFPS, RSDK);'
if "nativeGetFPS" not in header:
    if header.count(header_decl) != 1:
        raise SystemExit("Could not safely declare nativeGetFPS JNI symbol")
    header = header.replace(header_decl, header_decl + "\n" + fps_header_decl, 1)
    native_header.write_text(header)

# Expose a thread-safe frame-rate value from the Android engine to Java.
helper_cpp = android_project / "dependencies/android/androidHelpers.cpp"
cpp = helper_cpp.read_text()
if "#include <atomic>" not in cpp:
    if cpp.count("#include <pthread.h>") != 1:
        raise SystemExit("Could not safely add atomic include to androidHelpers.cpp")
    cpp = cpp.replace("#include <pthread.h>", "#include <pthread.h>\n#include <atomic>", 1)
if "std::atomic<int> androidFPSValue" not in cpp:
    setup_anchor = "static struct JNISetup _jni_setup = { 0 };"
    if cpp.count(setup_anchor) != 1:
        raise SystemExit("Could not safely declare androidFPSValue")
    cpp = cpp.replace(setup_anchor, setup_anchor + "\nstd::atomic<int> androidFPSValue{0};", 1)
if "nativeGetFPS" not in cpp:
    touch_anchor = "JNIEXPORT void JNICALL jnifunc(nativeOnTouch, RSDK, jint finger, jint action, jfloat x, jfloat y)"
    fps_jni = """extern "C" JNIEXPORT jint JNICALL jnifuncN(nativeGetFPS, RSDK)
{
    return static_cast<jint>(androidFPSValue.load(std::memory_order_relaxed));
}

"""
    if cpp.count(touch_anchor) != 1:
        raise SystemExit("Could not safely locate nativeOnTouch for FPS JNI bridge")
    cpp = cpp.replace(touch_anchor, fps_jni + touch_anchor, 1)
helper_cpp.write_text(cpp)

# Count only successful Android buffer swaps, not merely game-loop attempts.
# This reports frames that the EGL/Swappy renderer actually presents to the display.
egl_cpp = android_project / "RSDKv5/RSDK/Graphics/EGL/EGLRenderDevice.cpp"
egl = egl_cpp.read_text()

if "#include <atomic>" not in egl:
    chrono_include = "#include <chrono>"
    if egl.count(chrono_include) < 1:
        raise SystemExit("Could not safely add atomic include to EGLRenderDevice.cpp")
    egl = egl.replace(chrono_include, chrono_include + "\n#include <atomic>", 1)

fps_globals = """using FramePeriod = std::chrono::duration<double, std::ratio<1, 60>>;
FramePeriod targetFreq;
"""
fps_globals_with_counter = fps_globals + """extern std::atomic<int> androidFPSValue;
// Start the measurement window on the first presented frame, not at library load.
static std::chrono::steady_clock::time_point androidFPSWindowStart{};
static int androidFPSWindowFrames = 0;
"""
if "androidFPSWindowFrames" not in egl:
    if egl.count(fps_globals) != 1:
        raise SystemExit("Could not safely locate Android EGL frame timing globals")
    egl = egl.replace(fps_globals, fps_globals_with_counter, 1)

frame_counter_anchor = """#if RETRO_PLATFORM != RETRO_ANDROID
    if (!eglSwapBuffers(display, surface)) {"""
frame_counter_code = """#if RETRO_PLATFORM == RETRO_ANDROID
    // androidFpsFrameTick: count each engine render frame before buffer swap.
    const auto androidFpsNow = std::chrono::steady_clock::now();
    if (androidFPSWindowStart.time_since_epoch().count() == 0) {
        androidFPSWindowStart = androidFpsNow;
        androidFPSWindowFrames = 0;
    }
    ++androidFPSWindowFrames;
    const auto androidFpsElapsedNs = std::chrono::duration_cast<std::chrono::nanoseconds>(
            androidFpsNow - androidFPSWindowStart).count();
    if (androidFpsElapsedNs >= 1000000000LL) {
        androidFPSValue.store(static_cast<int>(
                (static_cast<long long>(androidFPSWindowFrames) * 1000000000LL) / androidFpsElapsedNs),
                std::memory_order_relaxed);
        androidFPSWindowFrames = 0;
        androidFPSWindowStart = androidFpsNow;
    }
#endif

"""
if "androidFpsFrameTick" not in egl:
    if egl.count(frame_counter_anchor) != 1:
        raise SystemExit("Could not safely locate FlipScreen frame counter insertion point")
    egl = egl.replace(frame_counter_anchor, frame_counter_code + frame_counter_anchor, 1)

swap_anchor = """#else
    if (!SwappyGL_swap(display, surface)) {
        if (SwappyGL_isEnabled()) {
            PrintLog(PRINT_NORMAL, "[EGL] Failed to swap buffers: %d", eglGetError());
        }
    }
#endif
"""
swap_replacement = """#else
    // SwappyGL_swap() performs eglSwapBuffers() even when frame pacing is unavailable.
    if (!SwappyGL_swap(display, surface) && SwappyGL_isEnabled()) {
        PrintLog(PRINT_NORMAL, "[EGL] Failed to swap buffers: %d", eglGetError());
    }
#endif
"""
if swap_anchor in egl:
    egl = egl.replace(swap_anchor, swap_replacement, 1)
elif swap_replacement not in egl:
    raise SystemExit("Could not safely locate Android SwappyGL_swap call")

egl_cpp.write_text(egl)

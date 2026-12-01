#!/usr/bin/env python3
"""Inject the ClassicMania WebView menu and its native RSDKv5 settings bridge."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_classic_menu.py PATH_TO_RSDKv5-Decompilation")

repo = Path(__file__).resolve().parents[1]
project = Path(sys.argv[1]).resolve()


def replace_once(source: str, old: str, new: str, label: str) -> str:
    count = source.count(old)
    if count == 1:
        return source.replace(old, new, 1)
    if new in source:
        return source
    raise SystemExit(f"Could not safely patch {label}: expected one anchor, found {count}")


# 1) Bundle the supplied menu as an offline Android asset.
menu_source = repo / "assets" / "mania_menu.html"
if not menu_source.is_file():
    raise SystemExit("Missing assets/mania_menu.html")
assets_dir = project / "android/app/src/main/assets"
assets_dir.mkdir(parents=True, exist_ok=True)
(assets_dir / "mania_menu.html").write_text(menu_source.read_text(encoding="utf-8"), encoding="utf-8")

# 2) Add a WebView over the native SurfaceView. The native game is still rendered by RSDKv5.
java_dir = project / "android/app/src/main/java/org/rems/rsdkv5"
rsdk = java_dir / "RSDK.java"
source = rsdk.read_text(encoding="utf-8")

source = replace_once(source, "import android.view.WindowManager;",
    """import android.view.WindowManager;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;""", "RSDK WebView imports")

source = replace_once(source, "    private LoadingIcon loadingIcon;",
    """    private LoadingIcon loadingIcon;
    private WebView classicMenuView;
    private VirtualControlsView virtualControlsView;""", "RSDK menu fields")

overlay_old = """        frameLayout.addView(new VirtualControlsView(this), new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));"""
overlay_new = """        virtualControlsView = new VirtualControlsView(this);
        frameLayout.addView(virtualControlsView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        classicMenuView = new WebView(this);
        classicMenuView.setBackgroundColor(Color.TRANSPARENT);
        classicMenuView.setFocusable(true);
        classicMenuView.setFocusableInTouchMode(true);
        classicMenuView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        WebSettings menuSettings = classicMenuView.getSettings();
        menuSettings.setJavaScriptEnabled(true);
        menuSettings.setDomStorageEnabled(true);
        menuSettings.setAllowFileAccess(true);
        menuSettings.setAllowContentAccess(false);
        menuSettings.setJavaScriptCanOpenWindowsAutomatically(false);
        classicMenuView.addJavascriptInterface(new ClassicMenuBridge(), "AndroidGame");
        classicMenuView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript("syncNative();", null);
            }
        });
        classicMenuView.loadUrl("file:///android_asset/mania_menu.html");
        frameLayout.addView(classicMenuView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));"""
source = replace_once(source, overlay_old, overlay_new, "RSDK in-game menu overlay")

native_decls = """    public static native void nativeSetFpsCap(int fps);
    public static native void nativeSetPaused(boolean paused);
    public static native void nativeSetVideoOptions(boolean crt, boolean smooth);
    public static native void nativeSetAudioVolumes(int music, int sfx);
    public static native void nativeSetKeyMap(int action, int keyCode);
"""
if "nativeSetFpsCap" not in source:
    source = replace_once(source, "    public static native byte[] nativeLoadFile(String file);",
        native_decls + "    public static native byte[] nativeLoadFile(String file);",
        "RSDK native settings declarations")

bridge = """
    /** JavaScript bridge restricted to the locally bundled ClassicMania menu. */
    public final class ClassicMenuBridge {
        @JavascriptInterface public int getFPS() {
            try { return nativeGetFPS(); } catch (UnsatisfiedLinkError e) { return 0; }
        }
        @JavascriptInterface public void setFPSLimit(int fps) { nativeSetFpsCap(fps); }
        @JavascriptInterface public void setPaused(boolean paused) { nativeSetPaused(paused); }
        @JavascriptInterface public void setVideoOptions(boolean crt, boolean smooth) {
            nativeSetVideoOptions(crt, smooth);
        }
        @JavascriptInterface public void setAudioVolumes(int music, int sfx) {
            nativeSetAudioVolumes(music, sfx);
        }
        @JavascriptInterface public void setKeyMap(int action, int keyCode) {
            nativeSetKeyMap(action, keyCode);
        }
        @JavascriptInterface public void setFpsVisible(boolean enabled) {
            runOnUiThread(() -> {
                if (virtualControlsView != null) virtualControlsView.setFpsEnabled(enabled);
            });
        }
        @JavascriptInterface public void setFullscreen() {
            runOnUiThread(() -> hideSystemUI());
        }
        @JavascriptInterface public void startGame() {
            nativeSetPaused(false);
            runOnUiThread(() -> {
                if (classicMenuView != null) classicMenuView.setVisibility(View.GONE);
                if (virtualControlsView != null) virtualControlsView.setVisibility(View.VISIBLE);
            });
        }
        @JavascriptInterface public void hideMenu() {
            runOnUiThread(() -> {
                if (classicMenuView != null) classicMenuView.setVisibility(View.GONE);
                if (virtualControlsView != null) virtualControlsView.setVisibility(View.VISIBLE);
            });
        }
    }

    /** Called by the MENU touch button or Android Back while the game is running. */
    public void toggleClassicMenu() {
        runOnUiThread(() -> {
            if (classicMenuView == null) return;
            if (classicMenuView.getVisibility() == View.VISIBLE) {
                classicMenuView.evaluateJavascript("handleSystemBack();", null);
            } else {
                nativeSetPaused(true);
                classicMenuView.setVisibility(View.VISIBLE);
                classicMenuView.bringToFront();
                classicMenuView.requestFocus();
                classicMenuView.evaluateJavascript("openPauseFromNative();", null);
            }
        });
    }

    @Override
    public void onBackPressed() {
        if (classicMenuView != null) {
            if (classicMenuView.getVisibility() == View.VISIBLE)
                classicMenuView.evaluateJavascript("handleSystemBack();", null);
            else
                toggleClassicMenu();
            return;
        }
        super.onBackPressed();
    }

"""
source = replace_once(source, "    @Override\n    protected void onDestroy() {",
    bridge + "    @Override\n    protected void onDestroy() {", "RSDK menu bridge methods")

source = replace_once(source, "    protected void onDestroy() {\n        setResult(RESULT_OK);",
    """    protected void onDestroy() {
        if (classicMenuView != null) {
            classicMenuView.stopLoading();
            classicMenuView.removeJavascriptInterface("AndroidGame");
            classicMenuView.destroy();
            classicMenuView = null;
        }
        setResult(RESULT_OK);""", "RSDK WebView cleanup")

rsdk.write_text(source, encoding="utf-8")

# 3) Add native menu controls and configuration JNI functions.
helper_cpp = project / "dependencies/android/androidHelpers.cpp"
cpp = helper_cpp.read_text(encoding="utf-8")
if "#include <atomic>" not in cpp:
    cpp = replace_once(cpp, "#include <pthread.h>", "#include <pthread.h>\n#include <atomic>",
                       "Android atomics include")
if "androidRequestedFPS" not in cpp:
    cpp = replace_once(cpp, "std::atomic<int> androidFPSValue{0};",
        """std::atomic<int> androidFPSValue{0};
std::atomic<int> androidRequestedFPS{60};
std::atomic<int> androidRequestedShader{2};
std::atomic<bool> androidMenuPauseRequested{true};
std::atomic<float> androidMenuMusicVolume{0.70f};
std::atomic<float> androidMenuSfxVolume{0.80f};
std::atomic<int> androidMenuKeyMap[7] = {0x26, 0x28, 0x25, 0x27, 0x5A, 0x58, 0x0D};""",
        "Android menu state atomics")

jni_functions = """
extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetFpsCap, RSDK, jint fps)
{
    if (fps < 0) fps = 0;
    if (fps > 240) fps = 240;
    androidRequestedFPS.store(fps, std::memory_order_relaxed);
}

extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetPaused, RSDK, jboolean paused)
{
    androidMenuPauseRequested.store(paused == JNI_TRUE, std::memory_order_relaxed);
}

extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetVideoOptions, RSDK, jboolean crt, jboolean smooth)
{
    // RSDKv5 built-in shaders: 0=None, 1=Clean, 2=CRT-Yeetron.
    androidRequestedShader.store(crt == JNI_TRUE ? 2 : (smooth == JNI_TRUE ? 1 : 0), std::memory_order_relaxed);
}

extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetAudioVolumes, RSDK, jint music, jint sfx)
{
    if (music < 0) music = 0;
    if (music > 100) music = 100;
    if (sfx < 0) sfx = 0;
    if (sfx > 100) sfx = 100;
    androidMenuMusicVolume.store(static_cast<float>(music) / 100.0f, std::memory_order_relaxed);
    androidMenuSfxVolume.store(static_cast<float>(sfx) / 100.0f, std::memory_order_relaxed);
}

extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetKeyMap, RSDK, jint action, jint keyCode)
{
    if (action >= 0 && action < 7 && keyCode > 0 && keyCode <= 0xFFFF)
        androidMenuKeyMap[action].store(keyCode, std::memory_order_relaxed);
}

"""
if "nativeSetFpsCap, RSDK" not in cpp:
    cpp = replace_once(cpp, "JNIEXPORT jbyteArray JNICALL jnifunc(nativeLoadFile, RSDK, jstring file)",
        jni_functions + "JNIEXPORT jbyteArray JNICALL jnifunc(nativeLoadFile, RSDK, jstring file)",
        "Android menu JNI functions")

# Remap real Android keyboard events onto the game's standard control keys.
if "static int32 AndroidRemapMenuKey" not in cpp:
    remap = """
static int32 AndroidRemapMenuKey(int32 physicalKey)
{
    static const int32 gameKeys[7] = {0x26, 0x28, 0x25, 0x27, 0x5A, 0x58, 0x0D};
    for (int i = 0; i < 7; ++i) {
        if (androidMenuKeyMap[i].load(std::memory_order_relaxed) == physicalKey)
            return gameKeys[i];
    }
    return physicalKey;
}

"""
    cpp = replace_once(cpp, "bool AndroidKeyDownCallback(GameActivity *activity, const GameActivityKeyEvent *event)",
        remap + "bool AndroidKeyDownCallback(GameActivity *activity, const GameActivityKeyEvent *event)",
        "Android keyboard remapping function")
    cpp = cpp.replace("SKU::UpdateKeyState(AndroidToWinAPIMappings(keycode));",
                      "SKU::UpdateKeyState(AndroidRemapMenuKey(AndroidToWinAPIMappings(keycode)));")
    cpp = cpp.replace("SKU::ClearKeyState(AndroidToWinAPIMappings(keycode));",
                      "SKU::ClearKeyState(AndroidRemapMenuKey(AndroidToWinAPIMappings(keycode)));")
helper_cpp.write_text(cpp, encoding="utf-8")

# Add prototypes for the JNI methods.
helper_h = project / "dependencies/android/androidHelpers.hpp"
header = helper_h.read_text(encoding="utf-8")
prototypes = """
extern "C" JNIEXPORT jint JNICALL jnifuncN(nativeGetFPS, RSDK);
extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetFpsCap, RSDK, jint fps);
extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetPaused, RSDK, jboolean paused);
extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetVideoOptions, RSDK, jboolean crt, jboolean smooth);
extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetAudioVolumes, RSDK, jint music, jint sfx);
extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetKeyMap, RSDK, jint action, jint keyCode);
"""
if "nativeSetFpsCap" not in header:
    header = replace_once(header, "extern \"C\" JNIEXPORT jbyteArray JNICALL jnifunc(nativeLoadFile, RSDK, jstring file);",
        prototypes + "\nextern \"C\" JNIEXPORT jbyteArray JNICALL jnifunc(nativeLoadFile, RSDK, jstring file);",
        "Android JNI header prototypes")
helper_h.write_text(header, encoding="utf-8")

# 4) Make the FPS limit alter the real RSDK render loop pacing.
egl_cpp = project / "RSDKv5/RSDK/Graphics/EGL/EGLRenderDevice.cpp"
egl = egl_cpp.read_text(encoding="utf-8")
if "extern std::atomic<int> androidRequestedShader;" not in egl:
    egl = replace_once(egl, "extern std::atomic<int> androidFPSValue;",
        "extern std::atomic<int> androidFPSValue;\nextern std::atomic<int> androidRequestedFPS;\nextern std::atomic<int> androidRequestedShader;",
        "EGL FPS and shader atomics")
old_cap = """bool RenderDevice::CheckFPSCap() {
#if RETRO_PLATFORM == RETRO_ANDROID
    if (lastFrame + targetFreq < std::chrono::steady_clock::now())"""
new_cap = """bool RenderDevice::CheckFPSCap() {
#if RETRO_PLATFORM == RETRO_ANDROID
    static int appliedFPS = 60;
    const int requestedFPS = androidRequestedFPS.load(std::memory_order_relaxed);
    if (requestedFPS != appliedFPS) {
        appliedFPS = requestedFPS;
        targetFreq = requestedFPS > 0 ? FramePeriod{60.0 / static_cast<double>(requestedFPS)} : FramePeriod{0};
        const int64_t swapIntervalNS = requestedFPS > 0 ? (1000000000LL / requestedFPS) : 0LL;
        SwappyGL_setSwapIntervalNS(swapIntervalNS);
        SwappyGL_setMaxAutoSwapIntervalNS(swapIntervalNS);
    }
    if (lastFrame + targetFreq < std::chrono::steady_clock::now())"""
egl = replace_once(egl, old_cap, new_cap, "live Android FPS cap")

flip_old = """void RenderDevice::FlipScreen()
{
    if (!isInitialized)
        return;

    if (lastShaderID != videoSettings.shaderID) {"""
flip_new = """void RenderDevice::FlipScreen()
{
    if (!isInitialized)
        return;

#if RETRO_PLATFORM == RETRO_ANDROID
    static int appliedMenuShader = -1;
    const int requestedMenuShader = androidRequestedShader.load(std::memory_order_relaxed);
    if (requestedMenuShader != appliedMenuShader && requestedMenuShader >= 0 && requestedMenuShader < shaderCount) {
        videoSettings.shaderID = requestedMenuShader;
        appliedMenuShader = requestedMenuShader;
    }
#endif

    if (lastShaderID != videoSettings.shaderID) {"""
egl = replace_once(egl, flip_old, flip_new, "render-thread graphics shader options")
egl_cpp.write_text(egl, encoding="utf-8")

# 5) Apply the menu pause on the engine thread (including pausing audio).
engine_cpp = project / "RSDKv5/RSDK/Core/RetroEngine.cpp"
engine = engine_cpp.read_text(encoding="utf-8")
if "androidMenuPauseRequested" not in engine:
    engine = replace_once(engine, "#include \"RSDK/Core/RetroEngine.hpp\"\n",
        "#include \"RSDK/Core/RetroEngine.hpp\"\n#if RETRO_PLATFORM == RETRO_ANDROID\n#include <atomic>\nextern std::atomic<bool> androidMenuPauseRequested;\nstatic bool androidMenuPauseApplied = false;\n#endif\n",
        "RetroEngine pause state")
pause_anchor = "                if (!engine.hardPause) {"
pause_block = """                // The Android overlay pauses simulation and sound in the native engine.
#if RETRO_PLATFORM == RETRO_ANDROID
                const bool menuPause = androidMenuPauseRequested.load(std::memory_order_relaxed);
                if (menuPause != androidMenuPauseApplied) {
                    androidMenuPauseApplied = menuPause;
                    engine.hardPause = menuPause;
                    if (menuPause) PauseSound();
                    else ResumeSound();
                }
#endif
                if (!engine.hardPause) {"""
engine = replace_once(engine, pause_anchor, pause_block, "RSDK pause loop")
engine_cpp.write_text(engine, encoding="utf-8")

# 6) Apply separate Music and SFX sliders in the actual native audio mixer.
audio_cpp = project / "RSDKv5/RSDK/Audio/Audio.cpp"
audio = audio_cpp.read_text(encoding="utf-8")
if "androidMenuMusicVolume" not in audio:
    audio = replace_once(audio, "#include \"RSDK/Core/RetroEngine.hpp\"\n",
        """#include "RSDK/Core/RetroEngine.hpp"
#if RETRO_PLATFORM == RETRO_ANDROID
#include <atomic>
extern std::atomic<float> androidMenuMusicVolume;
extern std::atomic<float> androidMenuSfxVolume;
#endif
""", "native audio slider declarations")

sfx_anchor = "                float volL = channel->volume, volR = channel->volume;"
sfx_replacement = """                float menuSfxScale = 1.0f;
#if RETRO_PLATFORM == RETRO_ANDROID
                menuSfxScale = androidMenuSfxVolume.load(std::memory_order_relaxed);
#endif
                float volL = channel->volume * menuSfxScale, volR = channel->volume * menuSfxScale;"""
music_replacement = """                float menuMusicScale = 1.0f;
#if RETRO_PLATFORM == RETRO_ANDROID
                menuMusicScale = androidMenuMusicVolume.load(std::memory_order_relaxed);
#endif
                float volL = channel->volume * menuMusicScale, volR = channel->volume * menuMusicScale;"""
if "menuSfxScale" not in audio:
    if audio.count(sfx_anchor) != 2:
        raise SystemExit("Could not safely locate SFX and music mix volume points")
    audio = audio.replace(sfx_anchor, sfx_replacement, 1)
if "menuMusicScale" not in audio:
    if audio.count(sfx_anchor) != 1:
        raise SystemExit("Could not safely locate music mix volume point")
    audio = audio.replace(sfx_anchor, music_replacement, 1)
audio_cpp.write_text(audio, encoding="utf-8")

print("ClassicMania menu and native settings bridge injected successfully.")

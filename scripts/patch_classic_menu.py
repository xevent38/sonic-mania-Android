#!/usr/bin/env python3
"""Install ClassicMania as the pre-game launcher menu; keep only FPS in-game."""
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


# 1) Bundle the menu as a local/offline Android asset.
menu_source = repo / "assets" / "mania_menu.html"
if not menu_source.is_file():
    raise SystemExit("Missing assets/mania_menu.html")
assets_dir = project / "android/app/src/main/assets"
assets_dir.mkdir(parents=True, exist_ok=True)
(assets_dir / "mania_menu.html").write_text(menu_source.read_text(encoding="utf-8"), encoding="utf-8")

java_dir = project / "android/app/src/main/java/org/rems/rsdkv5"

# 2) Show the HTML menu in Launcher, before the native RSDK activity starts.
launcher = java_dir / "Launcher.java"
source = launcher.read_text(encoding="utf-8")

source = replace_once(source,
    """                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        basePath = result.getData().getData();
                    }
                    try {""",
    """                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        basePath = result.getData().getData();
                    } else {
                        showClassicMenu();
                        return;
                    }
                    try {""",
    "return to the menu when folder selection is cancelled")

source = replace_once(source, "import android.util.Log;",
    """import android.util.Log;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.FrameLayout;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;""", "Launcher WebView imports")

source = replace_once(source, "    public static Launcher instance = null;",
    """    public static Launcher instance = null;
    private WebView classicMenuView;""", "Launcher menu field")

source = replace_once(source, """        if (canRun)
            startGame(false);""",
    """        if (canRun) {
            refreshStore();
            showClassicMenu();
        }""", "Launcher initial screen")

launcher_methods = """
    private void enterImmersiveMode() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    private void showClassicMenu() {
        enterImmersiveMode();
        FrameLayout root = new FrameLayout(this);
        classicMenuView = new WebView(this);
        classicMenuView.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        classicMenuView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        WebSettings settings = classicMenuView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        classicMenuView.addJavascriptInterface(new ClassicMenuBridge(), "AndroidGame");
        classicMenuView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript("syncNative();", null);
            }
        });
        root.addView(classicMenuView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
        classicMenuView.loadUrl("file:///android_asset/mania_menu.html");
    }

    private SharedPreferences classicSettings() {
        return getSharedPreferences("classicmania_options", MODE_PRIVATE);
    }

    /** Settings are persisted here and applied by RSDK when the game activity starts. */
    public final class ClassicMenuBridge {
        @JavascriptInterface public void startGame() {
            runOnUiThread(() -> {
                Launcher.this.refreshStore();
                if (basePath == null) {
                    Launcher.this.folderPicker();
                    return;
                }
                if (classicMenuView != null) classicMenuView.setVisibility(View.GONE);
                Launcher.this.startGame(false);
            });
        }
        @JavascriptInterface public void setFpsVisible(boolean enabled) {
            classicSettings().edit().putBoolean("fpsVisible", enabled).apply();
        }
        @JavascriptInterface public void setFPSLimit(int fps) {
            classicSettings().edit().putInt("fpsLimit", fps).apply();
        }
        @JavascriptInterface public void setVideoOptions(boolean crt, boolean smooth) {
            classicSettings().edit().putBoolean("crt", crt).putBoolean("smooth", smooth).apply();
        }
        @JavascriptInterface public void setAudioVolumes(int music, int sfx) {
            classicSettings().edit().putInt("music", music).putInt("sfx", sfx).apply();
        }
        @JavascriptInterface public void setKeyMap(int action, int keyCode) {
            if (action >= 0 && action < 7 && keyCode > 0 && keyCode <= 65535) {
                classicSettings().edit().putInt("key_" + action, keyCode).apply();
            }
        }
        @JavascriptInterface public void setFullscreen() {
            runOnUiThread(() -> enterImmersiveMode());
        }
        @JavascriptInterface public void openGitHub() {
            runOnUiThread(() -> {
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/xevent38"));
                startActivity(intent);
            });
        }
    }

"""
source = replace_once(source, "    private void quit(int code) {",
    launcher_methods + "    private void quit(int code) {", "Launcher menu methods")

# Return to the menu if folder selection is cancelled or no URI was selected.
source = source.replace("                        quit(3);", "                        showClassicMenu();")
source = replace_once(source, "    private void startGame(boolean fromPicker) {\n\n        refreshStore();",
    """    private void startGame(boolean fromPicker) {

        refreshStore();
        if (fromPicker && basePath == null) {
            showClassicMenu();
            return;
        }""", "Launcher empty folder-picker result")
launcher.write_text(source, encoding="utf-8")

# Allow the GitHub avatar to load in the credits screen.
manifest = project / "android/app/src/main/AndroidManifest.xml"
manifest_source = manifest.read_text(encoding="utf-8")
if "android.permission.INTERNET" not in manifest_source:
    manifest_source = replace_once(manifest_source, "    <application",
        '    <uses-permission android:name="android.permission.INTERNET" />\n\n    <application',
        "profile avatar internet permission")
    manifest.write_text(manifest_source, encoding="utf-8")

# 3) Load the saved options in RSDK and leave its game surface free of the menu.
rsdk = java_dir / "RSDK.java"
rsdk_source = rsdk.read_text(encoding="utf-8")
rsdk_source = replace_once(rsdk_source, "import android.content.ContentProviderClient;",
    "import android.content.ContentProviderClient;\nimport android.content.SharedPreferences;",
    "RSDK SharedPreferences import")

native_decls = """
    public static native void nativeSetFpsCap(int fps);
    public static native void nativeSetVideoOptions(boolean crt, boolean smooth);
    public static native void nativeSetAudioVolumes(int music, int sfx);
    public static native void nativeSetKeyMap(int action, int keyCode);
"""
if "nativeSetFpsCap" not in rsdk_source:
    rsdk_source = replace_once(rsdk_source,
        "    public static native void nativeOnVirtualKey(int keyCode, boolean down);",
        "    public static native void nativeOnVirtualKey(int keyCode, boolean down);\n" + native_decls,
        "RSDK native option declarations")

apply_settings = """
    private void applyClassicSettings() {
        SharedPreferences prefs = getSharedPreferences("classicmania_options", MODE_PRIVATE);
        nativeSetFpsCap(prefs.getInt("fpsLimit", 60));
        nativeSetVideoOptions(prefs.getBoolean("crt", true), prefs.getBoolean("smooth", true));
        nativeSetAudioVolumes(prefs.getInt("music", 70), prefs.getInt("sfx", 80));
        int[] defaults = {0x26, 0x28, 0x25, 0x27, 0x5A, 0x58, 0x0D};
        for (int i = 0; i < defaults.length; ++i) {
            nativeSetKeyMap(i, prefs.getInt("key_" + i, defaults[i]));
        }
    }

"""
rsdk_source = replace_once(rsdk_source, "    @Override\n    protected void onCreateSurfaceView() {",
    apply_settings + "    @Override\n    protected void onCreateSurfaceView() {", "RSDK settings loader")
rsdk_source = replace_once(rsdk_source, "        loadingIcon = new LoadingIcon(this, this);",
    "        loadingIcon = new LoadingIcon(this, this);\n        applyClassicSettings();",
    "RSDK startup settings application")
rsdk.write_text(rsdk_source, encoding="utf-8")

# 4) Keep the original gameplay controls and native FPS only. The title menu is not an overlay.
controls = repo / "VirtualControlsView.java"
control_source = controls.read_text(encoding="utf-8")
control_source = control_source.replace("    private int menuPointer=-1;\n", "")
control_source = control_source.replace("""        // MENU opens the integrated ClassicMania pause/options screen.
        modsPaint.setColor(0xcc101080);
        c.drawRoundRect(w*.055f,h*.025f,w*.245f,h*.095f,14,14,modsPaint);
        modsPaint.setColor(Color.WHITE);
        modsPaint.setTextAlign(Paint.Align.CENTER);
        modsPaint.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
        modsPaint.setTextSize(Math.max(18,u()*.032f));
        c.drawText("MENU",w*.15f,h*.071f,modsPaint);

""", "")
control_source = control_source.replace("""            if(tx>getWidth()*.045f&&tx<getWidth()*.255f&&ty<getHeight()*.11f){
                menuPointer=e.getPointerId(index);
                if(getContext() instanceof RSDK) ((RSDK)getContext()).toggleClassicMenu();
                return true;
            }
""", "")
control_source = control_source.replace("            if(id==menuPointer){menuPointer=-1;}\n            else if(id==fpsPointer){fpsPointer=-1;}",
                                        "            if(id==fpsPointer){fpsPointer=-1;}")
control_source = control_source.replace("            menuPointer=-1;\n", "")
control_source = replace_once(control_source,
    "    public void setFpsEnabled(boolean enabled) {\n        fpsEnabled=enabled;",
    """    public void setFpsEnabled(boolean enabled) {
        fpsEnabled=enabled;
        getContext().getSharedPreferences("classicmania_options",Context.MODE_PRIVATE)
                .edit().putBoolean("fpsVisible",enabled).apply();""",
    "persist in-game FPS visibility")
control_source = replace_once(control_source,
    "        setLayerType(View.LAYER_TYPE_SOFTWARE,null);",
    """        fpsEnabled=context.getSharedPreferences("classicmania_options",Context.MODE_PRIVATE)
                .getBoolean("fpsVisible",true);
        setLayerType(View.LAYER_TYPE_SOFTWARE,null);""",
    "restore FPS visibility on game startup")
# The on-screen FPS button must use the same preference-writing method.
control_source = replace_once(control_source,
    """                fpsEnabled=!fpsEnabled;
                if(!fpsEnabled) fpsValue=0;
                postInvalidate();""",
    """                setFpsEnabled(!fpsEnabled);
                if(!fpsEnabled) fpsValue=0;
                postInvalidate();""",
    "FPS toggle preference persistence")
( java_dir / "VirtualControlsView.java").write_text(control_source, encoding="utf-8")

# 5) Add the JNI settings bridge used by Launcher preferences.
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
std::atomic<float> androidMenuMusicVolume{0.70f};
std::atomic<float> androidMenuSfxVolume{0.80f};
std::atomic<int> androidMenuKeyMap[7] = {0x26, 0x28, 0x25, 0x27, 0x5A, 0x58, 0x0D};""",
        "Android settings atomics")

jni_functions = """
extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetFpsCap, RSDK, jint fps)
{
    if (fps < 0) fps = 0;
    if (fps > 240) fps = 240;
    androidRequestedFPS.store(fps, std::memory_order_relaxed);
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
        "Android options JNI functions")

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
    cpp = replace_once(cpp,
        "bool AndroidKeyDownCallback(GameActivity *activity, const GameActivityKeyEvent *event)",
        remap + "bool AndroidKeyDownCallback(GameActivity *activity, const GameActivityKeyEvent *event)",
        "Android keyboard remapping")
    cpp = cpp.replace("SKU::UpdateKeyState(AndroidToWinAPIMappings(keycode));",
                      "SKU::UpdateKeyState(AndroidRemapMenuKey(AndroidToWinAPIMappings(keycode)));")
    cpp = cpp.replace("SKU::ClearKeyState(AndroidToWinAPIMappings(keycode));",
                      "SKU::ClearKeyState(AndroidRemapMenuKey(AndroidToWinAPIMappings(keycode)));")
helper_cpp.write_text(cpp, encoding="utf-8")

helper_h = project / "dependencies/android/androidHelpers.hpp"
header = helper_h.read_text(encoding="utf-8")
prototypes = """
extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetFpsCap, RSDK, jint fps);
extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetVideoOptions, RSDK, jboolean crt, jboolean smooth);
extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetAudioVolumes, RSDK, jint music, jint sfx);
extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetKeyMap, RSDK, jint action, jint keyCode);
"""
if "nativeSetFpsCap" not in header:
    header = replace_once(header,
        'extern "C" JNIEXPORT jbyteArray JNICALL jnifunc(nativeLoadFile, RSDK, jstring file);',
        prototypes + '\nextern "C" JNIEXPORT jbyteArray JNICALL jnifunc(nativeLoadFile, RSDK, jstring file);',
        "Android options JNI prototypes")
helper_h.write_text(header, encoding="utf-8")

# 6) Apply FPS cap and video filters in the actual RSDK renderer.
egl_cpp = project / "RSDKv5/RSDK/Graphics/EGL/EGLRenderDevice.cpp"
egl = egl_cpp.read_text(encoding="utf-8")
if "extern std::atomic<int> androidRequestedShader;" not in egl:
    egl = replace_once(egl, "extern std::atomic<int> androidFPSValue;",
        "extern std::atomic<int> androidFPSValue;\nextern std::atomic<int> androidRequestedFPS;\nextern std::atomic<int> androidRequestedShader;",
        "EGL settings atomics")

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
        const auto swapIntervalNS = requestedFPS > 0 ? (1000000000LL / requestedFPS) : 0LL;
        SwappyGL_setSwapIntervalNS(swapIntervalNS);
        SwappyGL_setMaxAutoSwapIntervalNS(swapIntervalNS);
    }
    if (lastFrame + targetFreq < std::chrono::steady_clock::now())"""
egl = replace_once(egl, old_cap, new_cap, "live Android FPS limit")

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
egl = replace_once(egl, flip_old, flip_new, "render-thread video options")
egl_cpp.write_text(egl, encoding="utf-8")

# 7) Apply the separate Music and SFX sliders in the actual native audio mixer.
audio_cpp = project / "RSDKv5/RSDK/Audio/Audio.cpp"
audio = audio_cpp.read_text(encoding="utf-8")
if "androidMenuMusicVolume" not in audio:
    audio = replace_once(audio, '#include "RSDK/Core/RetroEngine.hpp"\n',
        """#include "RSDK/Core/RetroEngine.hpp"
#if RETRO_PLATFORM == RETRO_ANDROID
#include <atomic>
extern std::atomic<float> androidMenuMusicVolume;
extern std::atomic<float> androidMenuSfxVolume;
#endif
""", "native audio option atomics")

volume_anchor = "                float volL = channel->volume, volR = channel->volume;"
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
if "menuSfxScale" not in audio or "menuMusicScale" not in audio:
    if audio.count(volume_anchor) != 2:
        raise SystemExit("Could not safely locate the native music and SFX mix points")
    if "menuSfxScale" not in audio:
        audio = audio.replace(volume_anchor, sfx_replacement, 1)
    if "menuMusicScale" not in audio:
        audio = audio.replace(volume_anchor, music_replacement, 1)
audio_cpp.write_text(audio, encoding="utf-8")

print("ClassicMania pre-game launcher menu and native FPS/options integration installed.")

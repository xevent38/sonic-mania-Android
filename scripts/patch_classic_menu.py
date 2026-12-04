#!/usr/bin/env python3
"""Install ClassicMania as the pre-game launcher menu; keep only FPS in-game."""
from pathlib import Path
import shutil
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


# 1) Install the complete C++ menu into the Android native engine.
native_dir = project / "dependencies/android"
native_dir.mkdir(parents=True, exist_ok=True)
menu_cpp = repo / "ClassicMenuNative.cpp"
if not menu_cpp.is_file():
    raise SystemExit("Missing ClassicMenuNative.cpp")
(native_dir / "ClassicMenuNative.cpp").write_text(
    menu_cpp.read_text(encoding="utf-8"), encoding="utf-8"
)
helper_cpp = native_dir / "androidHelpers.cpp"
helper_source = helper_cpp.read_text(encoding="utf-8")
include_line = '#include "ClassicMenuNative.cpp"'
if include_line not in helper_source:
    helper_cpp.write_text(helper_source.rstrip() + "\n\n" + include_line + "\n", encoding="utf-8")

# Java only hosts Android Canvas/input and forwards actions; menu behavior is C++.
java_dir = project / "android/app/src/main/java/org/rems/rsdkv5"
java_dir.mkdir(parents=True, exist_ok=True)
menu_source = repo / "ClassicMenu.java"
if not menu_source.is_file():
    raise SystemExit("Missing ClassicMenu.java")
(java_dir / "ClassicMenu.java").write_text(menu_source.read_text(encoding="utf-8"), encoding="utf-8")

# Package the current clean menu audio files. The Java side always opens
# these stable asset names; remove stale copies before copying the new versions.
audio_source = repo / "assets/audio"
audio_target = project / "android/app/src/main/assets/classicmania"
audio_target.mkdir(parents=True, exist_ok=True)
for stale_name in ("menu_click.mp3", "menu_background.mp3"):
    stale_file = audio_target / stale_name
    if stale_file.exists():
        stale_file.unlink()
for source_name, target_name in (
    ("som_botao_menu_limpo.mp3", "menu_click.mp3"),
    ("musica_eletronica_limpa.mp3", "menu_background.mp3"),
):
    source_audio = audio_source / source_name
    if source_audio.is_file():
        shutil.copy2(source_audio, audio_target / target_name)
    else:
        print(f"Menu audio not installed yet: {source_audio}")

# 2) Show the native Android menu before starting the RSDK game Activity.
launcher = java_dir / "Launcher.java"
source = launcher.read_text(encoding="utf-8")

source = replace_once(source, "import android.util.Log;",
    """import android.util.Log;
import android.content.pm.ActivityInfo;
import android.view.View;""", "Launcher native menu imports")

source = replace_once(source, "    public static Launcher instance = null;",
    """    public static Launcher instance = null;
    private ClassicMenu classicMenuView;""", "Launcher native menu field")

source = replace_once(source, """        if (canRun)
            startGame(false);""",
    """        if (canRun) {
            refreshStore();
            showClassicMenu();
        }""", "Launcher initial screen")

# The folder picker stores Android's persistable URI permission. The saved URI
# and permission are reused automatically on every later launch.
folder_begin = "        folderLauncher = registerForActivityResult("
folder_end = "        gameLauncher = registerForActivityResult("
folder_start = source.find(folder_begin)
folder_stop = source.find(folder_end, folder_start)
if folder_start < 0 or folder_stop < 0:
    raise SystemExit("Could not safely locate Launcher folder picker callback")
folder_callback = """        folderLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() != Activity.RESULT_OK
                            || result.getData() == null
                            || result.getData().getData() == null) {
                        showClassicMenu();
                        return;
                    }

                    basePath = result.getData().getData();
                    int grantedFlags = result.getData().getFlags() & takeFlags;
                    try {
                        getContentResolver().takePersistableUriPermission(basePath, grantedFlags);
                    } catch (Exception e) {
                        basePath = null;
                        refreshStore();
                        showClassicMenu();
                        return;
                    }
                    refreshStore();
                    startGame(true);
                });

"""
source = source[:folder_start] + folder_callback + source[folder_stop:]

launcher_methods = """
    private void enterImmersiveMode() {
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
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
        classicMenuView = new ClassicMenu(this, () -> startGame(false));
        setContentView(classicMenuView);
    }

"""
source = replace_once(source, "    private void quit(int code) {",
    launcher_methods + "    private void quit(int code) {", "native Launcher menu methods")

# Replace the old five-second confirmation dialog with a direct launch.
start_marker = "    private void startGame(boolean fromPicker) {"
end_marker = "    private void folderPicker() {"
start_at = source.find(start_marker)
end_at = source.find(end_marker, start_at)
if start_at < 0 or end_at < 0:
    raise SystemExit("Could not safely locate Launcher.startGame/folderPicker methods")

start_game_method = """
    private void startGame(boolean fromPicker) {
        refreshStore();

        if (basePath == null) {
            if (fromPicker) showClassicMenu();
            else folderPicker();
            return;
        }

        boolean hasPersistedAccess = false;
        for (UriPermission permission : getContentResolver().getPersistedUriPermissions()) {
            if (permission.getUri().equals(basePath)
                    && permission.isReadPermission()
                    && permission.isWritePermission()) {
                hasPersistedAccess = true;
                break;
            }
        }

        // If Android's permission was revoked, request the folder only again then.
        if (!hasPersistedAccess) {
            folderPicker();
            return;
        }

        DocumentFile root = DocumentFile.fromTreeUri(this, basePath);
        if (root == null || !root.isDirectory()) {
            basePath = null;
            refreshStore();
            showClassicMenu();
            return;
        }

        Intent intent = new Intent(this, RSDK.class);
        boolean fpsVisible = classicMenuView != null
                ? classicMenuView.isFPSVisible()
                : getSharedPreferences("classicmania_options", MODE_PRIVATE).getBoolean("fpsVisible", true);
        intent.putExtra("classicmania_fps_visible", fpsVisible);
        intent.setData(basePath);
        intent.setFlags(takeFlags | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        grantUriPermission(getApplicationContext().getPackageName() + ".RSDK", basePath,
                takeFlags | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);

        instance = this;
        gameLauncher.launch(intent);
    }

"""
source = source[:start_at] + start_game_method + source[end_at:]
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
    public static native boolean nativeGetFPSVisible(long handle);
    public static native void nativeSetFpsCap(int fps);
    public static native void nativeSetRenderScale(int scalePercent);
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
    private float getSupportedGameRefreshRate(int requestedRate) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.M) {
            return getWindowManager().getDefaultDisplay().getRefreshRate();
        }
        android.view.Display display = getWindowManager().getDefaultDisplay();
        android.view.Display.Mode[] modes = display.getSupportedModes();
        float selected = display.getRefreshRate();
        if (modes == null || modes.length == 0) return selected;

        if (requestedRate <= 0) {
            // AUTO: choose the highest refresh rate actually exposed by this phone.
            for (android.view.Display.Mode mode : modes) {
                if (mode.getRefreshRate() > selected) selected = mode.getRefreshRate();
            }
            return selected;
        }

        float bestAtOrBelow = -1.0f;
        float bestAbove = Float.MAX_VALUE;
        for (android.view.Display.Mode mode : modes) {
            float rate = mode.getRefreshRate();
            if (rate <= requestedRate + 0.5f && rate > bestAtOrBelow) {
                bestAtOrBelow = rate;
            } else if (rate > requestedRate + 0.5f && rate < bestAbove) {
                bestAbove = rate;
            }
        }
        return bestAtOrBelow > 0.0f ? bestAtOrBelow
                : (bestAbove < Float.MAX_VALUE ? bestAbove : selected);
    }

    private void applyClassicSettings() {
        SharedPreferences prefs = getSharedPreferences("classicmania_options", MODE_PRIVATE);
        boolean fpsVisible = getIntent().getBooleanExtra("classicmania_fps_visible",
                prefs.getBoolean("fpsVisible", true));
        // This is the authoritative value handed off by the pre-game menu.
        prefs.edit().putBoolean("fpsVisible", fpsVisible).commit();
        int requestedDisplayRate = prefs.getInt("fpsLimit", 0);
        nativeSetRenderScale(prefs.getInt("renderScale", 100));
        float supportedRate = getSupportedGameRefreshRate(requestedDisplayRate);
        int gameFps = requestedDisplayRate == 30 ? 30
                : (requestedDisplayRate > 0 ? Math.min(requestedDisplayRate, Math.round(supportedRate))
                : Math.round(supportedRate));
        nativeSetFpsCap(Math.max(30, Math.min(240, gameFps)));
        android.view.WindowManager.LayoutParams windowParams = getWindow().getAttributes();
        windowParams.preferredRefreshRate = supportedRate;
        getWindow().setAttributes(windowParams);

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
# The in-game FPS toggle was removed. Visibility is controlled by the
# pre-game menu and setFpsEnabled persists that preference on the Java view.
if "putBoolean(\"fpsVisible\",enabled)" not in control_source:
    raise SystemExit("VirtualControlsView must persist FPS visibility from the menu")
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
std::atomic<int> androidRenderScalePercent{100};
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

extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetRenderScale, RSDK, jint scalePercent)
{
    if (scalePercent < 50) scalePercent = 50;
    if (scalePercent > 200) scalePercent = 200;
    androidRenderScalePercent.store(scalePercent, std::memory_order_relaxed);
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
extern "C" JNIEXPORT void JNICALL jnifunc(nativeSetRenderScale, RSDK, jint scalePercent);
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
android_helpers_include = '#include "../../../../dependencies/android/androidHelpers.hpp"'
if android_helpers_include not in egl:
    android_include_anchor = "#include <ratio>\n#include <chrono>"
    egl = replace_once(egl, android_include_anchor,
        android_include_anchor + "\n" + android_helpers_include,
        "Android JNI and Swappy include")
if "extern std::atomic<int> androidRequestedShader;" not in egl:
    egl = replace_once(egl, "extern std::atomic<int> androidFPSValue;",
        "extern std::atomic<int> androidFPSValue;\nextern std::atomic<int> androidRequestedFPS;\nextern std::atomic<int> androidRequestedShader;",
        "EGL settings atomics")
if "extern std::atomic<int> androidRenderScalePercent;" not in egl:
    egl = replace_once(egl, "extern std::atomic<int> androidRequestedShader;",
        "extern std::atomic<int> androidRequestedShader;\nextern std::atomic<int> androidRenderScalePercent;",
        "EGL render scale atomic")

# Use the selected Android FPS limit for the RSDK game loop (30-240).
if "using FramePeriod = std::chrono::duration<double>;" not in egl:
    egl = replace_once(egl, "using FramePeriod = std::chrono::duration<double, std::ratio<1, 60>>;",
        "using FramePeriod = std::chrono::duration<double>;", "dynamic Android frame period")
egl = replace_once(egl, "targetFreq = FramePeriod{1}; // One frame (1/60Hz)",
    """int requestedFPS = androidRequestedFPS.load(std::memory_order_relaxed);
    if (requestedFPS < 30) requestedFPS = 30;
    if (requestedFPS > 240) requestedFPS = 240;
    targetFreq = FramePeriod{1.0 / static_cast<double>(requestedFPS)}; // Selected Android game cadence""",
    "initialize selected Android FPS cap")

# Apply dynamic display pacing to match the selected game FPS setting.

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
make_current_anchor = "    eglMakeCurrent(display, surface, surface, context);"
make_current_code = """    eglMakeCurrent(display, surface, surface, context);
#if RETRO_PLATFORM == RETRO_ANDROID
    // Initialize Android Frame Pacing (the original code only called setters).
    static bool androidSwappyInitialized = false;
    JNISetup *androidJniSetup = GetJNISetup();
    if (androidJniSetup && androidJniSetup->env && androidJniSetup->thiz) {
        if (!androidSwappyInitialized) {
            SwappyGL_init(androidJniSetup->env, androidJniSetup->thiz);
            androidSwappyInitialized = true;
        }
        SwappyGL_setWindow(window);
        {
            int androidTargetFps = androidRequestedFPS.load(std::memory_order_relaxed);
            if (androidTargetFps < 30) androidTargetFps = 30;
            if (androidTargetFps > 240) androidTargetFps = 240;
            const uint64_t androidSwapIntervalNs = 1000000000ULL / static_cast<uint64_t>(androidTargetFps);
            SwappyGL_setAutoSwapInterval(false);
            SwappyGL_setSwapIntervalNS(androidSwapIntervalNs);
            SwappyGL_setMaxAutoSwapIntervalNS(androidSwapIntervalNs);
        }
    }
#endif
"""
if make_current_code not in egl:
    egl = replace_once(egl, make_current_anchor, make_current_code, "Swappy initialization")


if "androidRenderScaleGeometry" not in egl:
    geometry_old = "    ANativeWindow_setBuffersGeometry(window, 0, 0, format);"
    geometry_new = """    // androidRenderScaleGeometry: reset before applying to avoid compounding on surface recreation.
    ANativeWindow_setBuffersGeometry(window, 0, 0, format);
    const int32_t nativeBufferWidth = ANativeWindow_getWidth(window);
    const int32_t nativeBufferHeight = ANativeWindow_getHeight(window);
    const int32_t renderScalePercent = androidRenderScalePercent.load(std::memory_order_relaxed);
    if (nativeBufferWidth > 0 && nativeBufferHeight > 0 && renderScalePercent != 100) {
        const int32_t scaledWidth = (nativeBufferWidth * renderScalePercent + 50) / 100;
        const int32_t scaledHeight = (nativeBufferHeight * renderScalePercent + 50) / 100;
        const int32_t scaleResult = ANativeWindow_setBuffersGeometry(window, scaledWidth, scaledHeight, format);
        if (scaleResult != 0) {
            PrintLog(PRINT_NORMAL, "[EGL] Render scale %d%% unavailable (%d); using native buffer size",
                     renderScalePercent, scaleResult);
            ANativeWindow_setBuffersGeometry(window, 0, 0, format);
        }
    }
"""
    egl = replace_once(egl, geometry_old, geometry_new, "Android render buffer scaling")

old_swappy = """    SwappyGL_setAutoSwapInterval(false);
    SwappyGL_setSwapIntervalNS(SWAPPY_SWAP_60FPS);
    SwappyGL_setMaxAutoSwapIntervalNS(SWAPPY_SWAP_60FPS);"""
new_swappy = """    int androidTargetFps = androidRequestedFPS.load(std::memory_order_relaxed);
    if (androidTargetFps < 30) androidTargetFps = 30;
    if (androidTargetFps > 240) androidTargetFps = 240;
    const uint64_t androidSwapIntervalNs = 1000000000ULL / static_cast<uint64_t>(androidTargetFps);
    SwappyGL_setAutoSwapInterval(false);
    SwappyGL_setSwapIntervalNS(androidSwapIntervalNs);
    SwappyGL_setMaxAutoSwapIntervalNS(androidSwapIntervalNs);"""
if old_swappy in egl:
    egl = egl.replace(old_swappy, new_swappy, 1)
elif "androidSwapIntervalNs" not in egl:
    raise SystemExit("Could not locate original Swappy 60 FPS setup")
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

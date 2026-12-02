package org.rems.rsdkv5;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Mania Menu HTML hosted locally in an Android WebView.
 * The page owns the presentation; this bridge connects real game actions
 * and options to the Android Launcher and native RSDK engine.
 */
public final class ClassicMenu extends FrameLayout {
    private static final String PREFS = "classicmania_options";
    private static final String[] KEY_NAMES = {
            "up", "down", "left", "right", "jump", "spin", "pause"
    };
    private static final int[] DEFAULT_KEYS = {
            0x26, 0x28, 0x25, 0x27, 0x5A, 0x58, 0x0D
    };

    private final Activity activity;
    private final Runnable playAction;
    private final SharedPreferences prefs;
    private final WebView webView;

    public ClassicMenu(Activity activity, Runnable playAction) {
        super(activity);
        this.activity = activity;
        this.playAction = playAction;
        this.prefs = activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE);

        setBackgroundColor(Color.rgb(11, 26, 82));
        setFocusableInTouchMode(true);

        webView = new WebView(activity);
        webView.setBackgroundColor(Color.rgb(11, 26, 82));
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);

        webView.addJavascriptInterface(new MenuBridge(), "AndroidGame");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return openAllowedExternalLink(request.getUrl());
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return openAllowedExternalLink(Uri.parse(url));
            }
        });

        addView(webView, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        webView.loadUrl("file:///android_asset/mania_menu.html");
    }

    private boolean openAllowedExternalLink(Uri uri) {
        if (uri == null) return true;
        String scheme = uri.getScheme();
        String host = uri.getHost();

        if ("file".equalsIgnoreCase(scheme)) return false;
        if ("https".equalsIgnoreCase(scheme) && "github.com".equalsIgnoreCase(host)) {
            try {
                activity.startActivity(new Intent(Intent.ACTION_VIEW, uri));
            } catch (Exception ignored) {
                // Keep the menu open if Android has no browser available.
            }
        }
        return true;
    }

    private final class MenuBridge {
        @JavascriptInterface
        public void startGame() {
            activity.runOnUiThread(() -> {
                if (!activity.isFinishing() && playAction != null) playAction.run();
            });
        }

        @JavascriptInterface
        public String loadOptions() {
            JSONObject config = new JSONObject();
            JSONObject keys = new JSONObject();
            try {
                config.put("fps", prefs.getBoolean("fpsVisible", true));
                config.put("cap", prefs.getInt("fpsLimit", 60));
                config.put("crt", prefs.getBoolean("crt", true));
                config.put("px", prefs.getInt("pixelSize", 48));
                config.put("smooth", prefs.getBoolean("smooth", true));
                config.put("music", prefs.getInt("music", 70));
                config.put("sfx", prefs.getInt("sfx", 80));

                for (int i = 0; i < KEY_NAMES.length; i++) {
                    int value = prefs.getInt("key_" + i, DEFAULT_KEYS[i]);
                    keys.put(KEY_NAMES[i], vkToCode(value));
                }
                config.put("keys", keys);
            } catch (JSONException ignored) {
                // HTML defaults remain available if JSON creation fails.
            }
            return config.toString();
        }

        @JavascriptInterface
        public void saveOptions(String json) {
            if (json == null) return;
            try {
                JSONObject config = new JSONObject(json);
                SharedPreferences.Editor edit = prefs.edit();

                edit.putBoolean("fpsVisible", config.optBoolean("fps", true));
                int cap = config.optInt("cap", 60);
                if (cap != 0 && cap != 30 && cap != 60 && cap != 120) cap = 60;
                edit.putInt("fpsLimit", cap);
                edit.putBoolean("crt", config.optBoolean("crt", true));
                edit.putInt("pixelSize", clamp(config.optInt("px", 48), 16, 96));
                edit.putBoolean("smooth", config.optBoolean("smooth", true));
                edit.putInt("music", clamp(config.optInt("music", 70), 0, 100));
                edit.putInt("sfx", clamp(config.optInt("sfx", 80), 0, 100));

                JSONObject keys = config.optJSONObject("keys");
                if (keys != null) {
                    for (int i = 0; i < KEY_NAMES.length; i++) {
                        int keyCode = codeToVk(keys.optString(KEY_NAMES[i], ""));
                        if (keyCode > 0) edit.putInt("key_" + i, keyCode);
                    }
                }
                edit.apply();
            } catch (JSONException ignored) {
                // Invalid settings are ignored; the last saved configuration remains.
            }
        }

        @JavascriptInterface
        public void openGitHub() {
            activity.runOnUiThread(() ->
                    openAllowedExternalLink(Uri.parse("https://github.com/xevent38")));
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /** Convert HTML KeyboardEvent.code to the Windows-style codes consumed by RSDK. */
    private static int codeToVk(String code) {
        if (code == null) return 0;
        switch (code) {
            case "ArrowUp": return 0x26;
            case "ArrowDown": return 0x28;
            case "ArrowLeft": return 0x25;
            case "ArrowRight": return 0x27;
            case "Enter": return 0x0D;
            case "Space": return 0x20;
            case "Escape": return 0x1B;
            case "Tab": return 0x09;
            case "Backspace": return 0x08;
            default: break;
        }
        if (code.length() == 4 && code.startsWith("Key")) {
            char letter = code.charAt(3);
            if (letter >= 'A' && letter <= 'Z') return letter;
        }
        if (code.length() == 6 && code.startsWith("Digit")) {
            char digit = code.charAt(5);
            if (digit >= '0' && digit <= '9') return digit;
        }
        return 0;
    }

    private static String vkToCode(int keyCode) {
        switch (keyCode) {
            case 0x26: return "ArrowUp";
            case 0x28: return "ArrowDown";
            case 0x25: return "ArrowLeft";
            case 0x27: return "ArrowRight";
            case 0x0D: return "Enter";
            case 0x20: return "Space";
            case 0x1B: return "Escape";
            case 0x09: return "Tab";
            case 0x08: return "Backspace";
            default: break;
        }
        if (keyCode >= 'A' && keyCode <= 'Z') return "Key" + (char) keyCode;
        if (keyCode >= '0' && keyCode <= '9') return "Digit" + (char) keyCode;
        return "Unidentified";
    }
}

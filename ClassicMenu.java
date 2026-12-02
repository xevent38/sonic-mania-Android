package org.rems.rsdkv5;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.HttpURLConnection;
import java.net.URL;

/** Native Android menu. No HTML, JavaScript or WebView is used. */
public final class ClassicMenu extends ScrollView {
    private final Activity activity;
    private final Runnable playAction;
    private final SharedPreferences prefs;
    private LinearLayout page;

    public ClassicMenu(Activity activity, Runnable playAction) {
        super(activity);
        this.activity = activity;
        this.playAction = playAction;
        this.prefs = activity.getSharedPreferences("classicmania_options", Activity.MODE_PRIVATE);
        setFillViewport(true);
        setBackgroundColor(Color.rgb(8, 22, 66));
        showMain();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable shape(int color, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(12));
        drawable.setStroke(dp(2), strokeColor);
        return drawable;
    }

    private LinearLayout newPage(String title) {
        removeAllViews();
        page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(22), dp(18), dp(22), dp(22));
        page.setBackgroundColor(Color.rgb(8, 22, 66));
        addView(page, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.MATCH_PARENT));

        TextView heading = new TextView(activity);
        heading.setText(title);
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(30);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD_ITALIC);
        heading.setGravity(Gravity.CENTER);
        heading.setShadowLayer(dp(3), dp(2), dp(3), Color.rgb(210, 45, 45));
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        headingParams.bottomMargin = dp(22);
        page.addView(heading, headingParams);
        return page;
    }

    private Button addButton(String label, Runnable action) {
        Button button = new Button(activity);
        button.setText(label);
        button.setTextColor(Color.WHITE);
        button.setTextSize(18);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setAllCaps(false);
        button.setMinHeight(dp(54));
        button.setBackground(shape(Color.rgb(27, 70, 174), Color.rgb(255, 210, 31)));
        button.setOnClickListener(view -> {
            if (action != null) action.run();
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(58));
        params.bottomMargin = dp(12);
        page.addView(button, params);
        return button;
    }

    private void addSpacer(int heightDp) {
        View spacer = new View(activity);
        page.addView(spacer, new LinearLayout.LayoutParams(1, dp(heightDp)));
    }

    private void showMain() {
        newPage("SONIC MANIA");
        addSpacer(22);
        addButton("Jogar", playAction);
        addButton("Opções", this::showOptions);
        addButton("Créditos", this::showCredits);
    }

    private void showOptions() {
        newPage("Opções");

        addButton("Contador FPS: " + onOff(prefs.getBoolean("fpsVisible", true)), () -> {
            prefs.edit().putBoolean("fpsVisible", !prefs.getBoolean("fpsVisible", true)).apply();
            showOptions();
        });

        addButton("Limite de FPS: " + fpsLabel(prefs.getInt("fpsLimit", 60)), () -> {
            int current = prefs.getInt("fpsLimit", 60);
            int next = current == 30 ? 60 : current == 60 ? 120 : current == 120 ? 0 : 30;
            prefs.edit().putInt("fpsLimit", next).apply();
            showOptions();
        });

        addButton("Filtro CRT: " + onOff(prefs.getBoolean("crt", true)), () -> {
            prefs.edit().putBoolean("crt", !prefs.getBoolean("crt", true)).apply();
            showOptions();
        });

        addButton("Suavização: " + onOff(prefs.getBoolean("smooth", true)), () -> {
            prefs.edit().putBoolean("smooth", !prefs.getBoolean("smooth", true)).apply();
            showOptions();
        });

        addButton("Volume da música: " + prefs.getInt("music", 70) + "%", () -> {
            prefs.edit().putInt("music", nextVolume(prefs.getInt("music", 70))).apply();
            showOptions();
        });

        addButton("Volume dos efeitos: " + prefs.getInt("sfx", 80) + "%", () -> {
            prefs.edit().putInt("sfx", nextVolume(prefs.getInt("sfx", 80))).apply();
            showOptions();
        });

        addButton("Restaurar padrões", () -> {
            prefs.edit()
                    .putBoolean("fpsVisible", true)
                    .putInt("fpsLimit", 60)
                    .putBoolean("crt", true)
                    .putBoolean("smooth", true)
                    .putInt("music", 70)
                    .putInt("sfx", 80)
                    .apply();
            showOptions();
        });

        addButton("Voltar", this::showMain);
    }

    private int nextVolume(int current) {
        if (current < 25) return 25;
        if (current < 50) return 50;
        if (current < 75) return 75;
        if (current < 100) return 100;
        return 0;
    }

    private String onOff(boolean enabled) {
        return enabled ? "Ligado" : "Desligado";
    }

    private String fpsLabel(int fps) {
        return fps == 0 ? "Livre" : fps + " FPS";
    }

    private void showCredits() {
        newPage("Créditos");

        FrameLayout avatarFrame = new FrameLayout(activity);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.rgb(27, 70, 174));
        circle.setStroke(dp(4), Color.rgb(255, 210, 31));
        avatarFrame.setBackground(circle);
        avatarFrame.setClipToOutline(true);

        ImageView avatar = new ImageView(activity);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatar.setBackground(circle);
        avatar.setClipToOutline(true);
        avatar.setOnClickListener(view -> openGitHub());
        avatarFrame.addView(avatar, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        TextView fallback = new TextView(activity);
        fallback.setText("X");
        fallback.setTextColor(Color.WHITE);
        fallback.setTextSize(42);
        fallback.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        fallback.setGravity(Gravity.CENTER);
        avatarFrame.addView(fallback, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams avatarParams = new LinearLayout.LayoutParams(dp(116), dp(116));
        avatarParams.bottomMargin = dp(14);
        page.addView(avatarFrame, avatarParams);
        avatarFrame.setOnClickListener(view -> openGitHub());
        loadAvatar(avatar, fallback);

        TextView user = new TextView(activity);
        user.setText("xevent38");
        user.setTextColor(Color.WHITE);
        user.setTextSize(24);
        user.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        user.setGravity(Gravity.CENTER);
        page.addView(user, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView credit = new TextView(activity);
        credit.setText("Feito com ChatGPT");
        credit.setTextColor(Color.rgb(255, 210, 31));
        credit.setTextSize(18);
        credit.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams creditParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        creditParams.bottomMargin = dp(18);
        page.addView(credit, creditParams);

        addButton("Abrir GitHub", this::openGitHub);
        addButton("Voltar", this::showMain);
    }

    private void loadAvatar(ImageView image, TextView fallback) {
        Thread loader = new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(
                        "https://github.com/xevent38.png?size=256").openConnection();
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(5000);
                connection.setUseCaches(true);
                Bitmap bitmap = BitmapFactory.decodeStream(connection.getInputStream());
                if (bitmap != null) {
                    activity.runOnUiThread(() -> {
                        image.setImageBitmap(bitmap);
                        fallback.setVisibility(View.GONE);
                    });
                }
            } catch (Exception ignored) {
                // The X fallback remains visible if the device is offline.
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
        loader.setDaemon(true);
        loader.start();
    }

    private void openGitHub() {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/xevent38"));
            activity.startActivity(intent);
        } catch (Exception ignored) {
        }
    }
}

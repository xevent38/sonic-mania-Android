package org.rems.rsdkv5;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Native Android menu for Sonic Mania.
 *
 * This replaces the old HTML/WebView screen. Every visible action is a native
 * Android click target and settings are saved directly to SharedPreferences.
 */
public final class ClassicMenu extends FrameLayout {
    private static final int NAVY = Color.rgb(7, 19, 59);
    private static final int PANEL = Color.rgb(10, 31, 83);
    private static final int BLUE = Color.rgb(25, 76, 190);
    private static final int BLUE_LIGHT = Color.rgb(46, 113, 238);
    private static final int YELLOW = Color.rgb(255, 211, 42);
    private static final int RED = Color.rgb(226, 54, 47);
    private static final int WHITE = Color.WHITE;
    private static final String GITHUB_PROFILE = "https://github.com/xevent38";
    private static final String GITHUB_AVATAR = "https://github.com/xevent38.png?size=256";

    private final Activity activity;
    private final Runnable playAction;
    private final SharedPreferences prefs;
    private final ScrollView scroll;
    private LinearLayout page;

    public ClassicMenu(Activity activity, Runnable playAction) {
        super(activity);
        this.activity = activity;
        this.playAction = playAction;
        this.prefs = activity.getSharedPreferences("classicmania_options", Activity.MODE_PRIVATE);

        setFocusableInTouchMode(true);
        addView(new BackdropView(activity), new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.setBackgroundColor(Color.TRANSPARENT);
        addView(scroll, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        showMain();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable rounded(int color, int stroke, int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radiusDp));
        if (stroke != Color.TRANSPARENT) {
            shape.setStroke(dp(2), stroke);
        }
        return shape;
    }

    private GradientDrawable gradient(int first, int second, int stroke) {
        GradientDrawable shape = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, new int[]{first, second});
        shape.setCornerRadius(dp(16));
        shape.setStroke(dp(2), stroke);
        return shape;
    }

    private LinearLayout beginPage(String eyebrow, String title, String subtitle) {
        scroll.removeAllViews();

        LinearLayout outer = new LinearLayout(activity);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setGravity(Gravity.CENTER_HORIZONTAL);
        outer.setPadding(dp(18), dp(22), dp(18), dp(28));

        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int availableWidthDp = Math.round(screenWidth / getResources().getDisplayMetrics().density) - 36;
        int cardWidthDp = Math.min(560, Math.max(280, availableWidthDp));
        page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(22), dp(24), dp(22), dp(22));
        page.setBackground(rounded(PANEL, Color.argb(120, 120, 170, 255), 24));
        page.setElevation(dp(9));
        outer.addView(page, new LinearLayout.LayoutParams(dp(cardWidthDp), LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView brand = new TextView(activity);
        brand.setText(eyebrow);
        brand.setTextColor(YELLOW);
        brand.setTextSize(11);
        brand.setLetterSpacing(0.16f);
        brand.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        brand.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams brandParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        brandParams.bottomMargin = dp(8);
        page.addView(brand, brandParams);

        TextView heading = new TextView(activity);
        heading.setText(title);
        heading.setTextColor(WHITE);
        heading.setTextSize(title.length() > 12 ? 27 : 34);
        heading.setLetterSpacing(0.035f);
        heading.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC));
        heading.setGravity(Gravity.CENTER);
        heading.setShadowLayer(dp(4), dp(2), dp(3), RED);
        page.addView(heading, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView description = new TextView(activity);
        description.setText(subtitle);
        description.setTextColor(Color.rgb(196, 216, 255));
        description.setTextSize(13);
        description.setGravity(Gravity.CENTER);
        description.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
        LinearLayout.LayoutParams descriptionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        descriptionParams.topMargin = dp(5);
        descriptionParams.bottomMargin = dp(18);
        page.addView(description, descriptionParams);

        View accent = new View(activity);
        accent.setBackground(gradient(YELLOW, RED, Color.TRANSPARENT));
        LinearLayout.LayoutParams accentParams = new LinearLayout.LayoutParams(
                dp(94), dp(4));
        accentParams.bottomMargin = dp(19);
        page.addView(accent, accentParams);

        scroll.addView(outer, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        return page;
    }

    private void addGap(int heightDp) {
        View gap = new View(activity);
        page.addView(gap, new LinearLayout.LayoutParams(1, dp(heightDp)));
    }

    private FrameLayout addActionButton(String icon, String title, String detail,
                                        boolean primary, Runnable action) {
        FrameLayout button = new FrameLayout(activity);
        GradientDrawable normal = primary
                ? gradient(YELLOW, Color.rgb(255, 166, 30), Color.rgb(255, 239, 160))
                : gradient(BLUE, BLUE_LIGHT, Color.argb(230, 160, 196, 255));
        button.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.argb(65, WHITE)), normal, null));
        button.setClickable(true);
        button.setFocusable(true);
        button.setContentDescription(title + ". " + detail);
        button.setOnClickListener(view -> {
            if (action != null) action.run();
        });

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(10), dp(14), dp(10));

        TextView iconView = new TextView(activity);
        iconView.setText(icon);
        iconView.setTextColor(primary ? NAVY : WHITE);
        iconView.setTextSize(21);
        iconView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        iconView.setGravity(Gravity.CENTER);
        iconView.setBackground(rounded(
                primary ? Color.argb(85, 255, 255, 255) : Color.argb(65, 255, 255, 255),
                primary ? Color.argb(140, NAVY) : Color.argb(80, WHITE), 14));
        row.addView(iconView, new LinearLayout.LayoutParams(dp(46), dp(46)));

        LinearLayout labels = new LinearLayout(activity);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams labelsParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        labelsParams.leftMargin = dp(13);
        row.addView(labels, labelsParams);

        TextView name = new TextView(activity);
        name.setText(title);
        name.setTextColor(primary ? NAVY : WHITE);
        name.setTextSize(17);
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        labels.addView(name);

        TextView hint = new TextView(activity);
        hint.setText(detail);
        hint.setTextColor(primary ? Color.rgb(75, 52, 0) : Color.rgb(213, 228, 255));
        hint.setTextSize(11);
        hint.setMaxLines(2);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hintParams.topMargin = dp(2);
        labels.addView(hint, hintParams);

        TextView arrow = new TextView(activity);
        arrow.setText("›");
        arrow.setTextColor(primary ? NAVY : WHITE);
        arrow.setTextSize(30);
        arrow.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        arrow.setGravity(Gravity.CENTER);
        row.addView(arrow, new LinearLayout.LayoutParams(dp(24), dp(46)));

        button.addView(row, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(72));
        params.bottomMargin = dp(11);
        page.addView(button, params);
        return button;
    }

    private void addInfo(String text) {
        TextView info = new TextView(activity);
        info.setText(text);
        info.setTextColor(Color.rgb(169, 194, 244));
        info.setTextSize(11);
        info.setGravity(Gravity.CENTER);
        info.setPadding(dp(8), dp(10), dp(8), dp(2));
        page.addView(info, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private void showMain() {
        beginPage("CLASSICMANIA  •  EDIÇÃO ANDROID", "SONIC MANIA", "ESCOLHA O QUE DESEJA FAZER");
        addGap(4);
        addActionButton("▶", "JOGAR", "Selecionar a pasta do jogo e iniciar", true, playAction);
        addActionButton("⚙", "OPÇÕES", "Ajustes de imagem, FPS e áudio", false, this::showOptions);
        addActionButton("★", "CRÉDITOS", "Projeto e informações", false, this::showCredits);
        addInfo("TOQUE EM UM BOTÃO PARA CONTINUAR");
    }

    private void showOptions() {
        beginPage("CLASSICMANIA  •  CONFIGURAÇÕES", "OPÇÕES", "AS ALTERAÇÕES SÃO SALVAS AUTOMATICAMENTE");

        boolean fps = prefs.getBoolean("fpsVisible", true);
        addActionButton("FPS", "CONTADOR DE FPS", onOff(fps),
                false, () -> {
                    prefs.edit().putBoolean("fpsVisible", !prefs.getBoolean("fpsVisible", true)).apply();
                    showOptions();
                });

        int cap = prefs.getInt("fpsLimit", 60);
        addActionButton("↻", "LIMITE DE FPS", fpsLabel(cap),
                false, () -> {
                    int current = prefs.getInt("fpsLimit", 60);
                    int next = current == 30 ? 60 : current == 60 ? 120 : current == 120 ? 0 : 30;
                    prefs.edit().putInt("fpsLimit", next).apply();
                    showOptions();
                });

        boolean crt = prefs.getBoolean("crt", true);
        addActionButton("TV", "FILTRO CRT", onOff(crt),
                false, () -> {
                    prefs.edit().putBoolean("crt", !prefs.getBoolean("crt", true)).apply();
                    showOptions();
                });

        boolean smooth = prefs.getBoolean("smooth", true);
        addActionButton("✦", "SUAVIZAÇÃO", onOff(smooth),
                false, () -> {
                    prefs.edit().putBoolean("smooth", !prefs.getBoolean("smooth", true)).apply();
                    showOptions();
                });

        int music = prefs.getInt("music", 70);
        addActionButton("♫", "VOLUME DA MÚSICA", music + "%",
                false, () -> {
                    prefs.edit().putInt("music", nextVolume(prefs.getInt("music", 70))).apply();
                    showOptions();
                });

        int sfx = prefs.getInt("sfx", 80);
        addActionButton("♪", "VOLUME DOS EFEITOS", sfx + "%",
                false, () -> {
                    prefs.edit().putInt("sfx", nextVolume(prefs.getInt("sfx", 80))).apply();
                    showOptions();
                });

        addActionButton("↺", "RESTAURAR PADRÕES", "Voltar às configurações iniciais",
                false, () -> {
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

        addActionButton("←", "VOLTAR", "Retornar ao menu principal", false, this::showMain);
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
        beginPage("CLASSICMANIA  •  CRÉDITOS", "CRÉDITOS", "UM PROJETO FEITO PARA ANDROID");

        LinearLayout profile = new LinearLayout(activity);
        profile.setOrientation(LinearLayout.VERTICAL);
        profile.setGravity(Gravity.CENTER);
        profile.setPadding(dp(18), dp(18), dp(18), dp(18));
        profile.setBackground(rounded(Color.rgb(13, 43, 109),
                Color.argb(150, 143, 184, 255), 20));
        LinearLayout.LayoutParams profileParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        profileParams.bottomMargin = dp(15);
        page.addView(profile, profileParams);

        FrameLayout avatarFrame = new FrameLayout(activity);
        GradientDrawable avatarCircle = new GradientDrawable();
        avatarCircle.setShape(GradientDrawable.OVAL);
        avatarCircle.setColor(BLUE);
        avatarCircle.setStroke(dp(4), YELLOW);
        avatarFrame.setBackground(avatarCircle);
        avatarFrame.setClipToOutline(true);
        avatarFrame.setClickable(true);
        avatarFrame.setFocusable(true);
        avatarFrame.setContentDescription("Abrir perfil GitHub de xevent38");
        avatarFrame.setOnClickListener(view -> openGitHub());

        TextView fallback = new TextView(activity);
        fallback.setText("X");
        fallback.setTextColor(WHITE);
        fallback.setTextSize(42);
        fallback.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        fallback.setGravity(Gravity.CENTER);
        avatarFrame.addView(fallback, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        ImageView avatar = new ImageView(activity);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatar.setBackground(avatarCircle);
        avatar.setClipToOutline(true);
        avatar.setOnClickListener(view -> openGitHub());
        avatarFrame.addView(avatar, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams avatarParams = new LinearLayout.LayoutParams(dp(118), dp(118));
        avatarParams.bottomMargin = dp(13);
        profile.addView(avatarFrame, avatarParams);

        TextView user = new TextView(activity);
        user.setText("xevent38");
        user.setTextColor(WHITE);
        user.setTextSize(24);
        user.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        user.setGravity(Gravity.CENTER);
        profile.addView(user);

        TextView credit = new TextView(activity);
        credit.setText("FEITO COM CHATGPT");
        credit.setTextColor(YELLOW);
        credit.setTextSize(13);
        credit.setLetterSpacing(0.08f);
        credit.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        credit.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams creditParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        creditParams.topMargin = dp(7);
        profile.addView(credit, creditParams);

        TextView tapHint = new TextView(activity);
        tapHint.setText("TOQUE NA FOTO PARA ABRIR O GITHUB");
        tapHint.setTextColor(Color.rgb(190, 214, 255));
        tapHint.setTextSize(10);
        tapHint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tapHintParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tapHintParams.topMargin = dp(10);
        profile.addView(tapHint, tapHintParams);

        loadAvatar(avatar, fallback);
        addActionButton("GH", "ABRIR GITHUB", "Visitar github.com/xevent38",
                true, this::openGitHub);
        addActionButton("←", "VOLTAR", "Retornar ao menu principal",
                false, this::showMain);
    }

    private void loadAvatar(ImageView image, TextView fallback) {
        Thread loader = new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(GITHUB_AVATAR).openConnection();
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(5000);
                connection.setUseCaches(true);
                connection.setInstanceFollowRedirects(true);
                Bitmap bitmap = BitmapFactory.decodeStream(connection.getInputStream());
                if (bitmap != null) {
                    activity.runOnUiThread(() -> {
                        image.setImageBitmap(bitmap);
                        fallback.setVisibility(View.GONE);
                    });
                }
            } catch (Exception ignored) {
                // The X placeholder remains visible when the phone is offline.
            } finally {
                if (connection != null) connection.disconnect();
            }
        }, "ClassicMania-GitHub-Avatar");
        loader.setDaemon(true);
        loader.start();
    }

    private void openGitHub() {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_PROFILE)));
        } catch (Exception ignored) {
            // Keep the menu usable even when no browser is installed.
        }
    }

    /** Decorative background: drawn natively, without HTML or downloaded assets. */
    private static final class BackdropView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        BackdropView(Activity activity) {
            super(activity);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth();
            float height = getHeight();

            paint.setShader(new LinearGradient(0, 0, width, height,
                    new int[]{Color.rgb(8, 35, 116), NAVY, Color.rgb(3, 10, 38)},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, width, height, paint);
            paint.setShader(null);

            paint.setColor(Color.argb(22, 105, 162, 255));
            canvas.drawCircle(width * 0.12f, height * 0.22f, Math.max(width, height) * 0.25f, paint);
            canvas.drawCircle(width * 0.91f, height * 0.82f, Math.max(width, height) * 0.30f, paint);

            canvas.save();
            canvas.rotate(-17, width * 0.5f, height * 0.5f);
            paint.setColor(Color.argb(35, 255, 211, 42));
            canvas.drawRect(-width, height * 0.13f, width * 1.8f, height * 0.17f, paint);
            paint.setColor(Color.argb(24, 226, 54, 47));
            canvas.drawRect(-width, height * 0.18f, width * 1.8f, height * 0.205f, paint);
            paint.setColor(Color.argb(16, 255, 255, 255));
            for (int i = -5; i < 15; i++) {
                float x = i * dpForBackdrop(42);
                canvas.drawRect(x, -height, x + dpForBackdrop(1), height * 2, paint);
            }
            canvas.restore();
        }

        private float dpForBackdrop(float value) {
            return value * getResources().getDisplayMetrics().density;
        }
    }
}

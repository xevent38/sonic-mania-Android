package org.rems.rsdkv5;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.net.Uri;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Thin Android adapter. The menu UI and behavior are entirely C++ in
 * ClassicMenuNative.cpp; this View only forwards Canvas, touch and keyboard.
 */
public final class ClassicMenu extends View {
    private static final String PREFS = "classicmania_options";
    private static final String GITHUB = "https://github.com/xevent38";
    private static final int ACTION_START_GAME = 1;
    private static final int ACTION_OPEN_GITHUB = 2;
    private static final int[] DEFAULT_KEYS = {0x26,0x28,0x25,0x27,0x5A,0x58,0x0D};

    private static native long nativeCreate();
    private static native void nativeDestroy(long handle);
    private static native void nativeDraw(long handle, Canvas canvas, int width, int height, long timeMs);
    private static native int nativeTouch(long handle, int action, float x, float y);
    private static native int nativeKey(long handle, int keyCode);
    private static native String nativeSettings(long handle);
    private static native boolean nativeGetFPSVisible(long handle);
    private static native void nativeSetSettings(long handle, boolean fps, int cap, int scale,
            boolean crt, int pixel, boolean smooth, int music, int sfx, int[] keys,
            int language, int buttonTheme, int controlSize, int padX, int padY,
            int buttonsX, int buttonsY, boolean joystick, int fpsColor,
            boolean menuMusic, int textSize);
    private static native void nativeSetAvatar(long handle, Bitmap bitmap);

    private final Activity activity;
    private final Runnable playAction;
    private final SharedPreferences prefs;
    private final long nativeHandle;
    private boolean destroyed=false;
    private final Handler audioHandler=new Handler(Looper.getMainLooper());
    private SoundPool menuClickPool;
    private int menuClickSoundId=0;
    private boolean menuClickReady=false;
    private MediaPlayer menuMusicPlayer;
    private boolean menuAttached=false;
    private boolean menuMusicPrepared=false;
    private boolean gameLaunchRequested=false;
    private final Runnable releaseAudioRunnable=this::releaseMenuAudio;

    public ClassicMenu(Activity activity, Runnable playAction) {
        super(activity);
        this.activity=activity; this.playAction=playAction;
        prefs=activity.getSharedPreferences(PREFS,Activity.MODE_PRIVATE);

        // RSDK's static initializer loads libRetroEngine, which contains the menu C++.
        try { Class.forName("org.rems.rsdkv5.RSDK",true,activity.getClassLoader()); }
        catch(ClassNotFoundException ex){ throw new IllegalStateException("RSDK class not found",ex); }

        nativeHandle=nativeCreate();
        loadSettings();
        initializeMenuAudio();
        setFocusable(true);setFocusableInTouchMode(true);
        setLayerType(View.LAYER_TYPE_HARDWARE,null);
        setContentDescription("Menu do Sonic Mania");
        loadAvatar();
    }

    private int normalizeRefreshPreference(int requested) {
        if (requested <= 0 || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.M)
            return requested;
        android.view.Display display = activity.getWindowManager().getDefaultDisplay();
        android.view.Display.Mode[] modes = display.getSupportedModes();
        if (modes == null || modes.length == 0) return Math.round(display.getRefreshRate());
        float bestAtOrBelow = -1.0f;
        float bestAbove = Float.MAX_VALUE;
        for (android.view.Display.Mode mode : modes) {
            float rate = mode.getRefreshRate();
            if (rate <= requested + 0.5f && rate > bestAtOrBelow) bestAtOrBelow = rate;
            else if (rate > requested + 0.5f && rate < bestAbove) bestAbove = rate;
        }
        float supported = bestAtOrBelow > 0.0f ? bestAtOrBelow
                : (bestAbove < Float.MAX_VALUE ? bestAbove : display.getRefreshRate());
        return Math.round(supported);
    }

    private int normalizeRenderScale(int requested) {
        int[] values={50,75,100,125,150,175,200};
        int best=100, distance=Integer.MAX_VALUE;
        for(int value:values){int d=Math.abs(value-requested);if(d<distance){best=value;distance=d;}}
        return best;
    }

    private void loadSettings() {
        int[] keys=new int[7];
        for(int i=0;i<7;i++)keys[i]=prefs.getInt("key_"+i,DEFAULT_KEYS[i]);
        int storedRate=prefs.getInt("fpsLimit",0);
        int supportedRate=normalizeRefreshPreference(storedRate);
        if(storedRate>0 && storedRate!=supportedRate)
            prefs.edit().putInt("fpsLimit",supportedRate).commit();
        int renderScale=normalizeRenderScale(prefs.getInt("renderScale",100));
        nativeSetSettings(nativeHandle,prefs.getBoolean("fpsVisible",true),
                supportedRate,renderScale,prefs.getBoolean("crt",true),
                prefs.getInt("pixelSize",48),prefs.getBoolean("smooth",true),
                prefs.getInt("music",70),prefs.getInt("sfx",80),keys,
                prefs.getInt("language",0),prefs.getInt("buttonTheme",0),prefs.getInt("controlSize",100),
                prefs.getInt("padX",0),prefs.getInt("padY",0),prefs.getInt("buttonsX",0),prefs.getInt("buttonsY",0),
                prefs.getBoolean("joystick",false),prefs.getInt("fpsColor",0),
                prefs.getBoolean("menuMusicEnabled",true),prefs.getInt("textSize",100));
    }

    private void saveSettings() {
        if(destroyed)return;
        // Save this toggle from the native state directly. It must not depend on
        // parsing the optional JSON snapshot used by the other settings.
        boolean fpsVisible=nativeGetFPSVisible(nativeHandle);
        prefs.edit().putBoolean("fpsVisible",fpsVisible).commit();
        try {
            JSONObject j=new JSONObject(nativeSettings(nativeHandle));
            SharedPreferences.Editor e=prefs.edit();
            e.putInt("fpsLimit",j.optInt("cap",0));
            e.putInt("renderScale",j.optInt("scale",100));
            e.putBoolean("crt",j.optBoolean("crt",true));
            e.putInt("pixelSize",j.optInt("px",48));
            e.putBoolean("smooth",j.optBoolean("smooth",true));
            e.putInt("music",j.optInt("music",70));e.putInt("sfx",j.optInt("sfx",80));
            e.putInt("language",j.optInt("language",0));
            e.putInt("buttonTheme",j.optInt("buttonTheme",0));e.putInt("controlSize",j.optInt("controlSize",100));
            e.putInt("padX",j.optInt("padX",0));e.putInt("padY",j.optInt("padY",0));
            e.putInt("buttonsX",j.optInt("buttonsX",0));e.putInt("buttonsY",j.optInt("buttonsY",0));
            e.putBoolean("joystick",j.optBoolean("joystick",false));e.putInt("fpsColor",j.optInt("fpsColor",0));
            e.putBoolean("menuMusicEnabled",j.optBoolean("menuMusic",true));e.putInt("textSize",j.optInt("textSize",100));
            JSONArray a=j.optJSONArray("keys");
            if(a!=null)for(int i=0;i<Math.min(7,a.length());i++)e.putInt("key_"+i,a.optInt(i,DEFAULT_KEYS[i]));
            e.commit();
            applyMenuMusicVolume();
        } catch(JSONException|RuntimeException ignored) {
            // FPS visibility was already committed above and remains reliable.
        }
    }

    public boolean isFPSVisible() {
        if (destroyed) return prefs.getBoolean("fpsVisible", true);
        boolean visible = nativeGetFPSVisible(nativeHandle);
        prefs.edit().putBoolean("fpsVisible", visible).commit();
        return visible;
    }


    private void applyMenuMusicVolume() {
        if(menuMusicPlayer==null)return;
        boolean enabled=prefs.getBoolean("menuMusicEnabled",true);
        float volume=enabled?Math.max(0,Math.min(100,prefs.getInt("music",70)))/100.0f:0.0f;
        try{menuMusicPlayer.setVolume(volume,volume);}catch(IllegalStateException ignored){}
    }

    private void initializeMenuAudio() {
        AudioAttributes sfxAttributes=new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        menuClickPool=new SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(sfxAttributes)
                .build();
        menuClickPool.setOnLoadCompleteListener((pool,sampleId,status)->{
            if(sampleId==menuClickSoundId && status==0)menuClickReady=true;
        });
        try(AssetFileDescriptor click=activity.getAssets().openFd("classicmania/menu_click.mp3")){
            menuClickSoundId=menuClickPool.load(click,1);
        }catch(IOException|IllegalStateException ex){
            menuClickPool.release();
            menuClickPool=null;
        }

        try{
            MediaPlayer player=new MediaPlayer();
            menuMusicPlayer=player;
            AudioAttributes musicAttributes=new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
            player.setAudioAttributes(musicAttributes);
            try(AssetFileDescriptor music=activity.getAssets().openFd("classicmania/menu_background.mp3")){
                player.setDataSource(music.getFileDescriptor(),music.getStartOffset(),music.getLength());
            }
            boolean enabled=prefs.getBoolean("menuMusicEnabled",true);
            float volume=enabled?Math.max(0,Math.min(100,prefs.getInt("music",70)))/100.0f:0.0f;
            player.setVolume(volume,volume);
            player.setLooping(true);
            player.setOnPreparedListener(mp->{
                menuMusicPrepared=true;
                startMenuMusicIfReady();
            });
            player.setOnErrorListener((mp,what,extra)->{
                menuMusicPrepared=false;
                return true;
            });
            player.prepareAsync();
        }catch(IOException|IllegalArgumentException|IllegalStateException ex){
            if(menuMusicPlayer!=null){
                try{menuMusicPlayer.release();}catch(Exception ignored){}
                menuMusicPlayer=null;
            }
        }
    }

    private void playMenuClick() {
        if(menuClickPool==null || !menuClickReady || menuClickSoundId==0)return;
        float volume=Math.max(0,Math.min(100,prefs.getInt("sfx",80)))/100.0f;
        if(volume>0)menuClickPool.play(menuClickSoundId,volume,volume,1,0,1.0f);
    }

    private void startMenuMusicIfReady() {
        if(!menuAttached || destroyed || gameLaunchRequested || !menuMusicPrepared
                || menuMusicPlayer==null)return;
        try{if(!menuMusicPlayer.isPlaying())menuMusicPlayer.start();}
        catch(IllegalStateException ignored){}
    }

    private void stopMenuMusic() {
        if(menuMusicPlayer==null)return;
        try{if(menuMusicPlayer.isPlaying())menuMusicPlayer.pause();}
        catch(IllegalStateException ignored){}
    }

    private void releaseMenuAudio() {
        menuMusicPrepared=false;
        if(menuMusicPlayer!=null){
            try{menuMusicPlayer.stop();}catch(IllegalStateException ignored){}
            menuMusicPlayer.release();
            menuMusicPlayer=null;
        }
        if(menuClickPool!=null){
            menuClickPool.release();
            menuClickPool=null;
        }
        menuClickReady=false;
    }

    private void loadAvatar() {
        Thread t=new Thread(()->{
            HttpURLConnection con=null;
            try {
                con=(HttpURLConnection)new URL("https://github.com/xevent38.png?size=256").openConnection();
                con.setConnectTimeout(5000);con.setReadTimeout(5000);con.setInstanceFollowRedirects(true);
                try(InputStream in=con.getInputStream()){
                    Bitmap b=BitmapFactory.decodeStream(in);
                    if(b!=null&&!destroyed)post(()->{
                        if(!destroyed){nativeSetAvatar(nativeHandle,b);invalidate();}
                        else b.recycle();
                    });
                }
            } catch(Exception ignored) { }
            finally {if(con!=null)con.disconnect();}
        },"ClassicMania-GitHub-Avatar");
        t.setDaemon(true);t.start();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        menuAttached=true;
        audioHandler.removeCallbacks(releaseAudioRunnable);
        startMenuMusicIfReady();
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if(!destroyed){nativeDraw(nativeHandle,c,getWidth(),getHeight(),android.os.SystemClock.uptimeMillis());postInvalidateOnAnimation();}
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if(destroyed)return false;
        int masked=e.getActionMasked();
        if(masked==MotionEvent.ACTION_DOWN||masked==MotionEvent.ACTION_POINTER_DOWN){
            int index=e.getActionIndex();
            nativeTouch(nativeHandle,0,e.getX(index),e.getY(index));
            return true;
        }
        if(masked==MotionEvent.ACTION_MOVE){
            nativeTouch(nativeHandle,2,e.getX(0),e.getY(0));
            invalidate();
            return true;
        }
        if(masked==MotionEvent.ACTION_UP||masked==MotionEvent.ACTION_POINTER_UP){
            int index=e.getActionIndex();
            int action=nativeTouch(nativeHandle,1,e.getX(index),e.getY(index));
            if(action>=0){
                playMenuClick();
                saveSettings();
                runAction(action);
            }
            invalidate();
        }
        return true;
    }

    @Override public boolean onKeyDown(int keyCode,KeyEvent event) {
        if(destroyed)return false;
        int code=toVirtualKey(keyCode,event);
        if(code!=0){
            int action=nativeKey(nativeHandle,code);
            playMenuClick();
            saveSettings();runAction(action);invalidate();return true;
        }
        return super.onKeyDown(keyCode,event);
    }

    private int toVirtualKey(int keyCode,KeyEvent event) {
        switch(keyCode){
            case KeyEvent.KEYCODE_DPAD_UP:return 0x26;
            case KeyEvent.KEYCODE_DPAD_DOWN:return 0x28;
            case KeyEvent.KEYCODE_DPAD_LEFT:return 0x25;
            case KeyEvent.KEYCODE_DPAD_RIGHT:return 0x27;
            case KeyEvent.KEYCODE_ENTER:case KeyEvent.KEYCODE_NUMPAD_ENTER:return 0x0D;
            case KeyEvent.KEYCODE_ESCAPE:case KeyEvent.KEYCODE_BACK:return 0x1B;
            case KeyEvent.KEYCODE_SPACE:return 0x20;
            case KeyEvent.KEYCODE_TAB:return 0x09;
            case KeyEvent.KEYCODE_DEL:return 0x08;
            default:
                if(keyCode>=KeyEvent.KEYCODE_A&&keyCode<=KeyEvent.KEYCODE_Z)return 'A'+keyCode-KeyEvent.KEYCODE_A;
                if(keyCode>=KeyEvent.KEYCODE_0&&keyCode<=KeyEvent.KEYCODE_9)return '0'+keyCode-KeyEvent.KEYCODE_0;
                int u=event.getUnicodeChar();return u>0&&u<128?Character.toUpperCase((char)u):0;
        }
    }

    private void runAction(int action) {
        if(action==ACTION_START_GAME){
            if(!gameLaunchRequested){
                gameLaunchRequested=true;
                stopMenuMusic();
                // Let the menu click sound be heard before replacing the menu Activity.
                audioHandler.postDelayed(()->{if(playAction!=null)playAction.run();},260);
            }
        }
        else if(action==ACTION_OPEN_GITHUB){
            try{activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(GITHUB)));}
            catch(Exception ignored){}
        }
    }

    @Override protected void onDetachedFromWindow() {
        menuAttached=false;
        stopMenuMusic();
        audioHandler.removeCallbacks(releaseAudioRunnable);
        audioHandler.postDelayed(releaseAudioRunnable,650);
        // Safety net: persist the final option state before the native menu
        // goes away, even if the last change did not come through touch/keys.
        if(!destroyed){saveSettings();destroyed=true;nativeDestroy(nativeHandle);}
        super.onDetachedFromWindow();
    }
}

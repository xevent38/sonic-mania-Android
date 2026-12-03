package org.rems.rsdkv5;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import java.util.HashMap;
import java.util.Map;

/** Xbox-style touch pad with the D-pad, LB/RB, ABXY, START and native corner FPS HUD. */
public final class VirtualControlsView extends View {
    private static final int UP=0x26, DOWN=0x28, LEFT=0x25, RIGHT=0x27;
    private static final int ENTER=0x0D, A=0x41, S=0x53, Q=0x51, H=0x48, C=0x43, Z=0x5A;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint modsPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<Integer,Integer> pointerKeys=new HashMap<>();
    private final Map<Integer,Integer> keyCounts=new HashMap<>();
    private int modsPointer=-1;
    private final SharedPreferences fpsPrefs;
    private boolean fpsEnabled=true;
    private int fpsValue=0;
    private final SharedPreferences.OnSharedPreferenceChangeListener fpsPreferenceListener=(shared,key)->{
        if("fpsVisible".equals(key)){
            fpsEnabled=shared.getBoolean("fpsVisible",true);
            if(!fpsEnabled)fpsValue=0;
            postInvalidate();
        }
    };
    private final Handler fpsHandler=new Handler(Looper.getMainLooper());
    private final Runnable fpsRefresh=new Runnable() {
        @Override public void run() {
            boolean savedVisibility = fpsPrefs.getBoolean("fpsVisible",true);
            if (savedVisibility != fpsEnabled) {
                fpsEnabled = savedVisibility;
                if (!fpsEnabled) fpsValue = 0;
            }
            if (fpsEnabled) {
                try { fpsValue=RSDK.nativeGetFPS(); }
                catch (UnsatisfiedLinkError ignored) { fpsValue=0; }
            }
            postInvalidate();
            fpsHandler.postDelayed(this,100);
        }
    };
    private final Handler modsHandler=new Handler(Looper.getMainLooper());
    private final Runnable releaseEscape=()->RSDK.nativeOnVirtualKey(0x1B,false);

    public void setFpsEnabled(boolean enabled) {
        fpsEnabled=enabled;
        fpsPrefs.edit().putBoolean("fpsVisible",enabled).commit();
        if (!enabled) fpsValue=0;
        else {
            try { fpsValue=RSDK.nativeGetFPS(); }
            catch (UnsatisfiedLinkError ignored) { fpsValue=0; }
        }
        postInvalidate();
    }

    public VirtualControlsView(Context context) {
        super(context);
        setClickable(true);
        setFocusable(false);
        fpsPrefs=context.getSharedPreferences("classicmania_options",Context.MODE_PRIVATE);
        fpsEnabled=fpsPrefs.getBoolean("fpsVisible",true);
        setLayerType(View.LAYER_TYPE_SOFTWARE,null);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
    }

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        fpsPrefs.registerOnSharedPreferenceChangeListener(fpsPreferenceListener);
        fpsEnabled=fpsPrefs.getBoolean("fpsVisible",true);
        fpsHandler.removeCallbacks(fpsRefresh);
        fpsHandler.post(fpsRefresh);
    }
    @Override protected void onDetachedFromWindow(){
        fpsHandler.removeCallbacks(fpsRefresh);
        fpsPrefs.unregisterOnSharedPreferenceChangeListener(fpsPreferenceListener);
        super.onDetachedFromWindow();
    }
    private float u(){return Math.min(getWidth(),getHeight());}
    private void circle(Canvas c,float x,float y,float r,String label,int color){
        paint.setColor(0x99505050); c.drawCircle(x,y,r*1.13f,paint);
        paint.setColor(color); c.drawCircle(x,y,r*.94f,paint);
        paint.setColor(0xff202020); paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(r*.85f); c.drawText(label,x,y+r*.29f,paint);
    }
    private void pill(Canvas c,float x,float y,float w,float h,String label){
        paint.setColor(0x99505050); c.drawRoundRect(x-w/2,y-h/2,x+w/2,y+h/2,h/2,h/2,paint);
        paint.setColor(0xddeeeeee); c.drawRoundRect(x-w/2+3,y-h/2+3,x+w/2-3,y+h/2-3,h/2,h/2,paint);
        paint.setColor(0xff202020); paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(h*.48f); c.drawText(label,x,y+h*.17f,paint);
    }
    /** Large yellow in-game FPS badge matching the supplied reference image. */
    private void fpsBadge(Canvas c,float w,float h){
        // Read the persisted value at draw time too; do not depend only on a cached flag.
        boolean savedVisibility=fpsPrefs.getBoolean("fpsVisible",true);
        if(savedVisibility!=fpsEnabled){
            fpsEnabled=savedVisibility;
            if(!fpsEnabled)fpsValue=0;
        }
        if(!savedVisibility)return;
        String label="FPS "+fpsValue;
        paint.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
        paint.setTextAlign(Paint.Align.LEFT);
        float textSize=Math.max(28f,u()*.075f);
        paint.setTextSize(textSize);
        float left=w*.025f,top=h*.035f,padX=textSize*.22f,padY=textSize*.15f;
        float textWidth=paint.measureText(label);
        paint.setColor(0xcc061746);
        c.drawRoundRect(left,top,left+textWidth+padX*2,top+textSize+padY*2,
                textSize*.10f,textSize*.10f,paint);
        paint.setColor(0xffffd21f);
        paint.setShadowLayer(3f,1f,2f,0xff00102f);
        c.drawText(label,left+padX,top+textSize+padY*.55f,paint);
        paint.clearShadowLayer();
        paint.setTextAlign(Paint.Align.CENTER);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        boolean savedVisibility=fpsPrefs.getBoolean("fpsVisible",true);
        if(savedVisibility!=fpsEnabled){
            fpsEnabled=savedVisibility;
            if(!fpsEnabled)fpsValue=0;
            else {
                try { fpsValue=RSDK.nativeGetFPS(); }
                catch(UnsatisfiedLinkError ignored) { fpsValue=0; }
            }
        }
        float w=getWidth(),h=getHeight(),r=u()*.072f,dx=w*.14f,dy=h*.715f;
        paint.setColor(0x77505050); c.drawCircle(dx,dy,r*2.15f,paint);
        paint.setColor(0xbbeeeeee);
        c.drawRoundRect(dx-r*.40f,dy-r*1.9f,dx+r*.40f,dy+r*1.9f,r*.16f,r*.16f,paint);
        c.drawRoundRect(dx-r*1.9f,dy-r*.40f,dx+r*1.9f,dy+r*.40f,r*.16f,r*.16f,paint);
        paint.setColor(0xccffffff); c.drawCircle(dx,dy,r*.38f,paint);

        // Dedicated MODS button opens the engine's native Retro Engine Dev Menu.
        modsPaint.setColor(0xcc101080);
        c.drawRoundRect(w*.435f,h*.025f,w*.565f,h*.095f,14,14,modsPaint);
        modsPaint.setColor(Color.WHITE);
        modsPaint.setTextAlign(Paint.Align.CENTER);
        modsPaint.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
        modsPaint.setTextSize(Math.max(18,u()*.032f));
        c.drawText("MODS",w*.5f,h*.071f,modsPaint);

        // The frame-rate badge stays in the upper-left corner during gameplay.
        fpsBadge(c,w,h);
        // Shoulder buttons from the reference layout.
        pill(c,w*.70f,h*.405f,w*.21f,h*.078f,"LB");
        pill(c,w*.96f,h*.405f,w*.21f,h*.078f,"RB");

        // ABXY cluster, spaced down the right side like the supplied screenshot.
        float faceR=r*1.08f, faceX=w*.84f;
        circle(c,faceX,h*.535f,faceR,"Y",0xbbf5d86a);
        circle(c,w*.74f,h*.655f,faceR,"X",0xbb6aa7ee);
        circle(c,w*.94f,h*.655f,faceR,"B",0xbbdf7777);
        circle(c,faceX,h*.775f,faceR,"A",0xbb79c98a);

        // START stays mapped to Enter, larger and lower below ABXY.
        pill(c,w*.84f,h*.895f,w*.29f,h*.052f,"START");
    }

    private void pressKey(int key){
        int count=keyCounts.containsKey(key)?keyCounts.get(key):0;
        keyCounts.put(key,count+1);
        if(count==0) RSDK.nativeOnVirtualKey(key,true);
    }
    private void releaseKey(int key){
        Integer count=keyCounts.get(key);
        if(count==null)return;
        if(count<=1){keyCounts.remove(key);RSDK.nativeOnVirtualKey(key,false);}
        else keyCounts.put(key,count-1);
    }
    private void setPointerKey(int pointer,int key){
        Integer old=pointerKeys.get(pointer);
        if(old!=null&&old==key)return;
        if(old!=null)releaseKey(old);
        if(key==0)pointerKeys.remove(pointer);
        else {pointerKeys.put(pointer,key);pressKey(key);}
    }
    private int hit(float x,float y){
        float w=getWidth(),h=getHeight();
        if(w<=0||h<=0)return 0;
        float dx=x/w-.14f,dy=y/h-.715f;
        if((dx*dx)/(.10f*.10f)+(dy*dy)/(.17f*.17f)<=1.0f){
            if(Math.abs(dx)>.014f && Math.abs(dx)>Math.abs(dy)*.55f)return dx<0?LEFT:RIGHT;
            if(Math.abs(dy)>.022f)return dy<0?UP:DOWN;
            return 0;
        }
        if(in(x/w,y/h,.70f,.405f,.105f,.055f))return C; // LB
        if(in(x/w,y/h,.96f,.405f,.105f,.055f))return Z; // RB
        if(in(x/w,y/h,.84f,.535f,.065f,.085f))return H; // Y
        if(in(x/w,y/h,.74f,.655f,.065f,.085f))return Q; // X
        if(in(x/w,y/h,.94f,.655f,.065f,.085f))return S; // B
        if(in(x/w,y/h,.84f,.775f,.065f,.085f))return A; // A
        if(in(x/w,y/h,.84f,.895f,.16f,.045f))return ENTER; // START
        return 0;
    }
    private boolean in(float x,float y,float cx,float cy,float rx,float ry){
        float dx=(x-cx)/rx,dy=(y-cy)/ry;return dx*dx+dy*dy<=1.0f;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked(),index=e.getActionIndex();
        if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_POINTER_DOWN){
            float tx=e.getX(index),ty=e.getY(index);
            if(tx>getWidth()*.425f&&tx<getWidth()*.575f&&ty<getHeight()*.11f){
                modsPointer=e.getPointerId(index);
                modsHandler.removeCallbacks(releaseEscape);
                RSDK.nativeOnVirtualKey(0x1B,true);
                // Treat MODS as a real ESC key tap, even if the finger stays down.
                modsHandler.postDelayed(releaseEscape,120);
                return true;
            }
            int id=e.getPointerId(index);setPointerKey(id,hit(tx,ty));return true;
        }
        if(action==MotionEvent.ACTION_MOVE){
            for(int i=0;i<e.getPointerCount();i++){
                int pointer=e.getPointerId(i);
                if(pointer==modsPointer)continue;
                setPointerKey(pointer,hit(e.getX(i),e.getY(i)));
            }
            return true;
        }
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP){
            int id=e.getPointerId(index);
            if(id==modsPointer){modsHandler.removeCallbacks(releaseEscape);RSDK.nativeOnVirtualKey(0x1B,false);modsPointer=-1;}
            else setPointerKey(id,0);
            return true;
        }
        if(action==MotionEvent.ACTION_CANCEL){
            for(Integer id:new HashMap<>(pointerKeys).keySet())setPointerKey(id,0);
            if(modsPointer!=-1){modsHandler.removeCallbacks(releaseEscape);RSDK.nativeOnVirtualKey(0x1B,false);modsPointer=-1;}
            return true;
        }
        return true;
    }
}

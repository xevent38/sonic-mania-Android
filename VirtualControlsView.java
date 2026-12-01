package org.rems.rsdkv5;

import android.content.Context;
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

/** Xbox-style touch pad that sends real virtual keyboard events to RSDK. */
public final class VirtualControlsView extends View {
    private static final int UP=0x26, DOWN=0x28, LEFT=0x25, RIGHT=0x27;
    private static final int ENTER=0x0D, A=0x41, S=0x53, Q=0x51, H=0x48, C=0x43, Z=0x5A;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint modsPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<Integer,Integer> pointerKeys=new HashMap<>();
    private final Map<Integer,Integer> keyCounts=new HashMap<>();
    private int modsPointer=-1;
    private int menuPointer=-1;
    private int fpsPointer=-1;
    private boolean fpsEnabled=true;
    private int fpsValue=0;
    private final Handler fpsHandler=new Handler(Looper.getMainLooper());
    private final Runnable fpsRefresh=new Runnable() {
        @Override public void run() {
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
        setLayerType(View.LAYER_TYPE_SOFTWARE,null);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
    }

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        fpsHandler.removeCallbacks(fpsRefresh);
        fpsHandler.post(fpsRefresh);
    }
    @Override protected void onDetachedFromWindow(){
        fpsHandler.removeCallbacks(fpsRefresh);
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
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        float w=getWidth(),h=getHeight(),r=u()*.085f,dx=w*.14f,dy=h*.78f;
        paint.setColor(0x77505050); c.drawCircle(dx,dy,r*2.15f,paint);
        paint.setColor(0xbbeeeeee);
        c.drawRoundRect(dx-r*.40f,dy-r*1.9f,dx+r*.40f,dy+r*1.9f,r*.16f,r*.16f,paint);
        c.drawRoundRect(dx-r*1.9f,dy-r*.40f,dx+r*1.9f,dy+r*.40f,r*.16f,r*.16f,paint);
        paint.setColor(0xccffffff); c.drawCircle(dx,dy,r*.38f,paint);

        // MENU opens the integrated ClassicMania pause/options screen.
        modsPaint.setColor(0xcc101080);
        c.drawRoundRect(w*.055f,h*.025f,w*.245f,h*.095f,14,14,modsPaint);
        modsPaint.setColor(Color.WHITE);
        modsPaint.setTextAlign(Paint.Align.CENTER);
        modsPaint.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
        modsPaint.setTextSize(Math.max(18,u()*.032f));
        c.drawText("MENU",w*.15f,h*.071f,modsPaint);

        // Dedicated MODS button opens the engine's native Retro Engine Dev Menu.
        modsPaint.setColor(0xcc101080);
        c.drawRoundRect(w*.435f,h*.025f,w*.565f,h*.095f,14,14,modsPaint);
        modsPaint.setColor(Color.WHITE);
        modsPaint.setTextAlign(Paint.Align.CENTER);
        modsPaint.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
        modsPaint.setTextSize(Math.max(18,u()*.032f));
        c.drawText("MODS",w*.5f,h*.071f,modsPaint);

        // Real engine FPS is polled from the native game loop, not the screen refresh rate.
        if (fpsEnabled) pill(c,w*.855f,h*.045f,w*.25f,h*.06f,"FPS: "+fpsValue);
        pill(c,w*.855f,h*.135f,w*.25f,h*.06f,fpsEnabled?"FPS ON":"FPS OFF");

        // Restore ABXY to the original right-side cluster; D-pad remains on the left.
        float faceR=r*.88f, faceX=w*.87f;
        circle(c,faceX,h*.385f,faceR,"Y",0xbbf5d86a);
        circle(c,w*.80f,h*.505f,faceR,"X",0xbb6aa7ee);
        circle(c,w*.94f,h*.505f,faceR,"B",0xbbdf7777);
        circle(c,faceX,h*.625f,faceR,"A",0xbb79c98a);

        // Keep the original START control mapped to Enter.
        pill(c,w*.5f,h*.90f,w*.15f,h*.065f,"START");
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
        float dx=x/w-.14f,dy=y/h-.77f;
        if((dx*dx)/(.105f*.105f)+(dy*dy)/(.205f*.205f)<=1.0f){
            if(Math.abs(dx)>.018f && Math.abs(dx)>Math.abs(dy)*.55f)return dx<0?LEFT:RIGHT;
            if(Math.abs(dy)>.025f)return dy<0?UP:DOWN;
            return 0;
        }
        if(in(x/w,y/h,.87f,.385f,.065f,.075f))return H; // Y
        if(in(x/w,y/h,.80f,.505f,.065f,.075f))return Q; // X
        if(in(x/w,y/h,.94f,.505f,.065f,.075f))return S; // B
        if(in(x/w,y/h,.87f,.625f,.065f,.075f))return A; // A
        if(in(x/w,y/h,.5f,.90f,.15f,.09f))return ENTER; // START
        return 0;
    }
    private boolean in(float x,float y,float cx,float cy,float rx,float ry){
        float dx=(x-cx)/rx,dy=(y-cy)/ry;return dx*dx+dy*dy<=1.0f;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked(),index=e.getActionIndex();
        if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_POINTER_DOWN){
            float tx=e.getX(index),ty=e.getY(index);
            if(tx>getWidth()*.045f&&tx<getWidth()*.255f&&ty<getHeight()*.11f){
                menuPointer=e.getPointerId(index);
                if(getContext() instanceof RSDK) ((RSDK)getContext()).toggleClassicMenu();
                return true;
            }
            if(tx>getWidth()*.735f&&tx<getWidth()*.975f&&ty>getHeight()*.09f&&ty<getHeight()*.18f){
                fpsPointer=e.getPointerId(index);
                fpsEnabled=!fpsEnabled;
                if(!fpsEnabled) fpsValue=0;
                postInvalidate();
                return true;
            }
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
            for(int i=0;i<e.getPointerCount();i++)setPointerKey(e.getPointerId(i),hit(e.getX(i),e.getY(i)));
            return true;
        }
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP){
            int id=e.getPointerId(index);
            if(id==menuPointer){menuPointer=-1;}
            else if(id==fpsPointer){fpsPointer=-1;}
            else if(id==modsPointer){modsHandler.removeCallbacks(releaseEscape);RSDK.nativeOnVirtualKey(0x1B,false);modsPointer=-1;}
            else setPointerKey(id,0);
            return true;
        }
        if(action==MotionEvent.ACTION_CANCEL){
            for(Integer id:new HashMap<>(pointerKeys).keySet())setPointerKey(id,0);
            if(modsPointer!=-1){modsHandler.removeCallbacks(releaseEscape);RSDK.nativeOnVirtualKey(0x1B,false);modsPointer=-1;}
            fpsPointer=-1;
            menuPointer=-1;
            return true;
        }
        return true;
    }
}

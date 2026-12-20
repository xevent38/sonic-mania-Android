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
    private int buttonTheme=0, controlSize=100, padOffsetX=0, padOffsetY=0, buttonsOffsetX=0, buttonsOffsetY=0, fpsColor=0;
    private boolean joystickMode=false;
    private int joystickPointer=-1;
    private float joystickThumbX=0.0f, joystickThumbY=0.0f;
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
    private int clamp(int value,int min,int max){return Math.max(min,Math.min(max,value));}
    private void refreshControlSettings(){
        buttonTheme=clamp(fpsPrefs.getInt("buttonTheme",0),0,5);
        controlSize=clamp(fpsPrefs.getInt("controlSize",100),70,140);
        padOffsetX=clamp(fpsPrefs.getInt("padX",0),-12,12);
        padOffsetY=clamp(fpsPrefs.getInt("padY",0),-12,12);
        buttonsOffsetX=clamp(fpsPrefs.getInt("buttonsX",0),-12,12);
        buttonsOffsetY=clamp(fpsPrefs.getInt("buttonsY",0),-12,12);
        joystickMode=fpsPrefs.getBoolean("joystick",false);
        fpsColor=clamp(fpsPrefs.getInt("fpsColor",0),0,4);
    }
    private float controlScale(){return controlSize/100.0f;}
    private boolean isPadTouch(float x,float y){
        float w=getWidth(),h=getHeight(),factor=controlScale();
        if(w<=0||h<=0)return false;
        float dx=x/w-(.14f+padOffsetX/100.0f),dy=y/h-(.715f+padOffsetY/100.0f);
        float rx=.10f*factor,ry=.17f*factor;
        return (dx*dx)/(rx*rx)+(dy*dy)/(ry*ry)<=1.0f;
    }
    private void updateJoystickThumb(float x,float y){
        if(!joystickMode||getWidth()<=0||getHeight()<=0)return;
        float cx=getWidth()*(.14f+padOffsetX/100.0f),cy=getHeight()*(.715f+padOffsetY/100.0f);
        float radius=u()*.072f*controlScale()*1.05f;
        joystickThumbX=Math.max(-1.0f,Math.min(1.0f,(x-cx)/Math.max(1.0f,radius)));
        joystickThumbY=Math.max(-1.0f,Math.min(1.0f,(y-cy)/Math.max(1.0f,radius)));
        postInvalidate();
    }
    private int faceColor(int index){
        int[][] palettes={
            {0xfff5d86a,0xff6aa7ee,0xffdf7777,0xff79c98a},
            {0xff37a85b,0xffe5a3d7,0xffdd4b4b,0xff469ae0},
            {0xff55a9e9,0xffe8c94d,0xffe15b52,0xff6fca8c},
            {0xffff8b32,0xff38b3e6,0xffe84b45,0xff9eca3c},
            {0xff43b85b,0xfff3f3f3,0xffee4e46,0xff3988d3},
            {0xffe52521,0xff2b5ea7,0xffffd21f,0xff2ead33}
        };
        return palettes[buttonTheme][clamp(index,0,3)];
    }
    private int fpsTint(){
        int[] colors={0xffffd21f,0xff48a9ff,0xff59d67d,0xffff5555,0xffffffff};
        return colors[fpsColor];
    }
    private String faceLabel(int index){
        if(buttonTheme==1||buttonTheme==3){
            String[] labels={"△","□","○","×"};return labels[index];
        }
        if(buttonTheme==2||buttonTheme==5){String[] labels={"X","Y","A","B"};return labels[index];}
        String[] labels={"Y","X","B","A"};return labels[index];
    }
    private float u(){return Math.min(getWidth(),getHeight());}
    private void circle(Canvas c,float x,float y,float r,String label,int color){
        paint.setColor(0x99505050); c.drawCircle(x,y,r*1.13f,paint);
        paint.setColor(color); c.drawCircle(x,y,r*.94f,paint);
        paint.setColor(0xff202020); paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(r*.82f); c.drawText(label,x,y+r*.29f,paint);
    }
    private void pill(Canvas c,float x,float y,float w,float h,String label,int color,float textScale){
        paint.setColor(0x99505050); c.drawRoundRect(x-w/2,y-h/2,x+w/2,y+h/2,h/2,h/2,paint);
        paint.setColor(color); c.drawRoundRect(x-w/2+3,y-h/2+3,x+w/2-3,y+h/2-3,h/2,h/2,paint);
        paint.setColor(0xff202020); paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(h*.48f*textScale); c.drawText(label,x,y+h*.17f,paint);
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
        paint.setColor(fpsTint());
        paint.setShadowLayer(3f,1f,2f,0xff00102f);
        c.drawText(label,left+padX,top+textSize+padY*.55f,paint);
        paint.clearShadowLayer();
        paint.setTextAlign(Paint.Align.CENTER);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        refreshControlSettings();
        boolean savedVisibility=fpsPrefs.getBoolean("fpsVisible",true);
        if(savedVisibility!=fpsEnabled){fpsEnabled=savedVisibility;if(!fpsEnabled)fpsValue=0;else{try{fpsValue=RSDK.nativeGetFPS();}catch(UnsatisfiedLinkError ignored){fpsValue=0;}}}
        float w=getWidth(),h=getHeight(),factor=controlScale(),r=u()*.072f*factor;
        float dx=w*(.14f+padOffsetX/100.0f),dy=h*(.715f+padOffsetY/100.0f);
        int padPrimary=faceColor(0),padSecondary=faceColor(1),padThumb=faceColor(3);
        if(joystickMode){
            paint.setColor(0x99505050);c.drawCircle(dx,dy,r*2.25f,paint);
            paint.setColor(0xaa000000|(padSecondary&0x00ffffff));c.drawCircle(dx,dy,r*1.55f,paint);
            paint.setColor(0xdd000000|(padPrimary&0x00ffffff));c.drawCircle(dx,dy,r*.70f,paint);
            paint.setColor(padThumb);
            c.drawCircle(dx+joystickThumbX*r*1.05f,dy+joystickThumbY*r*1.05f,r*.43f,paint);
        }else{
            paint.setColor(0x77505050);c.drawCircle(dx,dy,r*2.15f,paint);
            paint.setColor(0xbb000000|(padPrimary&0x00ffffff));c.drawRoundRect(dx-r*.40f,dy-r*1.9f,dx+r*.40f,dy+r*1.9f,r*.16f,r*.16f,paint);
            c.drawRoundRect(dx-r*1.9f,dy-r*.40f,dx+r*1.9f,dy+r*.40f,r*.16f,r*.16f,paint);
            paint.setColor(padSecondary);c.drawCircle(dx,dy,r*.38f,paint);
        }

        modsPaint.setColor(0xcc101080);c.drawRoundRect(w*.435f,h*.025f,w*.565f,h*.095f,14,14,modsPaint);
        modsPaint.setColor(Color.WHITE);modsPaint.setTextAlign(Paint.Align.CENTER);
        modsPaint.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));modsPaint.setTextSize(Math.max(18,u()*.032f));
        c.drawText("MODS",w*.5f,h*.071f,modsPaint);
        fpsBadge(c,w,h);

        float ox=buttonsOffsetX/100.0f,oy=buttonsOffsetY/100.0f;
        float bx=w*(.84f+ox),by=h*(.535f+oy),faceR=r*1.08f;
        pill(c,w*(.70f+ox),h*(.405f+oy),w*.21f*factor,h*.078f*factor,"LB",faceColor(1),1.0f);
        pill(c,w*(.96f+ox),h*(.405f+oy),w*.21f*factor,h*.078f*factor,"RB",faceColor(2),1.0f);
        circle(c,bx,by,faceR,faceLabel(0),faceColor(0));
        circle(c,w*(.74f+ox),h*(.655f+oy),faceR,faceLabel(1),faceColor(1));
        circle(c,w*(.94f+ox),h*(.655f+oy),faceR,faceLabel(2),faceColor(2));
        circle(c,bx,h*(.775f+oy),faceR,faceLabel(3),faceColor(3));
        pill(c,w*(.84f+ox),h*(.895f+oy),w*.29f*factor,h*.052f*factor,"START",faceColor(0),1.0f);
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
        refreshControlSettings();
        float w=getWidth(),h=getHeight(),factor=controlScale();
        if(w<=0||h<=0)return 0;
        float dx=x/w-(.14f+padOffsetX/100.0f),dy=y/h-(.715f+padOffsetY/100.0f);
        float rx=.10f*factor,ry=.17f*factor;
        if((dx*dx)/(rx*rx)+(dy*dy)/(ry*ry)<=1.0f){
            if(Math.abs(dx)>.014f*factor&&Math.abs(dx)>Math.abs(dy)*.55f)return dx<0?LEFT:RIGHT;
            if(Math.abs(dy)>.022f*factor)return dy<0?UP:DOWN;
            return 0;
        }
        float ox=buttonsOffsetX/100.0f,oy=buttonsOffsetY/100.0f;
        if(in(x/w,y/h,.70f+ox,.405f+oy,.105f*factor,.055f*factor))return C;
        if(in(x/w,y/h,.96f+ox,.405f+oy,.105f*factor,.055f*factor))return Z;
        if(in(x/w,y/h,.84f+ox,.535f+oy,.065f*factor,.085f*factor))return H;
        if(in(x/w,y/h,.74f+ox,.655f+oy,.065f*factor,.085f*factor))return Q;
        if(in(x/w,y/h,.94f+ox,.655f+oy,.065f*factor,.085f*factor))return S;
        if(in(x/w,y/h,.84f+ox,.775f+oy,.065f*factor,.085f*factor))return A;
        if(in(x/w,y/h,.84f+ox,.895f+oy,.16f*factor,.045f*factor))return ENTER;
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
            int id=e.getPointerId(index);
            refreshControlSettings();
            int key=hit(tx,ty);
            if(joystickMode&&joystickPointer==-1&&isPadTouch(tx,ty)){joystickPointer=id;updateJoystickThumb(tx,ty);}
            setPointerKey(id,key);return true;
        }
        if(action==MotionEvent.ACTION_MOVE){
            for(int i=0;i<e.getPointerCount();i++){
                int pointer=e.getPointerId(i);
                if(pointer==modsPointer)continue;
                if(pointer==joystickPointer)updateJoystickThumb(e.getX(i),e.getY(i));
                setPointerKey(pointer,hit(e.getX(i),e.getY(i)));
            }
            return true;
        }
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP){
            int id=e.getPointerId(index);
            if(id==modsPointer){modsHandler.removeCallbacks(releaseEscape);RSDK.nativeOnVirtualKey(0x1B,false);modsPointer=-1;}
            else setPointerKey(id,0);
            if(id==joystickPointer){joystickPointer=-1;joystickThumbX=0;joystickThumbY=0;postInvalidate();}
            return true;
        }
        if(action==MotionEvent.ACTION_CANCEL){
            for(Integer id:new HashMap<>(pointerKeys).keySet())setPointerKey(id,0);
            if(modsPointer!=-1){modsHandler.removeCallbacks(releaseEscape);RSDK.nativeOnVirtualKey(0x1B,false);modsPointer=-1;}
            joystickPointer=-1;joystickThumbX=0;joystickThumbY=0;postInvalidate();
            return true;
        }
        return true;
    }
}

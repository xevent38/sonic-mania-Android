package org.rems.rsdkv5;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import java.util.HashMap;
import java.util.Map;

/** On-screen controls built into the Android activity; no game mod is required. */
public final class VirtualControlsView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<Integer, Integer> pointerKeys = new HashMap<>();
    private final Map<Integer, Integer> pointerNativeIds = new HashMap<>();
    private static final int LEFT = KeyEvent.KEYCODE_DPAD_LEFT;
    private static final int RIGHT = KeyEvent.KEYCODE_DPAD_RIGHT;
    private static final int UP = KeyEvent.KEYCODE_DPAD_UP;
    private static final int DOWN = KeyEvent.KEYCODE_DPAD_DOWN;

    public VirtualControlsView(Context context) {
        super(context);
        setClickable(true);
        setFocusable(false);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    }

    private float radius() { return Math.min(getWidth(), getHeight()) * 0.075f; }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight(), r = radius();
        drawPad(canvas, w * .18f, h * .78f, r * 1.9f);
        drawButton(canvas, w * .82f, h * .76f, r, "A");
        drawButton(canvas, w * .68f, h * .88f, r, "B");
        drawButton(canvas, w * .94f, h * .88f, r, "C");
    }

    private void drawPad(Canvas c, float x, float y, float r) {
        paint.setColor(0x66505050); c.drawCircle(x, y, r, paint);
        paint.setColor(0x99eeeeee);
        c.drawRoundRect(x-r*.28f, y-r*.92f, x+r*.28f, y+r*.92f, r*.12f, r*.12f, paint);
        c.drawRoundRect(x-r*.92f, y-r*.28f, x+r*.92f, y+r*.28f, r*.12f, r*.12f, paint);
        paint.setColor(0x99ffffff); c.drawCircle(x, y, r*.22f, paint);
    }

    private void drawButton(Canvas c, float x, float y, float r, String label) {
        paint.setColor(0x88606060); c.drawCircle(x, y, r*1.08f, paint);
        paint.setColor(0xbbf4f4f4); c.drawCircle(x, y, r*.88f, paint);
        paint.setColor(0xff202020); paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(r*.78f); c.drawText(label, x, y+r*.27f, paint);
    }

    private int hit(float x, float y) {
        float w=getWidth(), h=getHeight(), r=radius();
        float dx=x-w*.18f, dy=y-h*.78f, pad=r*1.9f;
        if (Math.hypot(dx,dy) <= pad) {
            if (Math.abs(dx) > Math.abs(dy)) return dx < 0 ? LEFT : RIGHT;
            return dy < 0 ? UP : DOWN;
        }
        if (near(x,y,w*.82f,h*.76f,r*1.12f)) return KeyEvent.KEYCODE_Z;
        if (near(x,y,w*.68f,h*.88f,r*1.12f)) return KeyEvent.KEYCODE_X;
        if (near(x,y,w*.94f,h*.88f,r*1.12f)) return KeyEvent.KEYCODE_C;
        return 0;
    }

    private boolean near(float x,float y,float cx,float cy,float r) {
        return Math.hypot(x-cx,y-cy) <= r;
    }

    private void key(int code, boolean down) {
        long now=android.os.SystemClock.uptimeMillis();
        KeyEvent event=new KeyEvent(now,now,down?KeyEvent.ACTION_DOWN:KeyEvent.ACTION_UP,code,0);
        ((Activity)getContext()).dispatchKeyEvent(event);
    }

    private void releasePointer(int id) {
        Integer code=pointerKeys.remove(id);
        if (code!=null) key(code,false);
        Integer nativeId=pointerNativeIds.remove(id);
        if (nativeId!=null) RSDK.nativeOnTouch(nativeId, MotionEvent.ACTION_UP, .5f, .5f);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action=e.getActionMasked(), index=e.getActionIndex();
        if (action==MotionEvent.ACTION_DOWN || action==MotionEvent.ACTION_POINTER_DOWN) {
            int id=e.getPointerId(index);
            float x=e.getX(index), y=e.getY(index);
            int code=hit(x,y);
            if (code!=0) { pointerKeys.put(id,code); key(code,true); }
            else {
                int nativeId=10000+id; pointerNativeIds.put(id,nativeId);
                RSDK.nativeOnTouch(nativeId,MotionEvent.ACTION_DOWN,x/getWidth(),y/getHeight());
            }
            invalidate(); return true;
        }
        if (action==MotionEvent.ACTION_MOVE) {
            for(int i=0;i<e.getPointerCount();i++) {
                int id=e.getPointerId(i);
                Integer nativeId=pointerNativeIds.get(id);
                if(nativeId!=null) RSDK.nativeOnTouch(nativeId,MotionEvent.ACTION_MOVE,e.getX(i)/getWidth(),e.getY(i)/getHeight());
            }
            return true;
        }
        if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_POINTER_UP || action==MotionEvent.ACTION_CANCEL) {
            if(action==MotionEvent.ACTION_CANCEL) {
                for(Integer id:pointerKeys.keySet().toArray(new Integer[0])) releasePointer(id);
                for(Integer id:pointerNativeIds.keySet().toArray(new Integer[0])) releasePointer(id);
            } else releasePointer(e.getPointerId(index));
            invalidate(); return true;
        }
        return true;
    }
}

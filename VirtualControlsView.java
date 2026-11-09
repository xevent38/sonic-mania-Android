package org.rems.rsdkv5;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.HashMap;
import java.util.Map;

/**
 * Transparent touch overlay. Every pointer is forwarded to RSDK's native touch
 * queue so the bundled ManiaTouchControls mod can translate it into game input.
 */
public final class VirtualControlsView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<Integer, Integer> nativeIds = new HashMap<>();
    private final Map<Integer, float[]> lastPositions = new HashMap<>();

    public VirtualControlsView(Context context) {
        super(context);
        setClickable(true);
        setFocusable(false);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    }

    private float radius() {
        return Math.min(getWidth(), getHeight()) * 0.075f;
    }

    // ManiaTouchControls defaults: moveDPadPos=(56,184) on a 424x240 canvas.
    private float padX() { return getWidth() * (56.0f / 424.0f); }
    private float padY() { return getHeight() * (184.0f / 240.0f); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight(), r = radius();
        drawPad(canvas, padX(), padY(), r * 1.9f);
        drawButton(canvas, w * .82f, h * .76f, r, "A");
        drawButton(canvas, w * .68f, h * .88f, r, "B");
        drawButton(canvas, w * .94f, h * .88f, r, "C");
    }

    private void drawPad(Canvas c, float x, float y, float r) {
        paint.setColor(0x66505050);
        c.drawCircle(x, y, r, paint);
        paint.setColor(0x99eeeeee);
        c.drawRoundRect(x-r*.28f, y-r*.92f, x+r*.28f, y+r*.92f, r*.12f, r*.12f, paint);
        c.drawRoundRect(x-r*.92f, y-r*.28f, x+r*.92f, y+r*.28f, r*.12f, r*.12f, paint);
        paint.setColor(0x99ffffff);
        c.drawCircle(x, y, r*.22f, paint);
    }

    private void drawButton(Canvas c, float x, float y, float r, String label) {
        paint.setColor(0x88606060);
        c.drawCircle(x, y, r*1.08f, paint);
        paint.setColor(0xbbf4f4f4);
        c.drawCircle(x, y, r*.88f, paint);
        paint.setColor(0xff202020);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(r*.78f);
        c.drawText(label, x, y+r*.27f, paint);
    }

    private void send(int id, int action, float x, float y) {
        if (getWidth() <= 0 || getHeight() <= 0) return;
        float nx = Math.max(0f, Math.min(1f, x / getWidth()));
        float ny = Math.max(0f, Math.min(1f, y / getHeight()));
        RSDK.nativeOnTouch(id, action, nx, ny);
        lastPositions.put(id, new float[] { x, y });
    }

    private void begin(MotionEvent e, int index) {
        int pointer = e.getPointerId(index);
        // RSDK nativeOnTouch rejects finger IDs greater than 0x10.
        // Android pointer IDs are already small valid IDs (normally 0..9).
        int nativeId = pointer;
        nativeIds.put(pointer, nativeId);
        send(nativeId, MotionEvent.ACTION_DOWN, e.getX(index), e.getY(index));
    }

    private void end(MotionEvent e, int index) {
        int pointer = e.getPointerId(index);
        Integer nativeId = nativeIds.remove(pointer);
        if (nativeId == null) return;
        send(nativeId, MotionEvent.ACTION_UP, e.getX(index), e.getY(index));
        lastPositions.remove(nativeId);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        int index = e.getActionIndex();

        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            begin(e, index);
            invalidate();
            return true;
        }

        if (action == MotionEvent.ACTION_MOVE) {
            for (int i = 0; i < e.getPointerCount(); i++) {
                int pointer = e.getPointerId(i);
                Integer nativeId = nativeIds.get(pointer);
                if (nativeId != null)
                    send(nativeId, MotionEvent.ACTION_MOVE, e.getX(i), e.getY(i));
            }
            return true;
        }

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
            end(e, index);
            invalidate();
            return true;
        }

        if (action == MotionEvent.ACTION_CANCEL) {
            for (Map.Entry<Integer, Integer> entry : new HashMap<>(nativeIds).entrySet()) {
                float[] p = lastPositions.get(entry.getValue());
                if (p != null) send(entry.getValue(), MotionEvent.ACTION_UP, p[0], p[1]);
            }
            nativeIds.clear();
            lastPositions.clear();
            invalidate();
            return true;
        }

        return true;
    }
}

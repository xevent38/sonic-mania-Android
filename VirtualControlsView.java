package org.rems.rsdkv5;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import java.util.HashMap;
import java.util.Map;

/** Xbox-style touch controller. */
public final class VirtualControlsView extends View {
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final Map<Integer,Integer> ids=new HashMap<>();
 private final Map<Integer,float[]> positions=new HashMap<>();
 public VirtualControlsView(Context c){super(c);setClickable(true);setFocusable(false);setLayerType(View.LAYER_TYPE_SOFTWARE,null);p.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));}
 private float u(){return Math.min(getWidth(),getHeight())/10.5f;}
 private void button(Canvas c,float x,float y,float r,String s,int color){p.setColor(0x77505050);c.drawCircle(x,y,r*1.12f,p);p.setColor(color);c.drawCircle(x,y,r*.91f,p);p.setColor(0xff202020);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(r*.82f);c.drawText(s,x,y+r*.28f,p);}
 private void shoulder(Canvas c,float x,float y,float width,String s){p.setColor(0x77505050);c.drawRoundRect(x-width/2,y-u()*.42f,x+width/2,y+u()*.42f,u()*.25f,u()*.25f,p);p.setColor(0xbbeeeeee);c.drawRoundRect(x-width/2+3,y-u()*.42f+3,x+width/2-3,y+u()*.42f-3,u()*.2f,u()*.2f,p);p.setColor(0xff202020);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(u()*.48f);c.drawText(s,x,y+u()*.17f,p);}
 @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight(),r=u()*.83f,dx=w*.14f,dy=h*.77f;
  p.setColor(0x77505050);c.drawCircle(dx,dy,r*2.05f,p);p.setColor(0xbbeeeeee);c.drawRoundRect(dx-r*.38f,dy-r*1.85f,dx+r*.38f,dy+r*1.85f,r*.16f,r*.16f,p);c.drawRoundRect(dx-r*1.85f,dy-r*.38f,dx+r*1.85f,dy+r*.38f,r*.16f,r*.16f,p);p.setColor(0xccffffff);c.drawCircle(dx,dy,r*.38f,p);
  button(c,w*.84f,h*.66f,r,"Y",0xbbf5d86a);button(c,w*.74f,h*.79f,r,"X",0xbb6aa7ee);button(c,w*.94f,h*.79f,r,"B",0xbbdf7777);button(c,w*.84f,h*.91f,r,"A",0xbb79c98a);shoulder(c,w*.70f,h*.56f,w*.19f,"LB");shoulder(c,w*.96f,h*.56f,w*.19f,"RB");shoulder(c,w*.84f,h*.98f,w*.24f,"START");}
 private void send(int id,int a,float x,float y){if(getWidth()<=0||getHeight()<=0)return;RSDK.nativeOnTouch(id,a,Math.max(0f,Math.min(1f,x/getWidth())),Math.max(0f,Math.min(1f,y/getHeight())));positions.put(id,new float[]{x,y});}
 private void begin(MotionEvent e,int i){int id=e.getPointerId(i);ids.put(id,id);send(id,MotionEvent.ACTION_DOWN,e.getX(i),e.getY(i));}
 private void end(MotionEvent e,int i){int id=e.getPointerId(i);Integer n=ids.remove(id);if(n!=null){send(n,MotionEvent.ACTION_UP,e.getX(i),e.getY(i));positions.remove(n);}}
 @Override public boolean onTouchEvent(MotionEvent e){int a=e.getActionMasked(),i=e.getActionIndex();if(a==MotionEvent.ACTION_DOWN||a==MotionEvent.ACTION_POINTER_DOWN){begin(e,i);return true;}if(a==MotionEvent.ACTION_MOVE){for(int k=0;k<e.getPointerCount();k++){Integer id=ids.get(e.getPointerId(k));if(id!=null)send(id,MotionEvent.ACTION_MOVE,e.getX(k),e.getY(k));}return true;}if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_POINTER_UP){end(e,i);return true;}if(a==MotionEvent.ACTION_CANCEL){for(Map.Entry<Integer,Integer> en:new HashMap<>(ids).entrySet()){float[] q=positions.get(en.getValue());if(q!=null)send(en.getValue(),MotionEvent.ACTION_UP,q[0],q[1]);}ids.clear();positions.clear();return true;}return true;}
}

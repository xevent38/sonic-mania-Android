package org.rems.rsdkv5;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Paint;
import android.graphics.Color;
import android.graphics.Typeface;
import androidx.appcompat.app.AlertDialog;
import android.view.MotionEvent;
import android.view.View;
import java.util.HashMap;
import java.util.Map;

/** Touch controls using the supplied artwork, rearranged for left-hand reach. */
public final class VirtualControlsView extends View {
 private static final int UP=0x26,DOWN=0x28,LEFT=0x25,RIGHT=0x27;
 private static final int ENTER=0x0D,A=0x41,S=0x53,Q=0x51,H=0x48,C=0x43,Z=0x5A;
 private final Bitmap skin;
 private final Paint menuPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final Rect src=new Rect();
 private final RectF dst=new RectF();
 private final Map<Integer,Integer> pointerKeys=new HashMap<>(),keyCounts=new HashMap<>();
 public VirtualControlsView(Context c){super(c);setClickable(true);setFocusable(false);setLayerType(View.LAYER_TYPE_HARDWARE,null);skin=BitmapFactory.decodeResource(getResources(),R.drawable.xbox_touch);}
 private void part(Canvas c,float sx1,float sy1,float sx2,float sy2,float dx1,float dy1,float dx2,float dy2){
  if(skin==null)return;
  src.set(Math.round(sx1*skin.getWidth()),Math.round(sy1*skin.getHeight()),Math.round(sx2*skin.getWidth()),Math.round(sy2*skin.getHeight()));
  dst.set(dx1*getWidth(),dy1*getHeight(),dx2*getWidth(),dy2*getHeight());
  c.drawBitmap(skin,src,dst,null);
 }
 @Override protected void onDraw(Canvas c){
  super.onDraw(c);
  menuPaint.setColor(0xCC20242C); c.drawRoundRect(new RectF(getWidth()*.435f,getHeight()*.025f,getWidth()*.565f,getHeight()*.105f),18,18,menuPaint);
  menuPaint.setColor(Color.WHITE); menuPaint.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD)); menuPaint.setTextSize(Math.max(22,getWidth()*.025f)); menuPaint.setTextAlign(Paint.Align.CENTER);
  c.drawText("MODS",getWidth()*.5f,getHeight()*.080f,menuPaint);
  // Original artwork is drawn from its own image regions; no redrawing or pixel filters.
  part(c,.137f,.190f,.201f,.265f,.035f,.045f,.145f,.115f); // LB
  part(c,.726f,.190f,.820f,.265f,.855f,.045f,.965f,.115f); // RB
  part(c,.140f,.334f,.276f,.527f,.025f,.285f,.245f,.655f); // enlarged D-pad
  part(c,.692f,.302f,.865f,.556f,.285f,.285f,.545f,.655f); // ABXY moved to left
  part(c,.420f,.762f,.592f,.868f,.405f,.825f,.595f,.970f); // Start
 }
 private void press(int key){int n=keyCounts.containsKey(key)?keyCounts.get(key):0;keyCounts.put(key,n+1);if(n==0)RSDK.nativeOnVirtualKey(key,true);}
 private void release(int key){Integer n=keyCounts.get(key);if(n==null)return;if(n<=1){keyCounts.remove(key);RSDK.nativeOnVirtualKey(key,false);}else keyCounts.put(key,n-1);}
 private void setKey(int id,int key){Integer old=pointerKeys.get(id);if(old!=null&&old==key)return;if(old!=null)release(old);if(key==0)pointerKeys.remove(id);else{pointerKeys.put(id,key);press(key);}}
 private boolean inside(float x,float y,float cx,float cy,float rx,float ry){float dx=(x-cx)/rx,dy=(y-cy)/ry;return dx*dx+dy*dy<=1f;}
 private int hit(float x,float y){
  float w=getWidth(),h=getHeight();if(w<=0||h<=0)return 0;float nx=x/w,ny=y/h;
  if(inside(nx,ny,.135f,.47f,.115f,.19f)){
   float dx=nx-.135f,dy=ny-.47f;
   if(Math.abs(dx)>Math.abs(dy)*.70f)return dx<0?LEFT:RIGHT;
   if(Math.abs(dy)>.025f)return dy<0?UP:DOWN;
   return 0;
  }
  if(inside(nx,ny,.415f,.425f,.055f,.075f))return H; // Y
  if(inside(nx,ny,.330f,.470f,.055f,.075f))return Q; // X
  if(inside(nx,ny,.500f,.470f,.055f,.075f))return S; // B
  if(inside(nx,ny,.415f,.575f,.055f,.075f))return A; // A
  if(inside(nx,ny,.090f,.080f,.060f,.045f))return C; // LB
  if(inside(nx,ny,.910f,.080f,.060f,.045f))return Z; // RB
  if(inside(nx,ny,.500f,.900f,.105f,.075f))return ENTER; // Start
  return 0;
 }
 private void showModsMenu(){new AlertDialog.Builder(getContext()).setTitle("Mods do Sonic Mania").setItems(new String[]{"Ultrawide Mania — correção de tela/Flying Battery (instalado)","Mania Touch Controls — controles virtuais (instalado)"},(d,w)->{}).setPositiveButton("Fechar",null).show();}\n @Override public boolean onTouchEvent(MotionEvent e){int a=e.getActionMasked(),i=e.getActionIndex();if(a==MotionEvent.ACTION_DOWN||a==MotionEvent.ACTION_POINTER_DOWN){float x=e.getX(i),y=e.getY(i);if(x>getWidth()*.425f&&x<getWidth()*.575f&&y<getHeight()*.12f){showModsMenu();return true;}setKey(e.getPointerId(i),hit(x,y));return true;}if(a==MotionEvent.ACTION_MOVE){for(int k=0;k<e.getPointerCount();k++)setKey(e.getPointerId(k),hit(e.getX(k),e.getY(k)));return true;}if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_POINTER_UP){setKey(e.getPointerId(i),0);return true;}if(a==MotionEvent.ACTION_CANCEL){for(Integer id:new HashMap<>(pointerKeys).keySet())setKey(id,0);return true;}return true;}
}

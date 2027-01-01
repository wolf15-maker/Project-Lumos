// SPDX-License-Identifier: GPL-3.0-or-later
package org.projectlumos.community.rust013;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import dev.nxnative.android.Native;

/** Original compact overlay; native host handles hit tests, multi-touch and analog sticks. */
final class TouchPad extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final static String[] labels={"","", "A","B","X","Y","L","R","ZL","ZR","−","+","✚"};
    // kind, button mask, stick, normalized x/y, radius in screen-height units
    private final static float[] L={
      1,0,0,.12f,.63f,.14f, 1,0,1,.76f,.80f,.12f,
      0,1,0,.94f,.52f,.065f, 0,2,0,.87f,.65f,.065f,
      0,4,0,.87f,.39f,.065f, 0,8,0,.80f,.52f,.065f,
      0,64,0,.08f,.16f,.075f, 0,128,0,.92f,.16f,.075f,
      0,256,0,.24f,.16f,.075f, 0,512,0,.76f,.16f,.075f,
      0,2048,0,.40f,.90f,.045f, 0,1024,0,.60f,.90f,.045f,
      2,61440,0,.26f,.83f,.10f
    };
    private boolean active, enabled=true;
    private final long[] pressed=new long[labels.length];
    private final float[] sticks=new float[4];
    TouchPad(Context context){super(context);setFocusable(false);}
    void start(){
        if(Native.touchControlsSet(L.clone())!=labels.length)return;
        active=true;Native.touchControlsEnable(enabled);layoutHost();invalidate();
    }
    void toggle(){
        enabled=!enabled;if(active){cancel();Native.touchControlsEnable(enabled);}invalidate();
    }
    void cancel(){if(active)Native.touch(MotionEvent.ACTION_CANCEL,0,0,0);}
    private void layoutHost(){
        if(active&&getWidth()>0&&getHeight()>0){
            float w=getWidth(),h=getHeight(),pw=Math.min(w,h*16/9),ph=Math.min(h,w*9/16);
            Native.touchLayout(w,h,(w-pw)/(2*w),(h-ph)/(2*h),pw/w,ph/h);
        }
    }
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){layoutHost();}
    @Override protected void onDraw(Canvas c){
        if(!active||!enabled)return;
        if(getWidth()<=0||getHeight()<=0)return;
        Native.touchControlsState(pressed,sticks);
        float h=getHeight(),w=getWidth();
        for(int i=0;i<labels.length;i++){
            int k=i*6;float x=w*L[k+3],y=h*L[k+4],r=h*L[k+5];
            paint.setStyle(Paint.Style.FILL);paint.setColor(pressed[i]!=0?0xaaedc57b:0x55112233);c.drawCircle(x,y,r,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,h*.003f));paint.setColor(0x99edc57b);c.drawCircle(x,y,r,paint);
            paint.setStyle(Paint.Style.FILL);
            if(L[k]==1){
                int j=(int)L[k+2]*2;paint.setColor(0x99edc57b);c.drawCircle(x+sticks[j]*r*.55f,y-sticks[j+1]*r*.55f,r*.49f,paint);
            }else{paint.setColor(0xddffffff);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(r*.92f);c.drawText(labels[i],x,y-(paint.ascent()+paint.descent())/2,paint);}
        }
        postInvalidateDelayed(33);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!active||getWidth()==0||getHeight()==0)return false;
        int action=e.getActionMasked(),i=e.getActionIndex();
        if(action==MotionEvent.ACTION_CANCEL){cancel();return true;}
        if(action==MotionEvent.ACTION_MOVE){
            for(int p=0;p<e.getPointerCount();p++)Native.touch(action,e.getPointerId(p),e.getX(p)/getWidth(),e.getY(p)/getHeight());
        }else if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_DOWN||action==MotionEvent.ACTION_POINTER_UP){
            Native.touch(action,e.getPointerId(i),e.getX(i)/getWidth(),e.getY(i)/getHeight());
        }
        return true;
    }
}

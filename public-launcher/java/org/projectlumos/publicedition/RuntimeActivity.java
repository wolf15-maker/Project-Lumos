package org.projectlumos.publicedition;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public final class RuntimeActivity extends Activity implements SurfaceHolder.Callback {
    private static final int VIRTUAL=50000;
    private static final int[] JOY_AXES={MotionEvent.AXIS_X,MotionEvent.AXIS_Y,MotionEvent.AXIS_Z,MotionEvent.AXIS_RZ,MotionEvent.AXIS_HAT_X,MotionEvent.AXIS_HAT_Y,MotionEvent.AXIS_LTRIGGER,MotionEvent.AXIS_RTRIGGER,MotionEvent.AXIS_BRAKE,MotionEvent.AXIS_GAS};
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final HashSet<Integer> pressed=new HashSet<>();
    private final HashSet<Integer> physical=new HashSet<>();
    private boolean selftest,started,stopping,virtual=true;
    private FrameLayout frame,controlLayer;
    private SurfaceView view;
    private TextView status;
    private String bundleId;
    private File root,work;
    private final Runnable poll=new Runnable(){public void run(){
        if(!started||stopping)return;
        int state=Bridge.status();
        if(selftest){
            if(state==2){status.setText("Vulkan: teste aprovado");return;}
            if(state<0){status.setText("Vulkan: falha ("+state+"). Veja o log.");return;}
            status.setText("Vulkan: teste em execução…");
        }else{if(state<0){status.setText("Motor: falha ("+state+"). Veja o log.");return;}float fps=Bridge.fps();status.setText(fps>0?String.format(Locale.ROOT,"%.1f FPS",fps):"Iniciando motor…");}
        handler.postDelayed(this,500);
    }};
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        selftest=getIntent().getBooleanExtra("selftest",false);
        bundleId=getIntent().getStringExtra("bundle");
        root=getExternalFilesDir(null);if(root==null)root=getFilesDir();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideBars();
        frame=new FrameLayout(this);frame.setBackgroundColor(Color.BLACK);
        view=new SurfaceView(this);view.getHolder().addCallback(this);
        view.setOnTouchListener((v,e)->{
            if(!started||selftest||stopping)return false;
            int code=e.getActionMasked();
            if(code==MotionEvent.ACTION_MOVE||code==MotionEvent.ACTION_CANCEL){
                for(int k=0;k<e.getPointerCount();k++)sendTouch(e,code,k);
            }else sendTouch(e,code,e.getActionIndex());
            return true;
        });
        frame.addView(view,new FrameLayout.LayoutParams(-1,-1));
        status=new TextView(this);status.setText("Preparando…");status.setTextColor(Color.WHITE);status.setTextSize(14);status.setPadding(dp(10),dp(6),dp(10),dp(6));status.setBackgroundColor(0xa0101820);
        FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.LEFT);sp.leftMargin=dp(12);sp.topMargin=dp(8);frame.addView(status,sp);
        LinearLayout toolbar=new LinearLayout(this);toolbar.setOrientation(0);
        if(!selftest){Button toggle=button("Controles");toggle.setOnClickListener(v->setVirtual(!virtual));toolbar.addView(toggle);}
        Button quit=button("Sair");quit.setOnClickListener(v->askExit());toolbar.addView(quit);
        FrameLayout.LayoutParams tp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT);tp.rightMargin=dp(10);tp.topMargin=dp(6);frame.addView(toolbar,tp);
        if(!selftest)makeControls();
        setContentView(frame);
    }
    private void hideBars(){WindowInsetsController c=getWindow().getInsetsController();if(c!=null){c.hide(WindowInsets.Type.systemBars());c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);}}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)hideBars();}
    private Button button(String name){
        Button b=new Button(this);b.setText(name);b.setAllCaps(false);b.setTextColor(0xfff3cf85);b.setTextSize(14);
        GradientDrawable d=new GradientDrawable();d.setCornerRadius(dp(12));d.setColor(0xb020303c);d.setStroke(dp(1),0x88f3cf85);b.setBackground(d);
        b.setPadding(dp(8),dp(3),dp(8),dp(3));b.setMinHeight(dp(40));b.setMinimumHeight(dp(40));b.setMinWidth(dp(44));b.setMinimumWidth(dp(44));
        return b;
    }
    private Button pad(String name,int key){
        Button b=button(name);b.setOnTouchListener((v,e)->{
            if(!started||stopping)return true;
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN: pressed.add(key);Bridge.key(VIRTUAL,key,true);v.setAlpha(.65f);return true;
                case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: pressed.remove(key);Bridge.key(VIRTUAL,key,false);v.setAlpha(1f);return true;
                default:return true;
            }
        });return b;
    }
    private LinearLayout row(String[] labels,int[] keys){
        LinearLayout l=new LinearLayout(this);
        for(int i=0;i<keys.length;i++){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(47),dp(40));p.setMargins(dp(2),dp(2),dp(2),dp(2));l.addView(pad(labels[i],keys[i]),p);}return l;
    }
    private void makeControls(){
        controlLayer=new FrameLayout(this);frame.addView(controlLayer,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout left=new LinearLayout(this);left.setOrientation(1);left.addView(row(new String[]{"L","ZL","−"},new int[]{KeyEvent.KEYCODE_BUTTON_L1,KeyEvent.KEYCODE_BUTTON_L2,KeyEvent.KEYCODE_BUTTON_SELECT}));
        left.addView(new Stick(false),new LinearLayout.LayoutParams(dp(114),dp(114)));
        left.addView(row(new String[]{"↑","↓","←","→"},new int[]{KeyEvent.KEYCODE_DPAD_UP,KeyEvent.KEYCODE_DPAD_DOWN,KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_DPAD_RIGHT}));
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2,Gravity.LEFT|Gravity.BOTTOM);lp.setMargins(dp(12),0,0,dp(12));controlLayer.addView(left,lp);
        LinearLayout right=new LinearLayout(this);right.setOrientation(1);right.setGravity(Gravity.RIGHT);
        right.addView(row(new String[]{"+","ZR","R"},new int[]{KeyEvent.KEYCODE_BUTTON_START,KeyEvent.KEYCODE_BUTTON_R2,KeyEvent.KEYCODE_BUTTON_R1}));
        right.addView(new Stick(true),new LinearLayout.LayoutParams(dp(114),dp(114)));
        right.addView(row(new String[]{"Y","X","B","A"},new int[]{KeyEvent.KEYCODE_BUTTON_Y,KeyEvent.KEYCODE_BUTTON_X,KeyEvent.KEYCODE_BUTTON_B,KeyEvent.KEYCODE_BUTTON_A}));
        FrameLayout.LayoutParams rp=new FrameLayout.LayoutParams(-2,-2,Gravity.RIGHT|Gravity.BOTTOM);rp.setMargins(0,0,dp(12),dp(12));controlLayer.addView(right,rp);
        // Keep navigation above the transparent controller layer.
        for(int i=0;i<frame.getChildCount();i++)if(frame.getChildAt(i) instanceof LinearLayout)frame.getChildAt(i).bringToFront();
        status.bringToFront();
    }
    final class Stick extends View{
        final boolean right;float x,y;final Paint p=new Paint(3);
        Stick(boolean right){super(RuntimeActivity.this);this.right=right;setContentDescription(right?"Alavanca direita":"Alavanca esquerda");}
        @Override protected void onDraw(Canvas c){
            float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(cx,cy)-dp(3);
            p.setColor(0xa020303c); c.drawCircle(cx,cy,r,p);p.setColor(0x99f3cf85);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));c.drawCircle(cx,cy,r,p);p.setStyle(Paint.Style.FILL);
            p.setColor(0xbbf3cf85);c.drawCircle(cx+x*r*.58f,cy+y*r*.58f,r*.32f,p);
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(!started||stopping)return true;
            if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL){x=0;y=0;}
            else {x=(e.getX()-getWidth()/2f)/(getWidth()/2f);y=(e.getY()-getHeight()/2f)/(getHeight()/2f);float mag=(float)Math.hypot(x,y);if(mag>1){x/=mag;y/=mag;}}
            if(right)Bridge.axes(VIRTUAL,new int[]{MotionEvent.AXIS_Z,MotionEvent.AXIS_RZ},new float[]{x,y});
            else Bridge.axes(VIRTUAL,new int[]{MotionEvent.AXIS_X,MotionEvent.AXIS_Y},new float[]{x,y});
            invalidate();return true;
        }
    }
    private void sendTouch(MotionEvent e,int action,int i){
        if(view.getWidth()>0&&view.getHeight()>0)Bridge.touch(action,e.getPointerId(i),e.getX(i)/view.getWidth(),e.getY(i)/view.getHeight());
    }
    private void releaseControls(){
        if(!started||selftest)return;
        for(int k:pressed)Bridge.key(VIRTUAL,k,false);pressed.clear();
        Bridge.axes(VIRTUAL,new int[]{MotionEvent.AXIS_X,MotionEvent.AXIS_Y,MotionEvent.AXIS_Z,MotionEvent.AXIS_RZ},new float[4]);
    }
    private void setVirtual(boolean on){
        if(selftest||!started||virtual==on)return;
        if(!on){releaseControls();Bridge.removeDevice(VIRTUAL);}else{
            for(int id:physical)Bridge.removeDevice(id);physical.clear();Bridge.addDevice(VIRTUAL,"Lumos controles virtuais",true);
        }
        virtual=on;controlLayer.setVisibility(on?View.VISIBLE:View.GONE);
    }
    private void device(int id){
        if(virtual)setVirtual(false);
        if(!physical.contains(id)){InputDevice d=InputDevice.getDevice(id);Bridge.addDevice(id,d!=null?d.getName():"Gamepad",false);physical.add(id);}
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if(started&&!selftest&&!stopping&&((e.getSource()&InputDevice.SOURCE_GAMEPAD)==InputDevice.SOURCE_GAMEPAD||(e.getSource()&InputDevice.SOURCE_JOYSTICK)==InputDevice.SOURCE_JOYSTICK)){
            device(e.getDeviceId());if(Bridge.key(e.getDeviceId(),e.getKeyCode(),e.getAction()==KeyEvent.ACTION_DOWN))return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        if(started&&!selftest&&!stopping&&(e.getSource()&InputDevice.SOURCE_JOYSTICK)==InputDevice.SOURCE_JOYSTICK){
            device(e.getDeviceId());float[] a=new float[JOY_AXES.length];for(int i=0;i<a.length;i++)a[i]=e.getAxisValue(JOY_AXES[i]);
            if(Bridge.axes(e.getDeviceId(),JOY_AXES,a))return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }
    private File dir(File base,String name)throws IOException{File f=new File(base,name);if(!f.isDirectory()&&!f.mkdirs())throw new IOException("Não foi possível criar "+name);return f;}
    private void put(ArrayList<String> env,String key,File file){env.add(key+"="+file.getAbsolutePath());}
    @Override public void surfaceCreated(SurfaceHolder holder){
        if(started){Bridge.surface(holder.getSurface());return;}
        try{
            ArrayList<String> env=new ArrayList<>();
            File pack=null;
            work=dir(root,selftest?"selftest":"runtime");
            File cache=dir(work,"temp");
            if(!selftest){
                File bundle=BundleImport.getBundle(new File(root,"bundles"),bundleId);
                pack=new File(bundle,"pack");work=dir(work,bundleId);cache=dir(work,"temp");
                put(env,"DM_PROFILE_PATH",new File(pack,"profile.bin"));
                put(env,"DM_ROMFS",new File(bundle,"romfs"));
                put(env,"DM_SAVE",dir(work,"save"));put(env,"DM_ROOT",dir(work,"root"));put(env,"DM_AOC_DIR",dir(work,"aoc"));
                for(String[] extra:new String[][]{{"DM_PROFILE_SEED","profile.seed"},{"DM_PROFILE_PAIRS","profile.pairs"},{"DM_PROFILE_PROGRAMS","profile.programs"}}){
                    File f=new File(pack,extra[1]);if(f.isFile())put(env,extra[0],f);
                }
                env.add("DM_OPMODE=0");env.add("DM_WINDOW_SIZE=1280x720");
            }
            put(env,"DM_TEMP",cache);put(env,"HOME",work);put(env,"TMPDIR",getCacheDir());
            int result=Bridge.start(holder.getSurface(),pack==null?"":pack.getAbsolutePath(),env.toArray(new String[0]),new File(root,"runtime-last.log").getAbsolutePath(),work.getAbsolutePath(),selftest);
            if(result!=0)throw new IOException("Inicialização do motor: "+result);
            started=true;
            if(!selftest)Bridge.addDevice(VIRTUAL,"Lumos controles virtuais",true);
            handler.post(poll);
        }catch(Exception|LinkageError e){status.setText("Não foi possível iniciar: "+e.getMessage());}
    }
    @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){if(started&&!selftest)Bridge.surface(holder.getSurface());}
    @Override public void surfaceDestroyed(SurfaceHolder holder){if(started&&!stopping&&!selftest)Bridge.surface(null);}
    @Override protected void onStart(){super.onStart();if(started&&!selftest&&!stopping)Bridge.lifecycle(2);}
    @Override protected void onResume(){super.onResume();if(started&&!selftest&&!stopping)Bridge.lifecycle(3);}
    @Override protected void onPause(){if(started&&!selftest&&!stopping){releaseControls();Bridge.lifecycle(0);}super.onPause();}
    @Override protected void onStop(){if(started&&!selftest&&!stopping)Bridge.lifecycle(1);super.onStop();}
    @Override public void onBackPressed(){askExit();}
    private void askExit(){
        if(selftest||!started){exit();return;}
        new AlertDialog.Builder(this).setTitle("Encerrar execução?").setMessage("Salve dentro do jogo antes de sair. O motor será encerrado.").setNegativeButton("Continuar",null).setPositiveButton("Sair",(d,w)->exit()).show();
    }
    private void exit(){
        if(stopping)return;stopping=true;handler.removeCallbacksAndMessages(null);
        if(started&&!selftest){Bridge.stop();handler.postDelayed(()->android.os.Process.killProcess(android.os.Process.myPid()),2000);finish();}
        else {finish();android.os.Process.killProcess(android.os.Process.myPid());}
    }
    @Override protected void onDestroy(){handler.removeCallbacks(poll);super.onDestroy();}
}

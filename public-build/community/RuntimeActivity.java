// SPDX-License-Identifier: GPL-3.0-or-later
package org.projectlumos.community.rust013;
import android.app.*;
import android.graphics.Color;
import android.os.*;
import android.view.*;
import android.widget.*;
import dev.nxnative.android.Native;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class RuntimeActivity extends Activity implements SurfaceHolder.Callback {
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final Set<Integer> devices=new HashSet<>();
    private volatile boolean loaded, started, attempted, selftest, stopping;
    private TextView metrics;
    private String id;
    private SurfaceView view;
    private TouchPad pad;
    private boolean r2Requested, r2Configured;
    private volatile boolean r2Mapped;
    private final Runnable poll=new Runnable(){ public void run(){
        if(stopping||!started||selftest)return;
        try{float[] f=new float[6]; long[] s=Native.hostSnapshot();
            String fps=Native.fps(f)?String.format(Locale.US,"%.1f FPS  •  %.1f ms",f[0],f[2]):"Aguardando quadros";
            metrics.setText(fps+"  •  "+mappedDriver()+"  •  Rust: "+(s!=null&&s.length==6&&s[0]>0?(s[3]>0?"telemetria ativa":"iniciado"):"aguardando"));
        }catch(Throwable e){metrics.setText("Telemetria indisponível");}
        timer.postDelayed(this,1000);
    }};
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        r2Requested=getIntent().getBooleanExtra("r2",false);
        id=getIntent().getStringExtra("id");selftest=getIntent().getBooleanExtra("selftest",false);
        LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(LinearLayout.VERTICAL);wrap.setBackgroundColor(0xff0c1624);
        LinearLayout toolbar=new LinearLayout(this);toolbar.setOrientation(LinearLayout.HORIZONTAL);toolbar.setGravity(Gravity.CENTER_VERTICAL);
        Button back=new Button(this);back.setText("Encerrar");back.setAllCaps(false);back.setOnClickListener(v->close());toolbar.addView(back);
        metrics=new TextView(this);metrics.setTextColor(Color.WHITE);metrics.setPadding(12,8,12,8);metrics.setText("Preparando motor…");toolbar.addView(metrics,new LinearLayout.LayoutParams(0,-2,1));
        Button controls=new Button(this);controls.setText("Controles");controls.setAllCaps(false);controls.setOnClickListener(v->{if(pad!=null)pad.toggle();});if(!selftest)toolbar.addView(controls);
        wrap.addView(toolbar);
        FrameLayout frame=new FrameLayout(this);
        view=new SurfaceView(this);view.getHolder().addCallback(this);frame.addView(view,new FrameLayout.LayoutParams(-1,-1));
        if(!selftest){pad=new TouchPad(this);frame.addView(pad,new FrameLayout.LayoutParams(-1,-1));}
        wrap.addView(frame,new LinearLayout.LayoutParams(-1,0,1));setContentView(wrap);
        if(!selftest&&(id==null||!id.matches("[a-f0-9-]{36}"))){metrics.setText("Pacote inválido");attempted=true;}
    }
    private File dir(File parent,String name)throws IOException{File d=new File(parent,name);Files.createDirectories(d.toPath());return d;}
    private void driverEnv(ArrayList<String> env){
        r2Configured=r2Requested&&DriverR2.verified(getFilesDir());
        env.add("DM_VK_DRIVER="+(r2Configured?DriverR2.lib(getFilesDir()).getPath():""));
        env.add("DM_VK_HOOKDIR="+getApplicationInfo().nativeLibraryDir);
    }
    private String mappedDriver(){
        if(r2Mapped)return "R2 mapeado";
        if(!r2Configured)return r2Requested?"R2 não verificado • sistema":"Sistema";
        try(BufferedReader r=new BufferedReader(new FileReader("/proc/self/maps"))){
            for(String l;(l=r.readLine())!=null;)if(l.endsWith(DriverR2.lib(getFilesDir()).getPath())){r2Mapped=true;return "R2 mapeado";}
            return "R2 não mapeado";
        }catch(IOException e){return "Driver não confirmado";}
    }
    @Override public void surfaceCreated(SurfaceHolder holder){
        Surface surface=holder.getSurface();
        if(stopping)return;
        if(attempted){if(loaded&&!selftest&&!stopping)Native.setSurface(surface);return;}
        attempted=true;
        try{
            Native.load();loaded=true;
            File root=dir(getFilesDir(),"runtime");
            String session=selftest?"vulkan":id;
            File d=dir(root,session);
            File log=new File(d,"runtime.log");
            if(selftest){
                if(!Native.hasSelftest())throw new IOException("Autoteste não disponível");
                ArrayList<String> opts=new ArrayList<>(Arrays.asList("DM_FPS=30"));driverEnv(opts);Native.selftestEnv(opts.toArray(new String[0]));Native.openLog(log.getPath());Native.setSurface(surface);
                new Thread(()->{
                    String msg;try{int rc=Native.selftest(surface,300);long[] s=Native.hostSnapshot();
                        msg="Vulkan: "+(rc==0?"PASS":"FAIL")+" ("+rc+") • "+mappedDriver()+" • Rust: "+(s!=null&&s.length==6?s[0]:0);
                    }catch(Throwable e){msg="Falha no teste: "+e.getMessage();}
                    final String m=msg;runOnUiThread(()->{if(!isDestroyed())metrics.setText(m);});
                },"lumos-vulkan").start();
                return;
            }
            File local=new File(new File(getFilesDir(),"programs"),id);
            PackArchive.validate(local.toPath());
            File pack=new File(local,"pack"), rom=new File(local,"romfs");
            File save=dir(d,"save"), temp=dir(d,"temp"), fsroot=dir(d,"root"), aoc=dir(d,"aoc");
            ArrayList<String> env=new ArrayList<>(Arrays.asList(
              "DM_ROMFS="+rom.getPath(),"DM_SAVE="+save.getPath(),"DM_TEMP="+temp.getPath(),
              "DM_ROOT="+fsroot.getPath(),"DM_AOC_DIR="+aoc.getPath(),"HOME="+d.getPath(),"TMPDIR="+temp.getPath(),
              "DM_PROFILE_PATH="+new File(pack,"profile.bin").getPath(),"DM_FPS=30",
              "DM_VK_ENC_SPIN=100","DM_VK_ENC_BATCH=4096","DM_VK_PUSH_DELTA=1","DM_VK_PRUNE_MS=4",
              "DM_VK_IMG_RESERVE_MB=1792","DM_VK_PCACHE_SAVE_S=600","DM_VK_PCACHE_SAVE_SLOW_S=600"));
            driverEnv(env);
            String[] keys={"DM_PROFILE_SEED","DM_PROFILE_PAIRS","DM_PROFILE_PROGRAMS"};
            String[] names={"profile.seed","profile.pairs","profile.programs"};
            for(int i=0;i<keys.length;i++){File f=new File(pack,names[i]);env.add(keys[i]+"="+(f.isFile()?f.getPath():""));}
            Native.setSurface(surface);
            int rc=Native.start(new String[]{"nxhost",pack.getPath()},env.toArray(new String[0]),log.getPath(),d.getPath());
            if(rc!=0)throw new IOException("O motor recusou o início: "+rc);
            started=true;if(pad!=null)pad.start();metrics.setText("Motor iniciado • aguardando quadros");timer.post(poll);
        }catch(Throwable e){metrics.setText("Falha na execução: "+e.getMessage());}
    }
    @Override public void surfaceChanged(SurfaceHolder h,int format,int width,int height){
        if(loaded&&!selftest&&!stopping)Native.setSurface(h.getSurface());
    }
    @Override public void surfaceDestroyed(SurfaceHolder h){if(loaded&&!selftest&&!stopping)Native.setSurface(null);}
    @Override protected void onPause(){super.onPause();if(pad!=null)pad.cancel();if(started&&!stopping)Native.lifecycle(0);}
    @Override protected void onStop(){super.onStop();if(started&&!stopping)Native.lifecycle(1);}
    @Override protected void onStart(){super.onStart();if(started&&!stopping)Native.lifecycle(2);}
    @Override protected void onResume(){super.onResume();if(started&&!stopping)Native.lifecycle(3);}
    private void setupDevice(InputDevice d){if(d!=null&&devices.add(d.getId()))Native.deviceAdded(d.getId(),d.getName(),false);}
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        InputDevice d=e.getDevice();int source=e.getSource();
        if(started&&!stopping&&d!=null&&((source&InputDevice.SOURCE_GAMEPAD)==InputDevice.SOURCE_GAMEPAD || (source&InputDevice.SOURCE_JOYSTICK)==InputDevice.SOURCE_JOYSTICK) && e.getKeyCode()!=KeyEvent.KEYCODE_BACK){
            setupDevice(d);if(e.getAction()==KeyEvent.ACTION_DOWN||e.getAction()==KeyEvent.ACTION_UP)
                if(Native.key(d.getId(),e.getKeyCode(),e.getAction()==KeyEvent.ACTION_DOWN))return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        InputDevice d=e.getDevice();
        if(started&&!stopping&&d!=null&&(e.getSource()&InputDevice.SOURCE_JOYSTICK)==InputDevice.SOURCE_JOYSTICK&&e.getActionMasked()==MotionEvent.ACTION_MOVE){
            setupDevice(d);int[] axes={MotionEvent.AXIS_X,MotionEvent.AXIS_Y,MotionEvent.AXIS_Z,MotionEvent.AXIS_RZ,MotionEvent.AXIS_HAT_X,MotionEvent.AXIS_HAT_Y,MotionEvent.AXIS_LTRIGGER,MotionEvent.AXIS_RTRIGGER};
            float[] values=new float[axes.length];for(int i=0;i<axes.length;i++)values[i]=e.getAxisValue(axes[i]);
            if(Native.axes(d.getId(),axes,values))return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }
    private void close(){
        new AlertDialog.Builder(this).setTitle("Encerrar sessão?")
           .setMessage("Salve seu progresso no programa antes de encerrar. Apenas o processo experimental será encerrado.")
           .setNegativeButton("Voltar",null).setPositiveButton("Encerrar",(dialog,w)->{
                if(started)Native.lifecycle(0); stopping=true;timer.removeCallbacksAndMessages(null);finish();
                android.os.Process.killProcess(android.os.Process.myPid());
           }).show();
    }
    @Override public void onBackPressed(){close();}
    @Override public void onDestroy(){timer.removeCallbacksAndMessages(null);super.onDestroy();}
}

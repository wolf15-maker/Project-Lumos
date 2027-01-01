package org.projectlumos.hostpreview.rust013;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import dev.nxnative.android.Native;
import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MainActivity extends Activity implements SurfaceHolder.Callback {
    private static final int GOLD = Color.rgb(233,193,108);
    private static final int BG = Color.rgb(10,18,29);
    private static final int PANEL = Color.rgb(25,38,51);
    private static final int MUTED = Color.rgb(171,184,199);
    private final AtomicBoolean attempted = new AtomicBoolean();
    private volatile boolean running, nativeLoaded;
    private TextView status, result;
    private Button run, copy;
    private SurfaceView screen;
    private volatile Surface surface;
    private String report = "";

    private int dp(float n) { return (int)(getResources().getDisplayMetrics().density*n+.5f); }
    private GradientDrawable card(int c, int r) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(c); d.setCornerRadius(dp(r)); return d;
    }
    private TextView text(String t, int sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(t); v.setTextSize(sp); v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return v;
    }
    private void add(LinearLayout root, android.view.View v, int top, int height) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, height == -2 ? -2 : dp(height));
        p.topMargin=dp(top); root.addView(v,p);
    }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScrollView scroll = new ScrollView(this); scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20),dp(22),dp(20),dp(24));
        root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(dp(20)+b.left,dp(22)+b.top,dp(20)+b.right,dp(24)+b.bottom); return i;
        });
        scroll.addView(root);
        add(root,text("PROJECT LUMOS",14,GOLD,true),0,-2);
        add(root,text("Rust013 Host Preview",27,Color.WHITE,true),8,-2);
        add(root,text("Teste Vulkan do motor ARM64 real. Não contém jogos.",15,MUTED,false),8,-2);
        add(root,text("Android "+Build.VERSION.RELEASE+" • "+Build.SUPPORTED_ABIS[0],13,MUTED,false),12,-2);
        screen=new SurfaceView(this);
        screen.getHolder().addCallback(this);
        add(root,screen,18,220);
        status=text("Aguardando superfície Vulkan",18,Color.WHITE,true);
        add(root,status,16,-2);
        run=new Button(this); run.setText("Executar teste Vulkan"); run.setAllCaps(false);
        run.setTextColor(BG); run.setBackground(card(GOLD,12)); run.setEnabled(false);
        run.setOnClickListener(v->startTest()); add(root,run,12,52);
        result=text("O resultado do motor e os contadores Rust aparecem aqui.",13,MUTED,false);
        result.setTypeface(Typeface.MONOSPACE); result.setTextIsSelectable(true);
        result.setPadding(dp(14),dp(14),dp(14),dp(14)); result.setBackground(card(PANEL,12));
        add(root,result,16,-2);
        copy=new Button(this); copy.setText("Copiar relatório"); copy.setAllCaps(false);
        copy.setTextColor(Color.WHITE); copy.setBackground(card(PANEL,12)); copy.setEnabled(false);
        copy.setOnClickListener(v->{ClipboardManager cb=getSystemService(ClipboardManager.class);
            if(cb!=null) cb.setPrimaryClip(ClipData.newPlainText("Lumos Host Preview",report));});
        add(root,copy,12,48);
        setContentView(scroll); root.requestApplyInsets();
    }
    @Override public void surfaceCreated(SurfaceHolder h) {
        surface=h.getSurface();
        if (!attempted.get()) { run.setEnabled(true); status.setText("Pronto para testar"); }
    }
    @Override public void surfaceChanged(SurfaceHolder h,int format,int width,int height) {
        surface=h.getSurface();
        if (nativeLoaded && running) Native.setSurface(surface);
    }
    @Override public void surfaceDestroyed(SurfaceHolder h) {
        surface=null;
        if (nativeLoaded && running) Native.setSurface(null);
        if (run!=null) run.setEnabled(false);
    }
    private void startTest() {
        final Surface s=surface;
        if (s==null || !s.isValid() || !attempted.compareAndSet(false,true)) return;
        run.setEnabled(false); copy.setEnabled(false); running=true;
        status.setText("Executando Vulkan…");
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        result.setText("Carregando launcher, motor e Rust. Aguarde o teste de 300 quadros.");
        new Thread(()->{
            String out; boolean pass=false;
            try {
                Native.load(); nativeLoaded=true;
                if (!Native.hasSelftest()) throw new IllegalStateException("Autoteste do host ausente");
                // The flags enable the original generic pressure/prune controller, not a frame cap.
                Native.selftestEnv(new String[]{"LUMOS013_GENERIC=1","LUMOS013_TARGET_US=33333","LUMOS008=0"});
                if (Native.openLog(new File(getFilesDir(),"host-preview.log").getAbsolutePath())!=0)
                    throw new IllegalStateException("Falha ao abrir log local");
                int rc=Native.selftest(s,300);
                long[] a=Native.hostSnapshot();
                if(a==null || a.length!=6) throw new IllegalStateException("Contadores inválidos");
                pass=rc==0 && a[0]>0;
                out="LUMOS013_HOST_PREVIEW_"+(pass?"PASS":"FAIL")+"\n"
                    +"VULKAN_SELFTEST_RC="+rc+"\n"
                    +"RUST_STARTS="+a[0]+"\n"
                    +"FRAMES_HOST="+a[1]+"\n"
                    +"AMOSTRAS_RUST="+a[2]+"\n"
                    +"AMOSTRAS_VALIDAS="+a[3]+"\n"
                    +"PRUNE_CALLS="+a[4]+"\n"
                    +"GATE_ESPECULATIVO_CALLS="+a[5]+"\n"
                    +"POLITICA_COM_TELEMETRIA="+(a[3]>0?"SIM":"NAO_OBSERVADA")+"\n"
                    +"PERFORMANCE_EM_JOGO=NAO_MEDIDA\n"
                    +"JOGO_CARREGADO=NAO\n";
            } catch(Throwable e) {
                out="LUMOS013_HOST_PREVIEW_FAIL\n"+e.getClass().getSimpleName()+": "+e.getMessage();
            } finally { running=false; }
            final String msg=out; final boolean ok=pass;
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                report=msg; result.setText(msg); result.setTextColor(Color.WHITE);
                status.setText(ok?"Vulkan aprovado":"Teste não aprovado");
                status.setTextColor(ok?0xff65dba1:0xffffa9a2); copy.setEnabled(true);
                run.setText("Reabra o aplicativo para repetir");
            });
        },"lumos-host-preview").start();
    }
}

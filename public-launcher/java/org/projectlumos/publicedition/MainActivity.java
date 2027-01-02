package org.projectlumos.publicedition;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private static final int PICK=201;
    private static final int BG=0xff101820, CARD=0xff20303c, GOLD=0xfff3cf85, FG=0xfff6f8fa, SUB=0xffaab9c6;
    private final ExecutorService executor=Executors.newSingleThreadExecutor();
    private boolean importing;
    private TextView status;
    private Button importButton, runButton, testButton;
    File root() {
        File f=getExternalFilesDir(null);
        return f==null ? getFilesDir() : f;
    }
    File bundles() { return new File(root(),"bundles"); }
    int dp(float v){ return (int)(v*getResources().getDisplayMetrics().density+.5f); }
    TextView text(String s,int sp,int color,boolean bold) {
        TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);
        t.setTypeface(Typeface.DEFAULT,bold?Typeface.BOLD:Typeface.NORMAL);return t;
    }
    GradientDrawable rounded(int color,int radius) {
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    void add(LinearLayout parent,View v,int top) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);parent.addView(v,p);
    }
    Button action(String label,boolean primary,Runnable work) {
        Button b=new Button(this); b.setAllCaps(false); b.setText(label);b.setTextSize(16);
        b.setTextColor(primary?BG:FG);b.setBackground(rounded(primary?GOLD:CARD,12));
        b.setMinHeight(dp(54));b.setOnClickListener(v->work.run());return b;
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        LinearLayout page=new LinearLayout(this);page.setOrientation(1);
        page.setPadding(dp(24),dp(38),dp(24),dp(28));scroll.addView(page);
        add(page,text("PROJECT LUMOS",14,GOLD,true),0);
        add(page,text("Edição pública",30,FG,true),10);
        add(page,text("Motor ARM64 • Switch original • Vulkan",15,SUB,false),8);
        add(page,text("Uma prévia independente. Nenhum jogo é incluído.",15,SUB,false),16);
        status=text("",16,FG,false);status.setPadding(dp(16),dp(18),dp(16),dp(18));status.setBackground(rounded(CARD,14));
        add(page,status,26);
        importButton=action("Importar pacote preparado (.zip)",false,this::pick);add(page,importButton,20);
        runButton=action("Abrir pacote",true,()->launch(false));add(page,runButton,12);
        testButton=action("Executar teste Vulkan",false,()->launch(true));add(page,testButton,12);
        add(page,action("Último log",false,this::showLog),12);
        add(page,text("Modo portátil (até 720p) • Driver Vulkan do sistema",13,SUB,false),24);
        add(page,text("Importe somente pacotes preparados por você ou de fontes confiáveis. O motor executa código nativo do pacote. A compatibilidade depende do perfil e das ferramentas de preparação.",13,SUB,false),12);
        setContentView(scroll);refresh();
    }
    @Override protected void onResume(){super.onResume();if(status!=null&&!importing)refresh();}
    private String selected(){return getSharedPreferences("library",MODE_PRIVATE).getString("selected","");}
    private void refresh() {
        boolean valid=false;
        try {BundleImport.getBundle(bundles(),selected());valid=true;}catch(IOException ignored){}
        status.setText(valid?"Pacote importado e selecionado\nPronto para tentativa de execução":"Nenhum pacote importado\nVocê pode testar a GPU sem um jogo.");
        importButton.setEnabled(!importing);runButton.setEnabled(valid&&!importing);testButton.setEnabled(!importing);
    }
    private void pick(){
        if(importing)return;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i,PICK);
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req!=PICK || result!=RESULT_OK || data==null || data.getData()==null || importing)return;
        Uri uri=data.getData();
        new AlertDialog.Builder(this).setTitle("Importar pacote")
            .setMessage("O ZIP precisa conter pack/ e romfs/. Ele será copiado para o espaço separado desta edição. Use apenas arquivos que você tem direito de executar e que sejam confiáveis.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Importar",(d,w)->doImport(uri)).show();
    }
    private void doImport(Uri uri){
        importing=true;importButton.setEnabled(false);runButton.setEnabled(false);testButton.setEnabled(false);
        status.setText("Importando… mantenha o app aberto");
        executor.execute(()->{
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException("Não foi possível abrir o arquivo");
                String id=BundleImport.importZip(in,bundles(),(bytes,n)->runOnUiThread(()->{
                    if(!isFinishing())status.setText("Importando: "+(bytes/(1024*1024))+" MiB\n"+n+" entradas");
                }));
                getSharedPreferences("library",MODE_PRIVATE).edit().putString("selected",id).apply();
                runOnUiThread(()->{importing=false;if(!isFinishing())refresh();});
            }catch(Exception e){runOnUiThread(()->{
                importing=false;if(isFinishing())return;refresh();
                new AlertDialog.Builder(this).setTitle("Importação interrompida").setMessage(e.getMessage()).setPositiveButton("OK",null).show();
            });}
        });
    }
    private void launch(boolean test){
        if(importing)return;
        if(!test){try{BundleImport.getBundle(bundles(),selected());}catch(IOException e){refresh();return;}}
        Intent i=new Intent(this,RuntimeActivity.class).putExtra("selftest",test).putExtra("bundle",selected());
        startActivity(i);
    }
    private void showLog(){
        File f=new File(root(),"runtime-last.log");if(!f.isFile()){new AlertDialog.Builder(this).setMessage("Nenhuma execução registrada.").setPositiveButton("OK",null).show();return;}
        try(RandomAccessFile log=new RandomAccessFile(f,"r")){
            long n=Math.min(32*1024,log.length());byte[] b=new byte[(int)n];log.seek(log.length()-n);log.readFully(b);
            TextView tv=text(new String(b,StandardCharsets.UTF_8),12,FG,false);tv.setTypeface(Typeface.MONOSPACE);tv.setPadding(dp(12),dp(12),dp(12),dp(12));
            ScrollView s=new ScrollView(this);s.addView(tv);
            new AlertDialog.Builder(this).setTitle("Últimas linhas do motor").setView(s).setPositiveButton("Fechar",null).show();
        }catch(IOException e){new AlertDialog.Builder(this).setMessage(e.getMessage()).setPositiveButton("OK",null).show();}
    }
    @Override protected void onDestroy(){executor.shutdown();super.onDestroy();}
}

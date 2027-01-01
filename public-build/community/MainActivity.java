// SPDX-License-Identifier: GPL-3.0-or-later
package org.projectlumos.community.rust013;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MainActivity extends Activity {
    static final int BG=0xff0c1624, GOLD=0xffedc57b, PANEL=0xff1a2b3d, MUTED=0xffb4c3d1;
    private static final int PICK=51;
    private LinearLayout body, list;
    private TextView status;
    private Button add, cancel, test;
    private final AtomicBoolean importing=new AtomicBoolean(), cancelled=new AtomicBoolean();
    private int dp(float n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
    private GradientDrawable bg(int color){GradientDrawable d=new GradientDrawable();d.setCornerRadius(dp(12));d.setColor(color);return d;}
    private TextView text(String value,int sp,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(sp);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private void put(LinearLayout p,View v,int gap){LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(-1,-2);l.topMargin=dp(gap);p.addView(v,l);}
    private Button button(String value,boolean primary,Runnable click){
        Button b=new Button(this);b.setAllCaps(false);b.setText(value);b.setMinHeight(dp(48));b.setTextColor(primary?BG:Color.WHITE);
        b.setBackground(bg(primary?GOLD:PANEL));b.setOnClickListener(v->click.run());return b;
    }
    File library(){return new File(getFilesDir(),"programs");}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(BG);
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(22),dp(24),dp(22),dp(24));
        body.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets x=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(dp(22)+x.left,dp(24)+x.top,dp(22)+x.right,dp(24)+x.bottom);return i;});
        scroll.addView(body);
        put(body,text("PROJECT LUMOS",14,GOLD,true),0);
        put(body,text("Rust013 Community",28,Color.WHITE,true),8);
        put(body,text("Motor ARM64 experimental • Android 13+",14,MUTED,false),6);
        put(body,text("Nenhum jogo incluído. Use apenas pacotes preparados compatíveis e que você tem autorização para executar.",15,Color.WHITE,false),22);
        add=button("Importar pacote local (.zip)",true,()->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("application/zip");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try{startActivityForResult(i,PICK);}catch(ActivityNotFoundException e){status.setText("Seletor de arquivos indisponível.");}
        });
        put(body,add,16);
        cancel=button("Cancelar importação",false,()->cancelled.set(true));cancel.setVisibility(View.GONE);put(body,cancel,6);
        status=text("",14,MUTED,false);put(body,status,10);
        put(body,text("Biblioteca local",20,Color.WHITE,true),24);
        list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);put(body,list,8);
        test=button("Verificar Vulkan",false,()->startActivity(new Intent(this,RuntimeActivity.class).putExtra("selftest",true)));put(body,test,20);
        put(body,text("A edição não converte ROMs nem traz perfis de títulos. Compatibilidade de execução ainda em validação. A assinatura de teste é independente do Lumos instalado.",13,MUTED,false),16);
        setContentView(scroll);body.requestApplyInsets();refresh();
    }
    @Override protected void onResume(){super.onResume();if(list!=null)refresh();}
    void refresh(){
        library().mkdirs();list.removeAllViews();
        File[] all=library().listFiles(f->f.isDirectory() && f.getName().matches("[a-f0-9-]{36}"));
        if(all==null||all.length==0){put(list,text("Nenhum pacote importado.",15,MUTED,false),0);return;}
        Arrays.sort(all,Comparator.comparingLong(File::lastModified).reversed());
        for(File f:all){
            String name="Pacote "+f.getName().substring(0,8);
            try{String v=new String(Files.readAllBytes(new File(f,"display-name.txt").toPath()),java.nio.charset.StandardCharsets.UTF_8).trim(); if(!v.isEmpty())name=v;}catch(Exception ignored){}
            final String id=f.getName(), label=name;
            put(list,button(label+"  •  Abrir",false,()->{
                if(importing.get())return;
                new AlertDialog.Builder(this).setTitle("Executar pacote local?")
                    .setMessage("Este pacote pode conter código nativo. Execute apenas programas de origem confiável que você tem autorização para utilizar. A compatibilidade não foi garantida.")
                    .setNegativeButton("Cancelar",null).setPositiveButton("Executar",(d,w)->startActivity(new Intent(this,RuntimeActivity.class).putExtra("id",id))).show();
            }),8);
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=PICK || result!=RESULT_OK || data==null || data.getData()==null)return;
        Uri uri=data.getData();
        new AlertDialog.Builder(this).setTitle("Confirmar conteúdo autorizado")
          .setMessage("Selecione somente um ZIP local de sua autoria ou cuja utilização foi autorizada. A estrutura esperada é pack/ e romfs/. O aplicativo não gera pacotes de títulos.")
          .setNegativeButton("Cancelar",null).setPositiveButton("Importar",(d,w)->doImport(uri)).show();
    }
    private void doImport(Uri uri){
        if(!importing.compareAndSet(false,true))return;
        cancelled.set(false);add.setEnabled(false);test.setEnabled(false);cancel.setVisibility(View.VISIBLE);status.setText("Importando para o armazenamento privado…");
        new Thread(()->{
            String id=UUID.randomUUID().toString(); File dest=new File(library(),id), temp=new File(library(),".incoming-"+id);
            String message;
            try{
                Files.createDirectories(library().toPath());Files.createDirectory(temp.toPath());
                long usable=library().getUsableSpace(), limit=Math.min(PackArchive.MAX_BYTES,Math.max(0,usable-512L*1024*1024));
                if(limit<1)throw new IOException("Espaço insuficiente");
                final long[] last={0}; final long[] tick={0};
                try(InputStream in=getContentResolver().openInputStream(uri)){
                    if(in==null)throw new IOException("Não foi possível abrir o ZIP");
                    PackArchive.importZip(in,temp.toPath(),limit,PackArchive.MAX_ENTRIES,n->{
                        if(cancelled.get()||Thread.currentThread().isInterrupted())throw new IOException("Importação cancelada");
                        long now=SystemClock.elapsedRealtime();
                        if(n-last[0]>=16*1024*1024L && now-tick[0]>=300){last[0]=n;tick[0]=now;runOnUiThread(()->{if(!isDestroyed())status.setText("Importando: "+n/(1024*1024)+" MiB");});}
                    });
                }
                if(cancelled.get())throw new IOException("Importação cancelada");
                String label="Pacote "+id.substring(0,8);
                try(android.database.Cursor c=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){
                    if(c!=null&&c.moveToFirst()){String s=c.getString(0);if(s!=null&&!s.trim().isEmpty())label=s.replaceAll("[\\p{Cntrl}]"," ").substring(0,Math.min(s.length(),100));}
                }catch(RuntimeException ignored){}
                Files.write(new File(temp,"display-name.txt").toPath(),label.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                Files.move(temp.toPath(),dest.toPath());
                message="Importado. Estrutura conferida; compatibilidade ainda não testada.";
            }catch(Exception e){message="Importação interrompida: "+e.getMessage();try{PackArchive.deleteStaging(temp.toPath());}catch(Exception ignored){}}
            final String msg=message;importing.set(false);
            runOnUiThread(()->{if(!isDestroyed()){add.setEnabled(true);test.setEnabled(true);cancel.setVisibility(View.GONE);status.setText(msg);refresh();}});
        },"lumos-local-import").start();
    }
}

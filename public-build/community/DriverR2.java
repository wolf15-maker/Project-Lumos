// SPDX-License-Identifier: GPL-3.0-or-later
package org.projectlumos.community.rust013;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import javax.net.ssl.HttpsURLConnection;

/** The published driver's bytes are acquired only with explicit opt-in. */
final class DriverR2 {
    static final String URL="https://github.com/StevenMXZ/Adreno-Tools-Drivers/releases/download/v39/Turnip_v27.0.0-R2.zip";
    static final String ZIP_SHA="8d30be022582d0c03b1918c019540491d00439e14e9e5e1359fe0bb19004f781";
    static final String ELF_SHA="15a514625653432da27d61104a1ebbbaca22b3fb49012a07d355b805f2b8e9fc";
    static final String LIB="libvulkan_freedreno.so";
    static final int ZIP_SIZE=2663719, ELF_SIZE=8362496;
    private DriverR2(){}
    static File folder(File files){return new File(files,"turnip-r2");}
    static File lib(File files){return new File(folder(files),LIB);}
    static String sha(File f)throws Exception{
        MessageDigest d=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}
        StringBuilder s=new StringBuilder(64);for(byte b:d.digest())s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();
    }
    static boolean verified(File files){try{File f=lib(files);return f.isFile()&&f.length()==ELF_SIZE&&ELF_SHA.equals(sha(f));}catch(Exception e){return false;}}
    static void copyExact(InputStream in,File dest,int size)throws IOException{
        try(OutputStream out=new FileOutputStream(dest)){
            byte[] b=new byte[65536];int n,total=0;
            while((n=in.read(b))!=-1){if(n>size-total)throw new IOException("Tamanho inesperado");out.write(b,0,n);total+=n;}
            if(total!=size)throw new IOException("Download incompleto");
        }
    }
    static void unpack(File zip,File dest)throws Exception{
        if(zip.length()!=ZIP_SIZE||!ZIP_SHA.equals(sha(zip)))throw new IOException("SHA-256 do ZIP incorreto");
        try(ZipFile z=new ZipFile(zip)){
            if(z.size()!=2||z.getEntry("meta.json")==null||z.getEntry(LIB)==null)throw new IOException("ZIP inesperado");
            ZipEntry e=z.getEntry(LIB);if(e.isDirectory()||e.getSize()!=ELF_SIZE)throw new IOException("Biblioteca inválida");
            try(InputStream in=z.getInputStream(e)){copyExact(in,dest,ELF_SIZE);}
        }
        if(!ELF_SHA.equals(sha(dest)))throw new IOException("SHA-256 do driver incorreto");
    }
    static void install(File files)throws Exception{
        File dir=folder(files);Files.createDirectories(dir.toPath());
        File zip=File.createTempFile("download-",".zip",dir), tmp=File.createTempFile("driver-",".tmp",dir);
        try{
            java.net.URL u=new java.net.URL(URL);
            boolean got=false;
            for(int i=0;i<6;i++){
                if(!"https".equals(u.getProtocol()))throw new IOException("Redirecionamento inseguro");
                HttpsURLConnection c=(HttpsURLConnection)u.openConnection();
                c.setInstanceFollowRedirects(false);c.setConnectTimeout(20000);c.setReadTimeout(30000);
                try{
                    int rc=c.getResponseCode();
                    if(rc>=300&&rc<400){String next=c.getHeaderField("Location");if(next==null)throw new IOException("Redirecionamento inválido");u=new java.net.URL(u,next);continue;}
                    if(rc!=200)throw new IOException("HTTP "+rc);
                    try(InputStream in=c.getInputStream()){copyExact(in,zip,ZIP_SIZE);}
                    got=true;break;
                }finally{c.disconnect();}
            }
            if(!got)throw new IOException("Muitos redirecionamentos");
            unpack(zip,tmp);if(!tmp.setReadOnly())throw new IOException("Não foi possível proteger a biblioteca");
            Files.move(tmp.toPath(),lib(files).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{zip.delete();tmp.delete();}
    }
}

package org.projectlumos.publicedition;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
public class ImportTest {
    static byte[] zip(String... names)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(bytes)){
            for(String name:names){z.putNextEntry(new ZipEntry(name));if(!name.endsWith("/"))z.write(new byte[]{1,2,3});z.closeEntry();}
        }
        return bytes.toByteArray();
    }
    static void reject(File root,String... names)throws IOException{
        String[] before=root.list();
        try{BundleImport.importZip(new ByteArrayInputStream(zip(names)),root,null);throw new AssertionError("unexpected acceptance");}
        catch(IOException expected){}
        String[] after=root.list();
        Arrays.sort(before);Arrays.sort(after);
        if(!Arrays.equals(before,after))throw new AssertionError("failed import changed prior bundles");
    }
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("lumos-import-").toFile();
        String id=BundleImport.importZip(new ByteArrayInputStream(zip("pack/profile.bin","pack/pack.tsv","pack/main.patched.bin","romfs/","romfs/content")),dir,null);
        BundleImport.getBundle(dir,id);
        reject(dir,"../outside");
        reject(dir,"/absolute");
        reject(dir,"pack/../../outside");
        reject(dir,"unrelated/data");
        reject(dir,"pack/profile.bin","pack/pack.tsv","romfs/");
        reject(dir,"pack/../romfs/");
        reject(dir,"pack\\evil");
        reject(dir,"pack/a","pack/a/b");
        reject(dir,"pack/profile.bin","pack/pack.tsv","pack/main.patched.bin","romfs/","romfs");
        BundleImport.getBundle(dir,id);
        try{BundleImport.getBundle(dir,"../");throw new AssertionError("bad id accepted");}catch(IOException expected){}
        System.out.println("IMPORT_VALIDATION_PASS; 9_INVALID_ARCHIVES_REJECTED; PREVIOUS_BUNDLE_PRESERVED");
        try(java.util.stream.Stream<Path> paths=Files.walk(dir.toPath())){
            for(Path p:paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new))Files.delete(p);
        }
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package org.projectlumos.community.rust013;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
public final class PackArchiveTest {
    static byte[] zip(String... names) throws IOException {
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(b)){
            for(String n:names){z.putNextEntry(new ZipEntry(n)); if(!n.endsWith("/")) z.write(new byte[]{1,2,3,4});z.closeEntry();}
        }
        return b.toByteArray();
    }
    static void test(boolean success,long limit,int max,String... names) throws IOException {
        Path p=Files.createTempDirectory("lumos-pack-test");
        try {
            boolean ok=false;
            try {PackArchive.importZip(new ByteArrayInputStream(zip(names)),p,limit,max,n->{});ok=true;}
            catch(IOException expected){}
            if(ok!=success) throw new AssertionError(java.util.Arrays.toString(names));
        } finally {PackArchive.deleteStaging(p);}
    }
    public static void main(String[] args) throws Exception {
        test(true,100,8,"pack/pack.tsv","pack/profile.bin","romfs/");
        test(false,100,8,"pack/pack.tsv","pack/profile.bin");
        test(false,100,8,"pack/../escape","pack/pack.tsv","pack/profile.bin","romfs/");
        test(false,100,8,"/pack/pack.tsv","pack/profile.bin","romfs/");
        test(false,100,8,"pack\\escape","pack/pack.tsv","pack/profile.bin","romfs/");
        test(false,100,8,"outside/a","pack/pack.tsv","pack/profile.bin","romfs/");
        test(false,100,8,"pack/pack.tsv","pack/profile.bin","pack/a","pack/a/b","romfs/");
        test(false,5,8,"pack/pack.tsv","pack/profile.bin","romfs/");
        test(false,100,2,"pack/pack.tsv","pack/profile.bin","romfs/");
        System.out.println("LUMOS_COMMUNITY_IMPORT_TESTS_PASS 9/9");
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package org.projectlumos.community.rust013;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Import only explicitly selected archives; never extracts outside a new private directory. */
public final class PackArchive {
    public interface Progress { void bytes(long n) throws IOException; }
    private PackArchive() {}
    public static final long MAX_BYTES = 32L * 1024 * 1024 * 1024;
    public static final int MAX_ENTRIES = 100000;

    public static void importZip(InputStream input, Path target, long limit, int maxEntries, Progress progress) throws IOException {
        if (!Files.isDirectory(target) || Files.isSymbolicLink(target)) throw new IOException("Pasta temporária inválida");
        try (DirectoryStream<Path> d=Files.newDirectoryStream(target)) {
            if (d.iterator().hasNext()) throw new IOException("A pasta temporária precisa estar vazia");
        }
        Path base = target.toRealPath();
        Set<String> names = new HashSet<>();
        byte[] buffer = new byte[128*1024];
        long total=0; int count=0;
        try (ZipInputStream zin = new ZipInputStream(new BufferedInputStream(input))) {
            ZipEntry e;
            while ((e=zin.getNextEntry())!=null) {
                if (++count>maxEntries) throw new IOException("Muitos arquivos");
                String n=e.getName();
                if (n.endsWith("/")) n=n.substring(0,n.length()-1);
                if (n.isEmpty() || n.length()>1024 || n.startsWith("/") || n.contains("\\") || n.contains(":") || !names.add(n))
                    throw new IOException("Nome repetido ou inválido no pacote");
                String[] parts=n.split("/",-1);
                if (!parts[0].equals("pack") && !parts[0].equals("romfs"))
                    throw new IOException("O ZIP deve conter somente as pastas pack/ e romfs/");
                for (String part:parts) {
                    if (part.isEmpty()||part.equals(".")||part.equals("..")||part.length()>240)
                        throw new IOException("Caminho inválido");
                    for(int i=0;i<part.length();i++) if(Character.isISOControl(part.charAt(i))) throw new IOException("Nome inválido");
                }
                Path dest=base.resolve(n).normalize();
                if (!dest.startsWith(base) || dest.equals(base)) throw new IOException("Caminho fora do pacote");
                if (e.isDirectory()) Files.createDirectories(dest);
                else {
                    Files.createDirectories(dest.getParent());
                    try(OutputStream out=Files.newOutputStream(dest, StandardOpenOption.CREATE_NEW)) {
                        int read;
                        while((read=zin.read(buffer)) != -1) {
                            if (read>limit-total) throw new IOException("Pacote excede o limite disponível");
                            out.write(buffer,0,read); total+=read; progress.bytes(total);
                        }
                    }
                }
                zin.closeEntry(); progress.bytes(total);
            }
        }
        validate(base);
    }
    public static void validate(Path base) throws IOException {
        Path pack=base.resolve("pack"), rom=base.resolve("romfs");
        Path table=pack.resolve("pack.tsv"), profile=pack.resolve("profile.bin");
        if(!Files.isRegularFile(table) || Files.size(table)==0 || Files.size(table)>1024*1024 ||
           !Files.isRegularFile(profile) || Files.size(profile)==0 || Files.size(profile)>32*1024*1024 ||
           !Files.isDirectory(rom)) throw new IOException("Faltam pack/pack.tsv, pack/profile.bin ou romfs/");
        // An imported pack is data for the generic host, never proof of compatibility.
        // No title catalog, ROM extraction, patch generation or shader conversion.
    }
    public static void deleteStaging(Path base) throws IOException {
        if(!Files.exists(base)) return;
        try (java.util.stream.Stream<Path> files=Files.walk(base)) {
            Iterator<Path> it=files.sorted(Comparator.reverseOrder()).iterator();
            while(it.hasNext()) Files.deleteIfExists(it.next());
        }
    }
}

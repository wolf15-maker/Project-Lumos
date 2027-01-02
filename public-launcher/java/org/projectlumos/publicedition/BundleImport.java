package org.projectlumos.publicedition;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Copies only the caller-selected ZIP into fresh application-owned storage. */
public final class BundleImport {
    private static final long MAX_BYTES = 32L * 1024 * 1024 * 1024;
    private static final int MAX_ENTRIES = 100_000;
    private static final long RESERVE_BYTES = 256L * 1024 * 1024;
    public interface Progress { void bytes(long total, int entries); }

    private BundleImport() {}
    public static void validate(File root) throws IOException {
        Path base = root.toPath().toAbsolutePath().normalize();
        Path pack = base.resolve("pack"), romfs = base.resolve("romfs");
        requireDirectory(pack);
        requireDirectory(romfs);
        requireFile(pack.resolve("profile.bin"), 1024L * 1024 * 16);
        requireFile(pack.resolve("pack.tsv"), 1024L * 1024);
        try (DirectoryStream<Path> files = Files.newDirectoryStream(pack, "*.patched.bin")) {
            boolean found = false;
            for (Path f : files) {
                if (Files.isRegularFile(f, LinkOption.NOFOLLOW_LINKS) && Files.size(f) > 0) { found = true; break; }
            }
            if (!found) throw new IOException("Pacote preparado sem módulos .patched.bin");
        }
        // The native host also checks the profile's schema and layout when it starts.
    }
    private static void requireDirectory(Path p) throws IOException {
        if (!Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Pasta ausente: " + p.getFileName());
    }
    private static void requireFile(Path p,long max) throws IOException {
        if (!Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS) || Files.size(p) <= 0 || Files.size(p) > max)
            throw new IOException("Arquivo ausente ou inválido: " + p.getFileName());
    }
    public static String importZip(InputStream input, File bundles, Progress progress) throws IOException {
        Objects.requireNonNull(input);
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(input))) {
            Files.createDirectories(bundles.toPath());
            requireDirectory(bundles.toPath());
            String id = UUID.randomUUID().toString();
            Path root = bundles.toPath().toAbsolutePath().normalize();
            Path pending = root.resolve(".import-" + id), dest = root.resolve(id);
            Files.createDirectory(pending);
            boolean done = false;
            try {
                HashSet<String> seen = new HashSet<>();
                long total = 0, last = 0;
                int entries = 0;
                byte[] block = new byte[256 * 1024];
                for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                    if (++entries > MAX_ENTRIES) throw new IOException("Número de arquivos excedido");
                    String n = e.getName();
                    if (n.endsWith("/")) n = n.substring(0,n.length()-1);
                    if (n.isEmpty() || n.startsWith("/") || n.contains("\\") || n.indexOf('\0') >= 0)
                        throw new IOException("Caminho inválido no ZIP");
                    String[] names = n.split("/", -1);
                    if (names.length > 32 || (!names[0].equals("pack") && !names[0].equals("romfs")))
                        throw new IOException("O ZIP deve conter somente pack/ e romfs/");
                    for (String part : names) if (part.isEmpty() || part.equals(".") || part.equals("..") || part.length() > 255)
                        throw new IOException("Caminho inválido no ZIP");
                    if (!seen.add(n)) throw new IOException("Entrada duplicada no ZIP: " + n);
                    Path output = pending.resolve(n).normalize();
                    if (!output.startsWith(pending)) throw new IOException("Caminho fora do pacote");
                    if (e.isDirectory()) {
                        Files.createDirectories(output);
                    } else {
                        Files.createDirectories(output.getParent());
                        try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(output, StandardOpenOption.CREATE_NEW))) {
                            for (int count; (count=zip.read(block)) != -1; ) {
                                if (count==0) continue;
                                total += count;
                                if (total > MAX_BYTES) throw new IOException("Pacote acima do limite de 32 GiB");
                                if (total-last >= 8L*1024*1024 || last==0) {
                                    if (bundles.getUsableSpace() < RESERVE_BYTES) throw new IOException("Espaço de armazenamento insuficiente");
                                    last=total;
                                    if (progress!=null) progress.bytes(total,entries);
                                }
                                out.write(block,0,count);
                            }
                        }
                    }
                    zip.closeEntry();
                }
                validate(pending.toFile());
                // Same parent, no replacement of any previous bundle.
                try { Files.move(pending,dest,StandardCopyOption.ATOMIC_MOVE); }
                catch (AtomicMoveNotSupportedException e) { Files.move(pending,dest); }
                done=true;
                if(progress!=null) progress.bytes(total,entries);
                return id;
            } finally {
                if (!done) deleteTree(pending);
            }
        }
    }
    private static void deleteTree(Path path) throws IOException {
        if (!Files.exists(path,LinkOption.NOFOLLOW_LINKS)) return;
        try (java.util.stream.Stream<Path> walk=Files.walk(path)) {
            Path[] all=walk.sorted(Comparator.reverseOrder()).toArray(Path[]::new);
            for(Path p:all) Files.deleteIfExists(p);
        }
    }
    public static File getBundle(File bundles,String id) throws IOException {
        try { if (!UUID.fromString(id).toString().equals(id)) throw new IllegalArgumentException(); }
        catch (RuntimeException e) { throw new IOException("Nenhum pacote selecionado"); }
        File f=new File(bundles,id);
        validate(f); return f;
    }
}

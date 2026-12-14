import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;

/** Offline, fixed-input build. Run with the pinned JDK's source launcher. */
public final class Build {
    public static void main(String[] args) throws Exception {
        Path root = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        Path engine = Path.of(args.length > 0 ? args[0] :
            "libs/desktop.jar").toAbsolutePath();
        String expected = "a63b4fcfb2c2dc537f77cd08af517b3478ec94ae7a5160b3993f09264a1d1b7f";
        if (!hash(engine).equals(expected)) throw new IllegalStateException("Engine fingerprint mismatch");
        Path build = Files.createTempDirectory(Files.createDirectories(root.resolve("build")), "compile-");
        Path classes = Files.createDirectory(build.resolve("classes"));
        Path sources = root.resolve("src/main/java");
        try (var paths = Files.walk(sources)) {
            var all = paths.filter(p -> p.toString().endsWith(".java"))
                .map(sources::relativize).map(p -> p.toString().replace('\\', '/')).sorted().toList();
            compile(engine, classes, sources, all, "-g");
        }
        // The original release compiled these earlier modules with line numbers only.
        compile(engine, classes, sources, Files.readAllLines(root.resolve("tools/line-debug.txt")),
            "-g:source,lines");
        SortedMap<String, Path> entries = new TreeMap<>();
        collect(classes, entries);
        collect(root.resolve("src/main/resources"), entries);
        Path output = Files.createDirectories(root.resolve("dist")).resolve("industrial-epoch-0.75.2-art06.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(output))) {
            for (var entry : entries.entrySet()) {
                byte[] data = Files.readAllBytes(entry.getValue());
                CRC32 crc = new CRC32(); crc.update(data);
                ZipEntry ze = new ZipEntry(entry.getKey());
                ze.setTimeLocal(java.time.LocalDateTime.of(1980, 1, 1, 0, 0));
                ze.setMethod(ZipEntry.STORED); ze.setSize(data.length); ze.setCrc(crc.getValue());
                zip.putNextEntry(ze); zip.write(data); zip.closeEntry();
            }
        }
        String result = "BUILD_OK entries=" + entries.size() + " sha256=" + hash(output);
        System.out.println(result);
        Files.createDirectories(root.resolve("evidence"));
        Files.writeString(root.resolve("evidence/build-latest.txt"), result + "\njava=" +
            System.getProperty("java.runtime.version") + "\nvendor=" + System.getProperty("java.vendor") +
            "\nos=" + System.getProperty("os.name") + "\nlocale=" + Locale.getDefault() +
            "\nengine=" + engine + "\nengineSHA256=" + expected + "\n", StandardCharsets.UTF_8);
    }
    private static void compile(Path engine, Path classes, Path sources,
                                List<String> files, String debug) throws Exception {
        // Use an argument file so a large source set also works on Windows.
        Path args = classes.getParent().resolve("sources.txt");
        Files.write(args, files, StandardCharsets.UTF_8);
        String compiler = System.getProperty("os.name").startsWith("Windows") ? "javac.exe" : "javac";
        var javac = Path.of(System.getProperty("java.home"), "bin", compiler);
        int exit = new ProcessBuilder(javac.toString(), "-encoding", "UTF-8", "--release", "17",
            debug, "-proc:none", "-sourcepath", classes.toString(), "-cp", classes + File.pathSeparator + engine,
            "-d", classes.toString(), "@" + args).directory(sources.toFile()).inheritIO().start().waitFor();
        if (exit != 0) throw new IllegalStateException("javac exit=" + exit);
    }
    private static void collect(Path base, Map<String, Path> entries) throws IOException {
        try (var paths = Files.walk(base)) {
            for (Path path : paths.filter(Files::isRegularFile).sorted().toList()) {
                String name = base.relativize(path).toString().replace('\\', '/');
                if (entries.put(name, path) != null) throw new IOException("Duplicate jar entry: " + name);
            }
        }
    }
    private static String hash(Path path) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(path)) {
            byte[] buffer = new byte[65536]; int n;
            while ((n = in.read(buffer)) != -1) digest.update(buffer, 0, n);
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}

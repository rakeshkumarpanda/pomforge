import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Removes Playwright driver binaries for other platforms from driver-bundle.jar, so each installer only
 * carries the Node.js build for its own OS. Run with: java packaging/TrimDriver.java <jar> <platform>
 * where platform is linux, linux-arm64, mac, mac-arm64 or win32_x64.
 */
public class TrimDriver {
    public static void main(String[] args) throws IOException {
        Path jar = Path.of(args[0]);
        String keep = "driver/" + args[1] + "/";
        Path tmp = Files.createTempFile("driver-bundle", ".jar");
        int kept = 0;
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(jar));
             ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(tmp))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                String n = e.getName();
                boolean otherPlatform = n.startsWith("driver/") && n.length() > "driver/".length() && !n.startsWith(keep);
                if (otherPlatform) continue;
                out.putNextEntry(new ZipEntry(n));
                in.transferTo(out);
                out.closeEntry();
                if (n.startsWith(keep)) kept++;
            }
        }
        if (kept == 0) throw new IllegalStateException("No driver found for " + args[1]);
        Files.move(tmp, jar, StandardCopyOption.REPLACE_EXISTING);
        System.out.println("Kept " + keep + " in " + jar.getFileName() + " (" + Files.size(jar) / (1024 * 1024) + " MB)");
    }
}

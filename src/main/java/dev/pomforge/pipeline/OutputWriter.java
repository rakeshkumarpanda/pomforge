package dev.pomforge.pipeline;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Saves approved files into the chosen folder, optionally on a new Git branch so nothing lands on main. */
public final class OutputWriter {

    private OutputWriter() {
    }

    public static List<Path> write(GenerationResult r, Path dir, int threshold, boolean newGitBranch) throws IOException {
        Files.createDirectories(dir);
        List<Path> written = new ArrayList<>();
        if (newGitBranch) gitBranch(dir, "pomforge/" + r.model.className.toLowerCase());
        for (var e : r.files.entrySet()) {
            Path p = dir.resolve(e.getKey());
            Files.writeString(p, e.getValue());
            written.add(p);
        }
        Path report = dir.resolve(r.model.className + "-pomforge-report.md");
        Files.writeString(report, ReportWriter.markdown(r, threshold));
        written.add(report);
        Path style = dir.resolve("pomforge-style.json");
        if (!Files.exists(style)) {
            new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT).writeValue(style.toFile(), r.model.style);
            written.add(style);
        }
        return written;
    }

    /** Creates and switches to a branch when the folder is inside a Git work tree. Does nothing otherwise. */
    static void gitBranch(Path dir, String branch) throws IOException {
        try {
            Process check = new ProcessBuilder("git", "rev-parse", "--is-inside-work-tree").directory(dir.toFile()).start();
            if (!check.waitFor(20, TimeUnit.SECONDS) || check.exitValue() != 0) return;
            Process p = new ProcessBuilder("git", "checkout", "-B", branch).directory(dir.toFile()).redirectErrorStream(true).start();
            p.waitFor(30, TimeUnit.SECONDS);
            if (p.exitValue() != 0) {
                throw new IOException("Could not switch to branch " + branch + ": " + new String(p.getInputStream().readAllBytes()).trim());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            if (e.getMessage() != null && e.getMessage().startsWith("Could not switch")) throw e;
            // Git not installed: write files without a branch.
        }
    }
}

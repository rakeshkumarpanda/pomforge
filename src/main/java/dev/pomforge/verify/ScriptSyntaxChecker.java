package dev.pomforge.verify;

import dev.pomforge.model.TargetLanguage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Checks Python and JavaScript syntax with the interpreter installed on the machine, and TypeScript with
 * tsc when it is on the PATH. When none is installed the gate is skipped and the report says so.
 */
public final class ScriptSyntaxChecker {

    private ScriptSyntaxChecker() {
    }

    public static CheckResult check(TargetLanguage lang, String fileName, String source, String testName, String testSource) {
        try {
            Path dir = Files.createTempDirectory("pomforge-check");
            try {
                return switch (lang) {
                    case PYTHON -> python(dir, fileName, source, testName, testSource);
                    case JAVASCRIPT -> node(dir, fileName, source, testName, testSource);
                    case TYPESCRIPT -> tsc(dir, fileName, source);
                    case JAVA -> CheckResult.skipped("Compile", "Use JavaCompileChecker for Java");
                };
            } finally {
                try (var s = Files.walk(dir)) {
                    s.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
                }
            }
        } catch (IOException e) {
            return CheckResult.skipped("Compile", "Temporary folder could not be created: " + e.getMessage());
        }
    }

    private static CheckResult python(Path dir, String fileName, String source, String testName, String testSource) throws IOException {
        Path a = dir.resolve(fileName);
        Path b = dir.resolve(testName);
        Files.writeString(a, source);
        Files.writeString(b, testSource);
        for (String exe : List.of("python3", "python", "py")) {
            Run r = run(dir, exe, "-m", "py_compile", a.toString(), b.toString());
            if (r == null) continue;
            return r.code == 0 ? CheckResult.passed("Compile", "Python syntax check passed (" + exe + " -m py_compile)")
                    : CheckResult.failed("Compile", r.output);
        }
        return CheckResult.skipped("Compile", "Python is not installed, so the syntax check did not run");
    }

    private static CheckResult node(Path dir, String fileName, String source, String testName, String testSource) throws IOException {
        // .mjs lets node parse ES module syntax without a package.json. CommonJS files parse either way.
        boolean esm = source.contains("export class") || testSource.contains("import ");
        Path a = dir.resolve(fileName.replaceAll("\\.js$", esm ? ".mjs" : ".cjs"));
        Path b = dir.resolve(testName.replaceAll("\\.js$", esm ? ".mjs" : ".cjs"));
        Files.writeString(a, source);
        Files.writeString(b, testSource);
        List<String> errors = new ArrayList<>();
        for (Path p : List.of(a, b)) {
            Run r = run(dir, "node", "--check", p.toString());
            if (r == null) return CheckResult.skipped("Compile", "Node.js is not installed, so the syntax check did not run");
            if (r.code != 0) errors.add(r.output);
        }
        return errors.isEmpty() ? CheckResult.passed("Compile", "JavaScript syntax check passed (node --check)")
                : CheckResult.failed("Compile", String.join("\n", errors));
    }

    private static CheckResult tsc(Path dir, String fileName, String source) throws IOException {
        Path a = dir.resolve(fileName);
        Files.writeString(a, source);
        Run r = run(dir, "tsc", "--noEmit", "--skipLibCheck", "--target", "es2020", "--moduleResolution", "node", a.toString());
        if (r == null) return CheckResult.skipped("Compile", "TypeScript compiler (tsc) is not on the PATH, so the type check did not run");
        // Without node_modules the Playwright types are missing. Only syntax errors (TS1xxx) count as failures.
        List<String> syntax = r.output.lines().filter(l -> l.matches(".*error TS1\\d{3}.*")).toList();
        return syntax.isEmpty() ? CheckResult.passed("Compile", "TypeScript syntax check passed (tsc)")
                : CheckResult.failed("Compile", String.join("\n", syntax));
    }

    private record Run(int code, String output) {
    }

    private static Run run(Path dir, String... cmd) {
        try {
            Process p = new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true).start();
            if (!p.waitFor(60, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return new Run(1, "timed out");
            }
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).replace(dir.toString(), "");
            return new Run(p.exitValue(), out.trim());
        } catch (IOException e) {
            return null; // not installed
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }
}

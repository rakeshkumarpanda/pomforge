package dev.pomforge.verify;

import dev.pomforge.style.StyleProfile;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Compiles generated Java in memory against Playwright. When the base class or step annotation from the
 * samples is not available, small stand-ins are compiled with it and the report says so.
 */
public final class JavaCompileChecker {

    private JavaCompileChecker() {
    }

    public static CheckResult check(String className, String source, String smokeName, String smokeSource, StyleProfile style, Path projectRoot) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) return CheckResult.skipped("Compile", "No Java compiler in this runtime");
        List<JavaFileObject> units = new ArrayList<>();
        String pkg = style.packageName.isBlank() ? "" : style.packageName + ".";
        units.add(new Src(pkg + className, source));
        CheckResult result = new CheckResult("Compile", CheckResult.Status.PASSED);
        if (!style.baseClass.isBlank()) {
            Optional<Path> real = find(projectRoot, style.baseClass + ".java");
            String baseSrc = null;
            if (real.isPresent()) {
                try {
                    baseSrc = Files.readString(real.get());
                    result.messages.add("Compiled with your " + style.baseClass + " from " + real.get().getFileName());
                } catch (IOException ignored) {
                    // use the stand-in
                }
            }
            if (baseSrc == null || baseSrc.contains("import io.") || baseSrc.contains("import org.slf4j")) {
                baseSrc = baseStub(style);
                result.messages.add("Compiled against a stand-in for " + style.baseClass + ". Run your build to confirm.");
            }
            units.add(new Src(pkg + style.baseClass, baseSrc));
        }
        if (!style.stepAnnotationImport.isBlank()) {
            String fq = style.stepAnnotationImport;
            int dot = fq.lastIndexOf('.');
            units.add(new Src(fq, "package " + fq.substring(0, dot) + ";\npublic @interface " + fq.substring(dot + 1) + " { String value() default \"\"; }\n"));
        }
        DiagnosticCollector<JavaFileObject> diags = new DiagnosticCollector<>();
        try (StandardJavaFileManager fm = compiler.getStandardFileManager(diags, Locale.ROOT, null)) {
            Path out = Files.createTempDirectory("pomforge-compile");
            List<String> opts = List.of("-classpath", System.getProperty("java.class.path"), "-d", out.toString(), "-proc:none", "-Xlint:none");
            boolean ok = compiler.getTask(null, fm, diags, opts, null, units).call();
            deleteTree(out);
            if (!ok) {
                result.status = CheckResult.Status.FAILED;
                for (Diagnostic<? extends JavaFileObject> d : diags.getDiagnostics()) {
                    if (d.getKind() == Diagnostic.Kind.ERROR) {
                        String file = d.getSource() == null ? "" : d.getSource().getName();
                        result.messages.add(file + ":" + d.getLineNumber() + " " + d.getMessage(Locale.ROOT));
                    }
                }
            }
        } catch (IOException e) {
            return CheckResult.skipped("Compile", "Compiler could not run: " + e.getMessage());
        }
        // The smoke test needs JUnit or TestNG, which the app does not ship. Check its syntax only.
        if (smokeSource != null) {
            var parse = new com.github.javaparser.JavaParser().parse(smokeSource);
            if (!parse.isSuccessful()) {
                result.status = CheckResult.Status.FAILED;
                result.messages.add(smokeName + " has a syntax error: " + parse.getProblems().get(0).getMessage());
            }
        }
        if (result.status == CheckResult.Status.PASSED) result.messages.add(0, className + ".java compiles against Playwright for Java");
        return result;
    }

    static String baseStub(StyleProfile s) {
        String pkg = s.packageName.isBlank() ? "" : "package " + s.packageName + ";\n";
        String wait = s.waitHelper.isBlank() ? "" : "  protected void " + s.waitHelper + "(com.microsoft.playwright.Locator l) { l.waitFor(); }\n";
        return pkg + "public class " + s.baseClass + " {\n"
                + "  protected final com.microsoft.playwright.Page " + s.pageField + ";\n"
                + "  public " + s.baseClass + "(com.microsoft.playwright.Page " + s.pageField + ") { this." + s.pageField + " = " + s.pageField + "; }\n"
                + wait + "}\n";
    }

    private static Optional<Path> find(Path root, String fileName) {
        if (root == null || !Files.isDirectory(root)) return Optional.empty();
        try (Stream<Path> s = Files.walk(root, 12)) {
            return s.filter(p -> p.getFileName().toString().equals(fileName))
                    .filter(p -> !p.toString().contains("node_modules") && !p.toString().contains("/target/"))
                    .findFirst();
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    private static void deleteTree(Path p) {
        try (Stream<Path> s = Files.walk(p)) {
            s.sorted(java.util.Comparator.reverseOrder()).forEach(x -> x.toFile().delete());
        } catch (IOException ignored) {
            // temp folder, the OS cleans it
        }
    }

    private static final class Src extends SimpleJavaFileObject {
        private final String code;

        Src(String fqName, String code) {
            super(URI.create("string:///" + fqName.replace('.', '/') + Kind.SOURCE.extension), Kind.SOURCE);
            this.code = code;
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return code;
        }
    }
}

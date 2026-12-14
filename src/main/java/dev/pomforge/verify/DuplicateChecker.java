package dev.pomforge.verify;

import dev.pomforge.generate.PageModel;
import dev.pomforge.model.PageElement;
import dev.pomforge.model.TargetLanguage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Looks through the project's existing page objects for the same class or the same locators. */
public final class DuplicateChecker {

    private DuplicateChecker() {
    }

    public static CheckResult check(PageModel m, Path projectRoot, String fileName) {
        if (projectRoot == null || !Files.isDirectory(projectRoot)) return CheckResult.skipped("Duplicates", "No project folder chosen");
        TargetLanguage lang = m.lang();
        List<Path> files = new ArrayList<>();
        try (Stream<Path> s = Files.walk(projectRoot, 14)) {
            s.filter(Files::isRegularFile)
                    .filter(p -> lang == TargetLanguage.fromFileName(p.getFileName().toString()))
                    .filter(p -> {
                        String t = p.toString();
                        return !t.contains("node_modules") && !t.contains("/target/") && !t.contains("\\target\\") && !t.contains(".venv");
                    })
                    .limit(5000)
                    .forEach(files::add);
        } catch (IOException e) {
            return CheckResult.skipped("Duplicates", "Project folder could not be read: " + e.getMessage());
        }
        CheckResult r = new CheckResult("Duplicates", CheckResult.Status.PASSED);
        for (Path f : files) {
            if (f.getFileName().toString().equals(fileName)) {
                r.status = CheckResult.Status.FAILED;
                r.messages.add("A file named " + fileName + " already exists at " + projectRoot.relativize(f) + ". Review before overwriting.");
            }
            String text;
            try {
                if (Files.size(f) > 500_000) continue;
                text = Files.readString(f);
            } catch (IOException e) {
                continue;
            }
            for (PageElement e : m.elements) {
                String expr = e.primary.spec.render(lang, "");
                String needle = expr.startsWith(".") ? expr.substring(1) : expr;
                if (needle.length() > 18 && text.contains(needle)) {
                    r.status = CheckResult.Status.FAILED;
                    r.messages.add(e.fieldName + " uses a locator already defined in " + projectRoot.relativize(f) + ". Consider reusing that page object or component.");
                }
            }
        }
        if (r.status == CheckResult.Status.PASSED) r.messages.add("No duplicates found in " + files.size() + " existing files");
        return r;
    }
}

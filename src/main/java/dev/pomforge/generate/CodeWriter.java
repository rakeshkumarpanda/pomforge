package dev.pomforge.generate;

import dev.pomforge.model.TargetLanguage;

/** Writes the page object and smoke test for one language. */
public interface CodeWriter {
    String pageObjectFileName(PageModel model);

    String pageObject(PageModel model);

    String smokeTestFileName(PageModel model);

    String smokeTest(PageModel model);

    static CodeWriter forLanguage(TargetLanguage lang) {
        return switch (lang) {
            case JAVA -> new JavaWriter();
            case PYTHON -> new PythonWriter();
            case JAVASCRIPT -> new ScriptWriter(false);
            case TYPESCRIPT -> new ScriptWriter(true);
        };
    }
}

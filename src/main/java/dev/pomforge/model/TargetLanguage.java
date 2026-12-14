package dev.pomforge.model;

/** Languages POMForge can write page objects in. All of them use Playwright. */
public enum TargetLanguage {
    JAVA("Java", ".java"),
    PYTHON("Python", ".py"),
    JAVASCRIPT("JavaScript", ".js"),
    TYPESCRIPT("TypeScript", ".ts");

    public final String label;
    public final String extension;

    TargetLanguage(String label, String extension) {
        this.label = label;
        this.extension = extension;
    }

    public static TargetLanguage fromFileName(String name) {
        String n = name.toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".java")) return JAVA;
        if (n.endsWith(".py")) return PYTHON;
        if (n.endsWith(".ts")) return TYPESCRIPT;
        if (n.endsWith(".js") || n.endsWith(".mjs") || n.endsWith(".cjs")) return JAVASCRIPT;
        return null;
    }

    @Override
    public String toString() {
        return label;
    }
}

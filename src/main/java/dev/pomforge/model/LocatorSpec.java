package dev.pomforge.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A locator described as data. It can be turned into Java source for the page object
 * and resolved against a live page for validation, so both always agree.
 */
public final class LocatorSpec {
    public final Strategy strategy;
    /** Test id, label, placeholder, text, CSS selector or XPath, depending on the strategy. */
    public final String value;
    /** Playwright AriaRole constant name for ROLE, such as BUTTON. Null otherwise. */
    public final String role;
    /** Accessible name for ROLE. May be empty when the role alone is unique. */
    public final String roleName;
    /** Iframe selectors that scope this locator, outermost first. */
    public final List<String> framePath;

    public LocatorSpec(Strategy strategy, String value, String role, String roleName, List<String> framePath) {
        this.strategy = strategy;
        this.value = value == null ? "" : value;
        this.role = role;
        this.roleName = roleName == null ? "" : roleName;
        this.framePath = framePath == null ? List.of() : List.copyOf(framePath);
    }

    public static LocatorSpec of(Strategy s, String value, List<String> frames) {
        return new LocatorSpec(s, value, null, null, frames);
    }

    public static LocatorSpec role(String role, String name, List<String> frames) {
        return new LocatorSpec(Strategy.ROLE, "", role, name, frames);
    }

    /** Java expression rooted at the given variable, for example {@code page.getByTestId("login")}. */
    public String toJava(String rootVar) {
        return render(TargetLanguage.JAVA, rootVar);
    }

    /** Source code for this locator in the given language, rooted at an expression such as {@code page} or {@code self.page}. */
    public String render(TargetLanguage lang, String root) {
        return switch (lang) {
            case JAVA -> renderJava(root);
            case PYTHON -> renderPython(root);
            case JAVASCRIPT, TYPESCRIPT -> renderJs(root, true);
        };
    }

    private String renderJava(String rootVar) {
        StringBuilder sb = new StringBuilder(rootVar);
        for (String frame : framePath) {
            sb.append(".frameLocator(").append(q(frame)).append(')');
        }
        String owner = framePath.isEmpty() ? "Page" : "FrameLocator";
        switch (strategy) {
            case TEST_ID -> sb.append(".getByTestId(").append(q(value)).append(')');
            case ROLE -> {
                sb.append(".getByRole(AriaRole.").append(role);
                if (!roleName.isEmpty()) {
                    sb.append(", new ").append(owner).append(".GetByRoleOptions().setName(").append(q(roleName)).append(").setExact(true)");
                }
                sb.append(')');
            }
            case LABEL -> sb.append(".getByLabel(").append(q(value)).append(", new ").append(owner).append(".GetByLabelOptions().setExact(true))");
            case PLACEHOLDER -> sb.append(".getByPlaceholder(").append(q(value)).append(", new ").append(owner).append(".GetByPlaceholderOptions().setExact(true))");
            case TEXT -> sb.append(".getByText(").append(q(value)).append(", new ").append(owner).append(".GetByTextOptions().setExact(true))");
            case CSS -> sb.append(".locator(").append(q(value)).append(')');
            case XPATH -> sb.append(".locator(").append(q("xpath=" + value)).append(')');
        }
        return sb.toString();
    }

    /** JavaScript or TypeScript source using single or double quoted strings. */
    public String renderJs(String root, boolean singleQuotes) {
        java.util.function.UnaryOperator<String> sq = singleQuotes ? LocatorSpec::sq : LocatorSpec::q;
        StringBuilder sb = new StringBuilder(root);
        for (String frame : framePath) sb.append(".frameLocator(").append(sq.apply(frame)).append(')');
        switch (strategy) {
            case TEST_ID -> sb.append(".getByTestId(").append(sq.apply(value)).append(')');
            case ROLE -> {
                sb.append(".getByRole(").append(sq.apply(role.toLowerCase(java.util.Locale.ROOT)));
                if (!roleName.isEmpty()) sb.append(", { name: ").append(sq.apply(roleName)).append(", exact: true }");
                sb.append(')');
            }
            case LABEL -> sb.append(".getByLabel(").append(sq.apply(value)).append(", { exact: true })");
            case PLACEHOLDER -> sb.append(".getByPlaceholder(").append(sq.apply(value)).append(", { exact: true })");
            case TEXT -> sb.append(".getByText(").append(sq.apply(value)).append(", { exact: true })");
            case CSS -> sb.append(".locator(").append(sq.apply(value)).append(')');
            case XPATH -> sb.append(".locator(").append(sq.apply("xpath=" + value)).append(')');
        }
        return sb.toString();
    }

    private String renderPython(String root) {
        StringBuilder sb = new StringBuilder(root);
        for (String frame : framePath) sb.append(".frame_locator(").append(q(frame)).append(')');
        switch (strategy) {
            case TEST_ID -> sb.append(".get_by_test_id(").append(q(value)).append(')');
            case ROLE -> {
                sb.append(".get_by_role(").append(q(role.toLowerCase(java.util.Locale.ROOT)));
                if (!roleName.isEmpty()) sb.append(", name=").append(q(roleName)).append(", exact=True");
                sb.append(')');
            }
            case LABEL -> sb.append(".get_by_label(").append(q(value)).append(", exact=True)");
            case PLACEHOLDER -> sb.append(".get_by_placeholder(").append(q(value)).append(", exact=True)");
            case TEXT -> sb.append(".get_by_text(").append(q(value)).append(", exact=True)");
            case CSS -> sb.append(".locator(").append(q(value)).append(')');
            case XPATH -> sb.append(".locator(").append(q("xpath=" + value)).append(')');
        }
        return sb.toString();
    }

    /** Single quoted JavaScript string literal. */
    public static String sq(String s) {
        String d = q(s);
        String inner = d.substring(1, d.length() - 1).replace("\\\"", "\"").replace("'", "\\'");
        return "'" + inner + "'";
    }

    /** Short human readable form for tables and reports. */
    public String display() {
        String core = switch (strategy) {
            case TEST_ID -> "getByTestId(\"" + value + "\")";
            case ROLE -> "getByRole(" + role + (roleName.isEmpty() ? "" : ", \"" + roleName + "\"") + ")";
            case LABEL -> "getByLabel(\"" + value + "\")";
            case PLACEHOLDER -> "getByPlaceholder(\"" + value + "\")";
            case TEXT -> "getByText(\"" + value + "\")";
            case CSS -> "locator(\"" + value + "\")";
            case XPATH -> "xpath(\"" + value + "\")";
        };
        if (framePath.isEmpty()) return core;
        return "frame(" + String.join(" > ", framePath) + ")." + core;
    }

    /** Java string literal with escaping. */
    public static String q(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof LocatorSpec other)) return false;
        return strategy == other.strategy && value.equals(other.value) && Objects.equals(role, other.role)
                && roleName.equals(other.roleName) && framePath.equals(other.framePath);
    }

    @Override
    public int hashCode() {
        return Objects.hash(strategy, value, role, roleName, framePath);
    }

    @Override
    public String toString() {
        return display();
    }

    public List<String> framePathCopy() {
        return new ArrayList<>(framePath);
    }
}

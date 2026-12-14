package dev.pomforge.locate;

import dev.pomforge.model.CapturedElement;
import dev.pomforge.model.LocatorSpec;
import dev.pomforge.model.Strategy;
import dev.pomforge.prune.Masker;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Builds locator candidates for an element in the configured priority order. */
public class CandidateGenerator {

    private static final Set<String> KNOWN_ROLES = Set.of(
            "ALERT", "ALERTDIALOG", "APPLICATION", "ARTICLE", "BANNER", "BLOCKQUOTE", "BUTTON", "CAPTION", "CELL", "CHECKBOX",
            "CODE", "COLUMNHEADER", "COMBOBOX", "COMPLEMENTARY", "CONTENTINFO", "DEFINITION", "DELETION", "DIALOG", "DIRECTORY",
            "DOCUMENT", "EMPHASIS", "FEED", "FIGURE", "FORM", "GENERIC", "GRID", "GRIDCELL", "GROUP", "HEADING", "IMG", "INSERTION",
            "LINK", "LIST", "LISTBOX", "LISTITEM", "LOG", "MAIN", "MARQUEE", "MATH", "METER", "MENU", "MENUBAR", "MENUITEM",
            "MENUITEMCHECKBOX", "MENUITEMRADIO", "NAVIGATION", "NONE", "NOTE", "OPTION", "PARAGRAPH", "PRESENTATION",
            "PROGRESSBAR", "RADIO", "RADIOGROUP", "REGION", "ROW", "ROWGROUP", "ROWHEADER", "SCROLLBAR", "SEARCH", "SEARCHBOX",
            "SEPARATOR", "SLIDER", "SPINBUTTON", "STATUS", "STRONG", "SUBSCRIPT", "SUPERSCRIPT", "SWITCH", "TAB", "TABLE",
            "TABLIST", "TABPANEL", "TERM", "TEXTBOX", "TIME", "TIMER", "TOOLBAR", "TOOLTIP", "TREE", "TREEGRID", "TREEITEM");

    private final List<Strategy> priority;
    private final String testIdAttribute;

    public CandidateGenerator() {
        this(List.of(Strategy.values()), "data-testid");
    }

    public CandidateGenerator(List<Strategy> priority, String testIdAttribute) {
        this.priority = List.copyOf(priority);
        this.testIdAttribute = testIdAttribute == null || testIdAttribute.isBlank() ? "data-testid" : testIdAttribute;
    }

    public static String ariaRole(String role) {
        if (role == null || role.isBlank()) return null;
        String r = role.trim().toUpperCase(Locale.ROOT);
        return KNOWN_ROLES.contains(r) ? r : null;
    }

    /** True when text is safe and stable enough to appear in a locator. */
    static boolean usableText(String s, int maxLen) {
        return s != null && !s.isBlank() && s.length() <= maxLen && !Masker.containsSensitive(s) && !DynamicValueDetector.isDynamic(s)
                && !s.matches(".*\\d{2,}.*\\d{2,}.*"); // counters, prices and dates change often
    }

    public List<LocatorSpec> candidates(CapturedElement e) {
        Set<LocatorSpec> out = new LinkedHashSet<>();
        List<String> frames = e.framePath;
        for (Strategy s : priority) {
            switch (s) {
                case TEST_ID -> {
                    String v = e.attr(testIdAttribute);
                    if (!v.isBlank() && !DynamicValueDetector.isDynamic(v)) {
                        if ("data-testid".equals(testIdAttribute)) out.add(LocatorSpec.of(Strategy.TEST_ID, v, frames));
                        else out.add(LocatorSpec.of(Strategy.CSS, "[" + testIdAttribute + "=" + cssString(v) + "]", frames));
                    }
                }
                case ROLE -> {
                    String role = ariaRole(e.role);
                    if (role != null) {
                        if (usableText(e.name, 80)) out.add(LocatorSpec.role(role, e.name, frames));
                        else if (e.name.isBlank()) out.add(LocatorSpec.role(role, "", frames));
                    }
                }
                case LABEL -> {
                    if (isFormControl(e) && usableText(e.labelText, 60)) out.add(LocatorSpec.of(Strategy.LABEL, e.labelText, frames));
                }
                case PLACEHOLDER -> {
                    String p = e.attr("placeholder");
                    if (usableText(p, 60)) out.add(LocatorSpec.of(Strategy.PLACEHOLDER, p, frames));
                }
                case TEXT -> {
                    if (!isFormControl(e) && usableText(e.text, 50)) out.add(LocatorSpec.of(Strategy.TEXT, e.text, frames));
                }
                case CSS -> out.addAll(cssCandidates(e, frames));
                case XPATH -> {
                    if (!e.xpath.isBlank() && !e.inShadow) out.add(LocatorSpec.of(Strategy.XPATH, e.xpath, frames));
                }
            }
        }
        return new ArrayList<>(out);
    }

    private List<LocatorSpec> cssCandidates(CapturedElement e, List<String> frames) {
        List<LocatorSpec> out = new ArrayList<>();
        String tag = e.tag;
        for (String a : List.of("data-test", "data-test-id", "data-qa", "data-cy", "data-testid")) {
            String v = e.attr(a);
            if (!v.isBlank() && !DynamicValueDetector.isDynamic(v)) out.add(LocatorSpec.of(Strategy.CSS, "[" + a + "=" + cssString(v) + "]", frames));
        }
        String id = e.attr("id");
        if (!id.isBlank() && !DynamicValueDetector.isDynamic(id)) {
            out.add(LocatorSpec.of(Strategy.CSS, id.matches("[A-Za-z_][A-Za-z0-9_-]*") ? "#" + id : "[id=" + cssString(id) + "]", frames));
        }
        String name = e.attr("name");
        if (!name.isBlank() && !DynamicValueDetector.isDynamic(name)) out.add(LocatorSpec.of(Strategy.CSS, tag + "[name=" + cssString(name) + "]", frames));
        String aria = e.attr("aria-label");
        if (usableText(aria, 60)) out.add(LocatorSpec.of(Strategy.CSS, tag + "[aria-label=" + cssString(aria) + "]", frames));
        String href = e.attr("href");
        if ("a".equals(tag) && !href.isBlank() && href.length() < 80 && !href.startsWith("javascript") && !href.equals("#")
                && !Masker.containsSensitive(href) && !DynamicValueDetector.isDynamic(href)) {
            out.add(LocatorSpec.of(Strategy.CSS, "a[href=" + cssString(href) + "]", frames));
        }
        if ("input".equals(tag) && !e.attr("type").isBlank()) {
            List<String> classes = DynamicValueDetector.stableClasses(e.attr("class"));
            String typeSel = "input[type=" + cssString(e.attr("type")) + "]";
            out.add(LocatorSpec.of(Strategy.CSS, typeSel, frames));
            if (!classes.isEmpty()) out.add(LocatorSpec.of(Strategy.CSS, typeSel + "." + String.join(".", classes.subList(0, Math.min(2, classes.size()))), frames));
        }
        List<String> classes = DynamicValueDetector.stableClasses(e.attr("class"));
        if (!classes.isEmpty()) out.add(LocatorSpec.of(Strategy.CSS, tag + "." + String.join(".", classes.subList(0, Math.min(3, classes.size()))), frames));
        return out;
    }

    static boolean isFormControl(CapturedElement e) {
        return Set.of("input", "select", "textarea").contains(e.tag)
                || Set.of("textbox", "searchbox", "combobox", "checkbox", "radio", "switch", "slider", "spinbutton", "listbox").contains(e.role);
    }

    static String cssString(String v) {
        return "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}

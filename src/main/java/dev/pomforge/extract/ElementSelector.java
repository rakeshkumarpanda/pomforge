package dev.pomforge.extract;

import dev.pomforge.generate.ElementKind;
import dev.pomforge.generate.Names;
import dev.pomforge.model.CapturedElement;
import dev.pomforge.model.PageElement;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Decides which captured elements belong in the page object and folds repeated items into one entry. */
public final class ElementSelector {

    private static final Set<String> SKIP_TAGS = Set.of("label", "h3");
    /** Container roles describe structure, not something a test interacts with. */
    private static final Set<String> CONTAINER_ROLES = Set.of("tablist", "tabpanel", "list", "listitem", "group", "region",
            "navigation", "form", "table", "rowgroup", "row", "menu", "menubar", "toolbar", "radiogroup", "banner", "main",
            "contentinfo", "complementary", "presentation", "none", "generic", "article", "document", "application", "tree", "grid");

    private ElementSelector() {
    }

    public static List<PageElement> select(List<CapturedElement> captured, int maxElements) {
        Map<String, List<CapturedElement>> groups = new LinkedHashMap<>();
        for (CapturedElement e : captured) {
            if (!e.visible && e.revealedBy == null) continue;          // hidden and never shown
            if (SKIP_TAGS.contains(e.tag)) continue;
            if ("input".equals(e.tag) && "hidden".equals(e.attr("type"))) continue;
            if (CONTAINER_ROLES.contains(e.role) && e.attr("data-testid").isBlank()) continue;
            ElementKind k = ElementKind.of(e);
            boolean described = !e.name.isBlank() || !e.text.isBlank() || !e.attr("id").isBlank() || !e.attr("name").isBlank()
                    || !e.attr("data-testid").isBlank() || !e.attr("placeholder").isBlank();
            if (k == ElementKind.ELEMENT && !described) continue;     // anonymous clickable divs add noise
            if (k == ElementKind.ELEMENT && e.role.isBlank() && e.text.length() > 60) continue;
            groups.computeIfAbsent(groupKey(e), x -> new ArrayList<>()).add(e);
        }
        List<PageElement> out = new ArrayList<>();
        for (List<CapturedElement> g : groups.values()) {
            PageElement pe = new PageElement();
            pe.source = g.get(0);
            pe.conditional = pe.source.isConditional();
            if (g.size() > 1) {
                pe.repeated = true;
                pe.repeatCount = g.size();
            }
            pe.nameWords = new ArrayList<>(Names.baseWords(pe.source));
            pe.group = pe.source.section;
            out.add(pe);
            if (out.size() >= maxElements) break;
        }
        return out;
    }

    /** Elements that share role, name and frame are treated as copies, for example "Add to cart" on every product card. */
    private static String groupKey(CapturedElement e) {
        String name = e.name.isBlank() ? e.attr("data-testid") + e.attr("data-test") : e.name;
        if (name.isBlank()) return "single:" + System.identityHashCode(e);
        return String.join(">", e.framePath) + "|" + e.role + "|" + e.tag + "|" + name + "|" + (e.revealedBy == null ? "" : e.revealedBy);
    }
}

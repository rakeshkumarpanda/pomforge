package dev.pomforge.generate;

import dev.pomforge.model.PageElement;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Language-neutral list of the methods a page object gets. Each writer renders it in its own syntax. */
public final class MethodPlan {

    public enum Kind { FILL, SET_CHECKED, CHECK, SELECT_OPTION, CLICK, GET_TEXT, IS_VISIBLE, COUNT, WAIT_UNTIL_LOADED, LOGIN }

    public record Method(Kind kind, String name, PageElement element, List<PageElement> parts, String description) {
    }

    private MethodPlan() {
    }

    public static List<Method> plan(PageModel model) {
        List<Method> out = new ArrayList<>();
        Set<String> used = new HashSet<>();
        var lang = model.lang();
        if (model.loadMarker != null) {
            out.add(new Method(Kind.WAIT_UNTIL_LOADED, unique(Names.method("wait", List.of("until", "loaded"), null, lang), used),
                    model.loadMarker, List.of(), "Waits until the page has loaded."));
        }
        // Composite login when the page has a user field, a password field and a submit-like button.
        PageElement pass = model.elements.stream().filter(e -> "password".equals(e.source.attr("type"))).findFirst().orElse(null);
        if (pass != null) {
            PageElement user = model.elements.stream().filter(e -> e != pass && ElementKind.of(e.source) == ElementKind.INPUT && !e.repeated)
                    .filter(e -> String.join(" ", e.nameWords).matches(".*(user|email|login|name|account|phone|id).*"))
                    .findFirst().orElse(null);
            PageElement submit = model.elements.stream().filter(e -> ElementKind.of(e.source) == ElementKind.BUTTON && !e.repeated)
                    .filter(e -> String.join(" ", e.nameWords).matches(".*(log|sign|submit|continue|enter).*"))
                    .findFirst().orElse(null);
            if (user != null && submit != null) {
                out.add(new Method(Kind.LOGIN, unique(Names.method("login", List.of(), null, lang), used), null,
                        List.of(user, pass, submit), "Fills the credentials and submits the form."));
            }
        }
        for (PageElement e : model.elements) {
            ElementKind k = ElementKind.of(e.source);
            List<String> w = e.nameWords;
            if (e.repeated) {
                if (k.isClickable()) out.add(m(Kind.CLICK, "click", w, null, e, used, lang, "Clicks the item at the given position, starting at 0."));
                else if (k == ElementKind.INPUT) out.add(m(Kind.FILL, "enter", w, null, e, used, lang, "Fills the field at the given position."));
                else if (k == ElementKind.CHECKBOX) out.add(m(Kind.SET_CHECKED, "set", w, "checked", e, used, lang, "Checks or unchecks the item at the given position."));
                out.add(m(Kind.GET_TEXT, "get", w, "text", e, used, lang, "Returns the text of the item at the given position."));
                out.add(m(Kind.COUNT, "count", w, null, e, used, lang, "Returns how many of these items the page shows."));
                continue;
            }
            switch (k) {
                case INPUT -> out.add(m(Kind.FILL, "enter", w, null, e, used, lang, "Fills the field."));
                case CHECKBOX -> out.add(m(Kind.SET_CHECKED, "set", w, "checked", e, used, lang, "Checks or unchecks the box."));
                case RADIO -> out.add(m(Kind.CHECK, "select", w, null, e, used, lang, "Selects this option."));
                case SELECT -> out.add(m(Kind.SELECT_OPTION, "select", w, null, e, used, lang, "Selects an option by its value or label."));
                case BUTTON, LINK, TAB, MENUITEM, ELEMENT -> out.add(m(Kind.CLICK, "click", w, null, e, used, lang, "Clicks the element."));
                case HEADING, TEXT -> out.add(m(Kind.GET_TEXT, "get", w, "text", e, used, lang, "Returns the visible text."));
                case FRAME -> {
                }
            }
            if (k != ElementKind.FRAME) {
                String suffix = model.style.fieldSuffixes.getOrDefault(k.suffixKey, "");
                List<String> withKind = new ArrayList<>(w);
                List<String> sw = Names.words(suffix.replaceAll("([a-z])([A-Z])", "$1 $2"));
                if (!sw.isEmpty() && !withKind.isEmpty() && !withKind.get(withKind.size() - 1).equals(sw.get(sw.size() - 1))) withKind.addAll(sw);
                out.add(m(Kind.IS_VISIBLE, "is", withKind, "visible", e, used, lang, "Tells whether the element is visible."));
            }
        }
        return out;
    }

    private static Method m(Kind kind, String verb, List<String> words, String tail, PageElement e, Set<String> used,
                            dev.pomforge.model.TargetLanguage lang, String description) {
        return new Method(kind, unique(Names.method(verb, words, tail, lang), used), e, List.of(), description);
    }

    static String unique(String name, Set<String> used) {
        String n = name;
        int i = 2;
        while (!used.add(n.toLowerCase(Locale.ROOT))) n = name + (name.contains("_") ? "_" : "") + i++;
        return n;
    }
}

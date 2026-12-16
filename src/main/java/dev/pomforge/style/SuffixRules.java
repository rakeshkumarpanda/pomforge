package dev.pomforge.style;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Maps field name endings seen in samples to the element kind they describe. */
final class SuffixRules {
    /** Ordered so longer endings win, for example CheckBox before Box. */
    static final Map<String, String> SYNONYMS = new LinkedHashMap<>();

    static {
        for (String s : List.of("CheckBox", "Checkbox", "Chk", "Chkbox")) SYNONYMS.put(s, "checkbox");
        for (String s : List.of("Dropdown", "DropDown", "Select", "Combo", "Combobox", "ComboBox")) SYNONYMS.put(s, "select");
        for (String s : List.of("MenuItem")) SYNONYMS.put(s, "menuitem");
        for (String s : List.of("Button", "Btn")) SYNONYMS.put(s, "button");
        for (String s : List.of("TextBox", "Textbox", "Input", "Field", "Txt", "Box")) SYNONYMS.put(s, "input");
        for (String s : List.of("Link", "Lnk", "Anchor")) SYNONYMS.put(s, "link");
        for (String s : List.of("Radio", "RadioButton", "Rdo")) SYNONYMS.put(s, "radio");
        for (String s : List.of("Tab")) SYNONYMS.put(s, "tab");
        for (String s : List.of("Heading", "Header", "Title")) SYNONYMS.put(s, "heading");
        for (String s : List.of("Message", "Msg", "Label", "Text", "Error", "Alert")) SYNONYMS.put(s, "text");
    }

    private SuffixRules() {
    }

    /** Returns {kind, suffix} for a camelCase or snake_case field name, or null. */
    static String[] match(String fieldName) {
        String camel = fieldName.contains("_") ? snakeToPascal(fieldName) : fieldName;
        String best = null;
        for (String suffix : SYNONYMS.keySet()) {
            if (camel.endsWith(suffix) && camel.length() > suffix.length() && (best == null || suffix.length() > best.length())) {
                best = suffix;
            }
        }
        return best == null ? null : new String[]{SYNONYMS.get(best), best};
    }

    static String snakeToPascal(String s) {
        StringBuilder sb = new StringBuilder();
        for (String part : s.split("_")) {
            if (part.isEmpty()) continue;
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1).toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }
}

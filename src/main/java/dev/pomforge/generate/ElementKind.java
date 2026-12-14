package dev.pomforge.generate;

import dev.pomforge.model.CapturedElement;

/** What kind of control an element is. Decides its field suffix and the methods generated for it. */
public enum ElementKind {
    INPUT("input"), CHECKBOX("checkbox"), RADIO("radio"), SELECT("select"), BUTTON("button"), LINK("link"),
    TAB("tab"), MENUITEM("menuitem"), HEADING("heading"), TEXT("text"), FRAME("frame"), ELEMENT("element");

    /** Key into {@code StyleProfile.fieldSuffixes}. */
    public final String suffixKey;

    ElementKind(String suffixKey) {
        this.suffixKey = suffixKey;
    }

    public static ElementKind of(CapturedElement e) {
        String role = e.role == null ? "" : e.role;
        String type = e.attr("type");
        if ("iframe".equals(e.tag)) return FRAME;
        if ("select".equals(e.tag) || "listbox".equals(role)) return SELECT;
        switch (role) {
            case "textbox", "searchbox", "spinbutton" -> {
                return INPUT;
            }
            case "combobox" -> {
                return "input".equals(e.tag) ? INPUT : SELECT;
            }
            case "checkbox", "switch", "menuitemcheckbox" -> {
                return CHECKBOX;
            }
            case "radio", "menuitemradio" -> {
                return RADIO;
            }
            case "button" -> {
                return BUTTON;
            }
            case "link" -> {
                return LINK;
            }
            case "tab" -> {
                return TAB;
            }
            case "menuitem", "option", "treeitem" -> {
                return MENUITEM;
            }
            case "heading" -> {
                return HEADING;
            }
            case "alert", "status", "log", "note", "tooltip" -> {
                return TEXT;
            }
            default -> {
            }
        }
        if ("input".equals(e.tag)) {
            if ("password".equals(type) || "email".equals(type) || "text".equals(type) || type.isEmpty() || "date".equals(type)
                    || "time".equals(type) || "datetime-local".equals(type) || "month".equals(type) || "week".equals(type)) return INPUT;
            if ("file".equals(type)) return INPUT;
        }
        if ("textarea".equals(e.tag)) return INPUT;
        if ("label".equals(e.tag)) return TEXT;
        return ELEMENT;
    }

    public boolean isClickable() {
        return this == BUTTON || this == LINK || this == TAB || this == MENUITEM || this == ELEMENT;
    }

    public boolean isReadable() {
        return this == HEADING || this == TEXT;
    }
}

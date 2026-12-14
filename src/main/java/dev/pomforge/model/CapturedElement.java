package dev.pomforge.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One element found on the captured page, with the raw facts used to build locators. */
public class CapturedElement {
    public int id;
    public String tag = "";
    public String role = "";
    public String name = "";
    public String text = "";
    public String labelText = "";
    public Map<String, String> attrs = new LinkedHashMap<>();
    public int x;
    public int y;
    public int width;
    public int height;
    public boolean visible;
    public boolean inShadow;
    public String shadowHostTag = "";
    public String cssPath = "";
    public String xpath = "";
    public String section = "";
    /** CSS selectors of the iframes that contain this element, outermost first. Empty for the main frame. */
    public List<String> framePath = new ArrayList<>();
    /** Description of the action that revealed this element, or null when it is present on load. */
    public String revealedBy;

    public String attr(String key) {
        String v = attrs.get(key);
        return v == null ? "" : v;
    }

    public boolean isConditional() {
        return revealedBy != null;
    }

    /** Short description used in prompts and the review screen. */
    public String describe() {
        StringBuilder sb = new StringBuilder();
        sb.append(role.isEmpty() ? tag : role);
        if (!name.isEmpty()) sb.append(" \"").append(name).append('"');
        String type = attr("type");
        if (!type.isEmpty() && "input".equals(tag)) sb.append(" type=").append(type);
        return sb.toString();
    }
}

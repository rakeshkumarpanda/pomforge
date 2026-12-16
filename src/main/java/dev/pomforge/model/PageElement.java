package dev.pomforge.model;

import java.util.ArrayList;
import java.util.List;

/** An element chosen for the page object, with its field name and validated locators. */
public class PageElement {
    public CapturedElement source;
    public String fieldName;
    /** Lowercase words the names are built from, for example [sign, in]. */
    public List<String> nameWords = new ArrayList<>();
    /** Optional short purpose from the AI, used in Javadoc. */
    public String purpose = "";
    public ValidatedLocator primary;
    public ValidatedLocator backup;
    public List<ValidatedLocator> alternatives = new ArrayList<>();
    public boolean include = true;
    /** True when the element is shown only after an action such as opening a menu. */
    public boolean conditional;
    /** True for elements that repeat, such as one button per product card. Methods take an index. */
    public boolean repeated;
    public int repeatCount = 1;
    /** Component group such as header or footer, from the AI or the page section. */
    public String group = "";
    public List<String> warnings = new ArrayList<>();

    public int confidence() {
        return primary == null ? 0 : primary.confidence;
    }

    public boolean verified() {
        return primary != null && primary.passes();
    }
}

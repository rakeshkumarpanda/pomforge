package dev.pomforge.model;

import java.util.ArrayList;
import java.util.List;

/** A locator candidate and the outcome of the checks run against the page. */
public class ValidatedLocator {
    public LocatorSpec spec;
    /** Number of matches in the captured state. -1 when validation did not run. */
    public int count = -1;
    public boolean visible;
    /** True when the locator still matched exactly one element after every reload. */
    public boolean stable;
    public boolean dynamicValue;
    public int confidence;
    public boolean validated;
    public List<String> notes = new ArrayList<>();
    /** Expected match count. 1 for normal elements, the number of copies for repeated items such as product cards. */
    public int expected = 1;

    public ValidatedLocator() {
    }

    public ValidatedLocator(LocatorSpec spec) {
        this.spec = spec;
    }

    public boolean unique() {
        return count == expected;
    }

    /** Passes every check the specification requires before code is written. */
    public boolean passes() {
        return validated && unique() && stable && !dynamicValue;
    }
}

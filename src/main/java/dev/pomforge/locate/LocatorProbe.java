package dev.pomforge.locate;

import dev.pomforge.model.LocatorSpec;

/** The page operations validation needs. Kept small so validation logic can be tested without a browser. */
public interface LocatorProbe {
    int count(LocatorSpec spec);

    boolean visible(LocatorSpec spec);

    /** Reloads the page and waits until it is ready again. */
    void reload();
}

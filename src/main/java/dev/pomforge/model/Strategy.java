package dev.pomforge.model;

/** Locator strategies in the default priority order from the specification. */
public enum Strategy {
    TEST_ID(100),
    ROLE(90),
    LABEL(85),
    PLACEHOLDER(78),
    TEXT(70),
    CSS(60),
    XPATH(30);

    /** Starting confidence before stability and check adjustments. */
    public final int baseScore;

    Strategy(int baseScore) {
        this.baseScore = baseScore;
    }
}

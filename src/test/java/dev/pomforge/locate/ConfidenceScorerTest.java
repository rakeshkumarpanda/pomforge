package dev.pomforge.locate;

import dev.pomforge.model.LocatorSpec;
import dev.pomforge.model.Strategy;
import dev.pomforge.model.ValidatedLocator;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConfidenceScorerTest {

    static ValidatedLocator v(LocatorSpec s, boolean ok) {
        ValidatedLocator v = new ValidatedLocator(s);
        v.validated = true;
        v.count = ok ? 1 : 2;
        v.stable = ok;
        v.visible = true;
        return v;
    }

    @Test
    void ordersStrategies() {
        int testId = ConfidenceScorer.score(v(LocatorSpec.of(Strategy.TEST_ID, "a", List.of()), true), false);
        int role = ConfidenceScorer.score(v(LocatorSpec.role("BUTTON", "Go", List.of()), true), false);
        int css = ConfidenceScorer.score(v(LocatorSpec.of(Strategy.CSS, "#go", List.of()), true), false);
        int xpath = ConfidenceScorer.score(v(LocatorSpec.of(Strategy.XPATH, "/html/body", List.of()), true), false);
        assertTrue(testId > role && role > css && css > xpath);
        assertTrue(xpath < 70, "XPath must always be flagged for review");
    }

    @Test
    void failedChecksLowerTheScore() {
        assertTrue(ConfidenceScorer.score(v(LocatorSpec.of(Strategy.TEST_ID, "a", List.of()), false), false) < 70);
        ValidatedLocator unvalidated = new ValidatedLocator(LocatorSpec.of(Strategy.TEST_ID, "a", List.of()));
        assertTrue(ConfidenceScorer.score(unvalidated, false) <= 40);
    }
}

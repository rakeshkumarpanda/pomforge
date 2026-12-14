package dev.pomforge.locate;

import dev.pomforge.model.Strategy;
import dev.pomforge.model.ValidatedLocator;

/** Scores a validated locator from 0 to 100 using strategy, attribute stability and check results. */
public final class ConfidenceScorer {

    private ConfidenceScorer() {
    }

    public static int score(ValidatedLocator v, boolean conditional) {
        if (v.spec == null) return 0;
        int s = v.spec.strategy.baseScore;
        if (v.spec.strategy == Strategy.ROLE && v.spec.roleName.isEmpty()) s -= 15;
        if (v.spec.strategy == Strategy.CSS && v.spec.value.contains(".")) s -= 10;
        if (v.spec.strategy == Strategy.CSS && v.spec.value.startsWith("input[type=") && !v.spec.value.contains(".")) s -= 5;
        if (v.spec.strategy == Strategy.TEXT && v.spec.value.length() > 30) s -= 5;
        if (!v.spec.framePath.isEmpty()) s -= 5;
        if (!v.validated) return Math.min(s, 40);
        if (!v.unique()) s -= 50;
        if (!v.stable) s -= 30;
        if (!v.visible && !conditional) s -= 15;
        if (conditional) s -= 10;
        if (v.dynamicValue) s -= 40;
        if (v.spec.strategy == Strategy.XPATH) s = Math.min(s, 40);
        return Math.max(0, Math.min(100, s));
    }
}

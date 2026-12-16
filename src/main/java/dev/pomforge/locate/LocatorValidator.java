package dev.pomforge.locate;

import dev.pomforge.model.LocatorSpec;
import dev.pomforge.model.PageElement;
import dev.pomforge.model.ValidatedLocator;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Runs the three required checks on every candidate: it matches exactly one element, the element is
 * visible, and it still matches one element after each reload. Picks a primary and a backup locator.
 */
public class LocatorValidator {

    private final LocatorProbe probe;
    private final int reloads;

    public LocatorValidator(LocatorProbe probe, int reloads) {
        this.probe = probe;
        this.reloads = Math.max(0, reloads);
    }

    public void validate(List<PageElement> elements, Map<PageElement, List<LocatorSpec>> candidates, Consumer<String> log) {
        // Pass 1: uniqueness and visibility in the captured state.
        for (PageElement pe : elements) {
            List<ValidatedLocator> all = new ArrayList<>();
            for (LocatorSpec spec : candidates.getOrDefault(pe, List.of())) {
                ValidatedLocator v = new ValidatedLocator(spec);
                v.validated = true;
                v.expected = pe.repeated ? pe.repeatCount : 1;
                v.count = probe.count(spec);
                v.stable = v.unique();
                if (v.unique()) v.visible = pe.repeated || probe.visible(spec);
                else v.notes.add(v.count == 0 ? "matches no element" : "matches " + v.count + " elements, expected " + v.expected);
                all.add(v);
            }
            pe.alternatives = all;
        }
        // Pass 2: stability across reloads, checking every unique candidate so a fallback is ready.
        for (int r = 1; r <= reloads; r++) {
            if (log != null) log.accept("Stability check: reload " + r + " of " + reloads);
            probe.reload();
            for (PageElement pe : elements) {
                if (pe.conditional) continue;
                for (ValidatedLocator v : pe.alternatives) {
                    if (!v.stable) continue;
                    int c = probe.count(v.spec);
                    if (c != v.expected) {
                        v.stable = false;
                        v.notes.add("after reload " + r + " matched " + c + " elements");
                    }
                }
            }
        }
        // Pass 3: choose primary and backup, score everything.
        for (PageElement pe : elements) {
            for (ValidatedLocator v : pe.alternatives) {
                if (pe.conditional && v.unique()) v.notes.add("stability not checked: element appears only after an action");
                v.confidence = ConfidenceScorer.score(v, pe.conditional);
            }
            List<ValidatedLocator> passing = pe.alternatives.stream().filter(ValidatedLocator::passes).toList();
            if (!passing.isEmpty()) {
                pe.primary = passing.get(0);
                pe.backup = passing.stream().skip(1)
                        .filter(v -> v.spec.strategy != pe.primary.spec.strategy)
                        .findFirst().orElse(passing.size() > 1 ? passing.get(1) : null);
                if (!pe.primary.visible && !pe.conditional) {
                    pe.conditional = true;
                    pe.warnings.add("Element is hidden in the captured state. Marked as conditional.");
                }
                if (pe.primary.spec.strategy == dev.pomforge.model.Strategy.XPATH) {
                    pe.warnings.add("Only an XPath locator passed the checks. Please review.");
                }
            } else {
                pe.primary = pe.alternatives.stream().filter(ValidatedLocator::unique).findFirst()
                        .orElse(pe.alternatives.isEmpty() ? null : pe.alternatives.get(0));
                pe.backup = null;
                pe.warnings.add("No locator passed all checks. Left out of the page object unless you include it.");
                pe.include = false;
            }
        }
    }
}

package dev.pomforge.locate;

import dev.pomforge.model.CapturedElement;
import dev.pomforge.model.LocatorSpec;
import dev.pomforge.model.PageElement;
import dev.pomforge.model.Strategy;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LocatorValidatorTest {

    /** Fake page: counts per locator before and after reloads. */
    static class FakeProbe implements LocatorProbe {
        final Map<String, int[]> counts = new HashMap<>();
        final Map<String, Boolean> visible = new HashMap<>();
        int reloads;

        FakeProbe set(String value, int... perLoad) {
            counts.put(value, perLoad);
            return this;
        }

        @Override
        public int count(LocatorSpec spec) {
            int[] c = counts.getOrDefault(spec.value + spec.roleName, new int[]{0});
            return c[Math.min(reloads, c.length - 1)];
        }

        @Override
        public boolean visible(LocatorSpec spec) {
            return visible.getOrDefault(spec.value + spec.roleName, true);
        }

        @Override
        public void reload() {
            reloads++;
        }
    }

    static PageElement element() {
        PageElement pe = new PageElement();
        pe.source = new CapturedElement();
        pe.fieldName = "x";
        return pe;
    }

    @Test
    void picksFirstPassingCandidateAndABackup() {
        PageElement pe = element();
        LocatorSpec a = LocatorSpec.of(Strategy.TEST_ID, "submit", List.of());
        LocatorSpec b = LocatorSpec.role("BUTTON", "Sign in", List.of());
        FakeProbe p = new FakeProbe().set("submit", 1).set("Sign in", 1);
        new LocatorValidator(p, 2).validate(List.of(pe), Map.of(pe, List.of(a, b)), null);
        assertEquals(a, pe.primary.spec);
        assertEquals(b, pe.backup.spec);
        assertTrue(pe.verified());
        assertEquals(100, pe.confidence());
        assertEquals(2, p.reloads);
    }

    @Test
    void fallsBackWhenNotUnique() {
        PageElement pe = element();
        LocatorSpec a = LocatorSpec.of(Strategy.TEXT, "Add", List.of());
        LocatorSpec b = LocatorSpec.of(Strategy.CSS, "#add-1", List.of());
        new LocatorValidator(new FakeProbe().set("Add", 3).set("#add-1", 1), 1).validate(List.of(pe), Map.of(pe, List.of(a, b)), null);
        assertEquals(b, pe.primary.spec);
        assertTrue(pe.alternatives.get(0).notes.get(0).contains("matches 3"));
    }

    @Test
    void fallsBackWhenUnstableAcrossReloads() {
        PageElement pe = element();
        LocatorSpec a = LocatorSpec.of(Strategy.CSS, "#promo-abc", List.of());
        LocatorSpec b = LocatorSpec.role("BUTTON", "Show deals", List.of());
        FakeProbe p = new FakeProbe().set("#promo-abc", 1, 0, 0).set("Show deals", 1, 1, 1);
        new LocatorValidator(p, 2).validate(List.of(pe), Map.of(pe, List.of(a, b)), null);
        assertEquals(b, pe.primary.spec);
        assertFalse(pe.alternatives.get(0).stable);
    }

    @Test
    void excludesElementsWithNoPassingLocator() {
        PageElement pe = element();
        LocatorSpec a = LocatorSpec.of(Strategy.TEXT, "Item", List.of());
        new LocatorValidator(new FakeProbe().set("Item", 2), 1).validate(List.of(pe), Map.of(pe, List.of(a)), null);
        assertFalse(pe.include);
        assertFalse(pe.verified());
        assertFalse(pe.warnings.isEmpty());
    }

    @Test
    void repeatedItemsExpectTheirCount() {
        PageElement pe = element();
        pe.repeated = true;
        pe.repeatCount = 4;
        LocatorSpec a = LocatorSpec.role("BUTTON", "Add to cart", List.of());
        new LocatorValidator(new FakeProbe().set("Add to cart", 4), 1).validate(List.of(pe), Map.of(pe, new ArrayList<>(List.of(a))), null);
        assertTrue(pe.verified());
    }

    @Test
    void hiddenElementIsMarkedConditional() {
        PageElement pe = element();
        LocatorSpec a = LocatorSpec.of(Strategy.TEXT, "Error", List.of());
        FakeProbe p = new FakeProbe().set("Error", 1);
        p.visible.put("Error", false);
        new LocatorValidator(p, 1).validate(List.of(pe), Map.of(pe, List.of(a)), null);
        assertTrue(pe.conditional);
        assertTrue(pe.confidence() < 70);
    }
}

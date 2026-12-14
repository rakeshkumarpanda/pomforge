package dev.pomforge.locate;

import dev.pomforge.model.CapturedElement;
import dev.pomforge.model.LocatorSpec;
import dev.pomforge.model.Strategy;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CandidateGeneratorTest {

    static CapturedElement button(String name) {
        CapturedElement e = new CapturedElement();
        e.tag = "button";
        e.role = "button";
        e.name = name;
        e.text = name;
        return e;
    }

    @Test
    void followsPriorityOrder() {
        CapturedElement e = button("Sign in");
        e.attrs.put("data-testid", "login-submit");
        e.attrs.put("id", "submit");
        e.xpath = "/html[1]/body[1]/button[1]";
        List<LocatorSpec> c = new CandidateGenerator().candidates(e);
        assertEquals(Strategy.TEST_ID, c.get(0).strategy);
        assertEquals(Strategy.ROLE, c.get(1).strategy);
        assertEquals("Sign in", c.get(1).roleName);
        assertEquals(Strategy.XPATH, c.get(c.size() - 1).strategy);
        assertTrue(c.stream().anyMatch(s -> s.strategy == Strategy.CSS && s.value.equals("#submit")));
    }

    @Test
    void skipsDynamicIdsAndClasses() {
        CapturedElement e = button("Cart");
        e.attrs.put("id", "cart-83af2c1");
        e.attrs.put("class", "css-1x2y3z");
        List<LocatorSpec> c = new CandidateGenerator().candidates(e);
        assertTrue(c.stream().noneMatch(s -> s.value.contains("83af2c1") || s.value.contains("css-1x2y3z")));
    }

    @Test
    void neverPutsPersonalDataInALocator() {
        CapturedElement e = button("Logged in as john.doe@example.com");
        List<LocatorSpec> c = new CandidateGenerator().candidates(e);
        assertTrue(c.stream().noneMatch(s -> s.value.contains("@") || s.roleName.contains("@")));
    }

    @Test
    void usesLabelAndPlaceholderForInputs() {
        CapturedElement e = new CapturedElement();
        e.tag = "input";
        e.role = "textbox";
        e.name = "Email";
        e.labelText = "Email";
        e.attrs.put("placeholder", "name@company.org");
        e.attrs.put("type", "email");
        List<LocatorSpec> c = new CandidateGenerator().candidates(e);
        assertTrue(c.stream().anyMatch(s -> s.strategy == Strategy.LABEL && s.value.equals("Email")));
        // The placeholder looks like an email address, so it must not be used.
        assertTrue(c.stream().noneMatch(s -> s.strategy == Strategy.PLACEHOLDER));
    }

    @Test
    void customTestIdAttributeBecomesCss() {
        CapturedElement e = button("Go");
        e.attrs.put("data-qa", "go-button");
        List<LocatorSpec> c = new CandidateGenerator(List.of(Strategy.values()), "data-qa").candidates(e);
        assertEquals(Strategy.CSS, c.get(0).strategy);
        assertEquals("[data-qa=\"go-button\"]", c.get(0).value);
    }

    @Test
    void keepsFramePath() {
        CapturedElement e = button("Subscribe");
        e.framePath = List.of("iframe[title=\"Newsletter\"]");
        new CandidateGenerator().candidates(e).forEach(s -> assertEquals(e.framePath, s.framePath));
    }
}

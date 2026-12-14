package dev.pomforge.extract;

import dev.pomforge.model.CapturedElement;
import dev.pomforge.model.PageElement;
import dev.pomforge.model.TargetLanguage;
import dev.pomforge.style.StyleProfile;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AiNamerTest {

    static List<PageElement> elements() {
        List<PageElement> out = new ArrayList<>();
        for (String n : List.of("Submit", "Logged in as jane@corp.com")) {
            CapturedElement c = new CapturedElement();
            c.tag = "button";
            c.role = "button";
            c.name = n;
            PageElement pe = new PageElement();
            pe.source = c;
            pe.nameWords = new ArrayList<>(List.of("x"));
            out.add(pe);
        }
        return out;
    }

    @Test
    void promptIsMasked() {
        String prompt = AiNamer.buildUserPrompt(elements(), "- button \"Logged in as jane@corp.com\"", "Hi jane@corp.com",
                StyleProfile.defaults(TargetLanguage.JAVA));
        assertFalse(prompt.contains("jane@corp.com"));
        assertTrue(prompt.contains("[EMAIL]"));
    }

    @Test
    void parsesReplyAndAppliesNames() throws Exception {
        List<PageElement> els = elements();
        String reply = "Here you go:\n{\"pageName\":\"checkout\",\"elements\":[{\"id\":1,\"name\":\"place order\",\"purpose\":\"Submits the order\",\"include\":true},"
                + "{\"id\":2,\"name\":\"account menu\",\"include\":false}]}";
        assertEquals("checkout", AiNamer.parseInto(reply, els));
        assertEquals(List.of("place", "order"), els.get(0).nameWords);
        assertEquals("Submits the order", els.get(0).purpose);
        assertFalse(els.get(1).include);
    }

    @Test
    void ignoresNamesWithPersonalData() throws Exception {
        List<PageElement> els = elements();
        AiNamer.parseInto("{\"elements\":[{\"id\":1,\"name\":\"bob@x.com\"}]}", els);
        assertEquals(List.of("x"), els.get(0).nameWords);
    }

    @Test
    void rejectsNonJson() {
        assertThrows(Exception.class, () -> AiNamer.parseInto("sorry", elements()));
    }
}

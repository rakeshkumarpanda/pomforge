package dev.pomforge.prune;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DomPrunerTest {

    private static final String HTML = """
            <html><head><title>x</title><style>.a{}</style></head><body>
            <script>var secret = 'tok';</script><!-- comment -->
            <svg><path d="M0"/></svg><noscript>enable js</noscript>
            <div hidden>hidden text</div><div style="display:none">gone</div>
            <form><label for="u">User</label><input id="u" value="john.doe@example.com" onclick="x()" style="color:red" data-testid="user">
            <textarea>my private note</textarea>
            <p>%s</p><button class="btn" data-qa="go">Go</button></form></body></html>
            """.formatted("long text ".repeat(30));

    @Test
    void removesNoiseAndKeepsLocatorAttributes() {
        String out = DomPruner.prune(HTML);
        assertFalse(out.contains("<script"));
        assertFalse(out.contains("<style"));
        assertFalse(out.contains("<svg"));
        assertFalse(out.contains("noscript"));
        assertFalse(out.contains("comment"));
        assertFalse(out.contains("hidden text"));
        assertFalse(out.contains("gone"));
        assertFalse(out.contains("onclick"));
        assertFalse(out.contains("style="));
        assertTrue(out.contains("data-testid=\"user\""));
        assertTrue(out.contains("data-qa=\"go\""));
        assertTrue(out.contains("for=\"u\""));
    }

    @Test
    void masksValuesAndUserText() {
        String out = DomPruner.prune(HTML);
        assertFalse(out.contains("john.doe@example.com"));
        assertFalse(out.contains("my private note"));
        assertTrue(out.contains("[MASKED]"));
    }

    @Test
    void trimsLongTextAndShrinksPage() {
        String out = DomPruner.prune(HTML);
        assertTrue(out.length() < HTML.length() / 2, "pruned " + out.length() + " vs " + HTML.length());
        assertTrue(out.contains("..."));
    }

    @Test
    void hashIsStable() {
        String a = DomPruner.prune(HTML);
        assertEquals(DomPruner.hash(a), DomPruner.hash(DomPruner.prune(HTML)));
        assertNotEquals(DomPruner.hash(a), DomPruner.hash(a + "x"));
    }
}

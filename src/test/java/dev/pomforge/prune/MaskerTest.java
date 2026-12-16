package dev.pomforge.prune;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MaskerTest {

    @Test
    void masksPersonalDataAndSecrets() {
        String in = "Mail john.doe@example.com, call +91 98765 43210, card 4111 1111 1111 1111, "
                + "jwt eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.dozjgNryP4J3jVmNHl0w5N_XgL0n3I9PlFUP0THsR8U, "
                + "key sk-ant-api03-abcdefghijklmnop, Bearer abcdefghijklmnopqrstuvwxyz123";
        String out = Masker.mask(in);
        assertFalse(out.contains("john.doe@example.com"));
        assertFalse(out.contains("98765"));
        assertFalse(out.contains("4111"));
        assertFalse(out.contains("eyJhbGciOiJIUzI1NiJ9"));
        assertFalse(out.contains("sk-ant-api03"));
        assertFalse(out.contains("abcdefghijklmnopqrstuvwxyz123"));
        assertTrue(out.contains("[EMAIL]"));
        assertTrue(out.contains("[JWT]"));
    }

    @Test
    void leavesOrdinaryLabelsAlone() {
        for (String s : new String[]{"Sign in", "Add to cart", "Forgot password?", "Remember me", "Search products"}) {
            assertEquals(s, Masker.mask(s));
            assertFalse(Masker.containsSensitive(s), s);
        }
    }

    @Test
    void detectsSensitiveText() {
        assertTrue(Masker.containsSensitive("Logged in as a.b@c.io"));
        assertTrue(Masker.containsSensitive("Session 3f9a8b7c6d5e4f3a2b1c0d9e8f7a6b5c4d3e2f1a"));
        assertFalse(Masker.containsSensitive(null));
    }
}

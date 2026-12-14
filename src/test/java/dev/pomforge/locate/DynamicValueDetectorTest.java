package dev.pomforge.locate;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DynamicValueDetectorTest {

    @Test
    void flagsGeneratedValues() {
        for (String v : List.of("css-1x2y3z", "btn-83af2", "ember1234", "sc-AxjAm", "jss12", ":r1a:", "mui-123",
                "promo-k3j4h5g6f7", "550e8400-e29b-41d4-a716-446655440000", "Button__x7Gh2", "a1b2c3d4e5f6")) {
            assertTrue(DynamicValueDetector.isDynamic(v), v);
        }
    }

    @Test
    void keepsReadableValues() {
        for (String v : List.of("login-submit", "username", "search", "main-nav", "add-to-cart", "first_name", "btn-primary")) {
            assertFalse(DynamicValueDetector.isDynamic(v), v);
        }
    }

    @Test
    void stableClassesDropsStateAndGeneratedClasses() {
        assertEquals(List.of("btn", "primary"), DynamicValueDetector.stableClasses("btn css-1x2y3z primary active is-open"));
    }
}

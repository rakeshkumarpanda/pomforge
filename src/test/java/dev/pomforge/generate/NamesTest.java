package dev.pomforge.generate;

import dev.pomforge.model.TargetLanguage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NamesTest {
    @Test
    void namesComeFromLabels() {
        assertEquals("signInButton", Names.fieldName(Names.words("Sign in"), "Button", TargetLanguage.JAVA));
        assertEquals("sign_in_button", Names.fieldName(Names.words("Sign in"), "Button", TargetLanguage.PYTHON));
        assertEquals("searchInput", Names.fieldName(Names.words("Search"), "Input", TargetLanguage.TYPESCRIPT));
        assertEquals("fiveStarsBtn", Names.fieldName(Names.words("5 stars"), "Btn", TargetLanguage.JAVA));
    }

    @Test
    void splitsCamelSnakeAndKebab() {
        assertEquals(List.of("first", "name"), Names.words("firstName"));
        assertEquals(List.of("first", "name"), Names.words("first_name"));
        assertEquals(List.of("add", "cart"), Names.words("add-to-cart"));
        assertEquals(List.of("cafe", "menu"), Names.words("Café menu"));
    }

    @Test
    void avoidsKeywords() {
        assertEquals("classEl", Names.safe("class", TargetLanguage.JAVA));
        assertEquals("from_el", Names.safe("from", TargetLanguage.PYTHON));
    }

    @Test
    void validatesIdentifiers() {
        assertTrue(Names.isIdentifier("loginBtn", TargetLanguage.JAVA));
        assertFalse(Names.isIdentifier("login btn", TargetLanguage.JAVA));
        assertTrue(Names.isIdentifier("login_btn", TargetLanguage.PYTHON));
        assertFalse(Names.isIdentifier("LoginBtn", TargetLanguage.PYTHON));
    }
}

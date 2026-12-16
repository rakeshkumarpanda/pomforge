package dev.pomforge.style;

import dev.pomforge.model.TargetLanguage;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StyleProfileExtractorTest {
    static final Path SAMPLES = Path.of("src/test/resources/samples");

    @Test
    void learnsJavaConventions() throws Exception {
        StyleProfile p = StyleProfileExtractor.fromFiles(List.of(SAMPLES.resolve("java/LoginPage.java"), SAMPLES.resolve("java/HomePage.java")));
        assertEquals(TargetLanguage.JAVA, p.language);
        assertEquals("com.acme.pages", p.packageName);
        assertEquals("BasePage", p.baseClass);
        assertEquals("Page", p.classSuffix);
        assertTrue(p.pageFieldInherited);
        assertEquals(StyleProfile.LocatorDeclaration.FIELDS_IN_CONSTRUCTOR, p.locatorDeclaration);
        assertTrue(p.fluentActions);
        assertEquals("waitForVisible", p.waitHelper);
        assertEquals("Step", p.stepAnnotation);
        assertEquals("io.qameta.allure.Step", p.stepAnnotationImport);
        assertEquals("Btn", p.fieldSuffixes.get("button"));
        assertEquals("Field", p.fieldSuffixes.get("input"));
        assertEquals("Link", p.fieldSuffixes.get("link"));
        assertEquals(List.of("LoginPage.java", "HomePage.java"), p.learnedFrom);
    }

    @Test
    void learnsPythonConventions() throws Exception {
        StyleProfile p = StyleProfileExtractor.fromFiles(List.of(SAMPLES.resolve("python/login_page.py")));
        assertEquals(TargetLanguage.PYTHON, p.language);
        assertEquals("BasePage", p.baseClass);
        assertEquals("from pages.base_page import BasePage", p.baseClassImport);
        assertTrue(p.fluentActions);
        assertTrue(p.pageFieldInherited);
        assertEquals("wait_for_visible", p.waitHelper);
        assertEquals("Btn", p.fieldSuffixes.get("button"));
        assertFalse(p.pythonAsync);
    }

    @Test
    void learnsTypeScriptGetterStyle() throws Exception {
        StyleProfile p = StyleProfileExtractor.fromFiles(List.of(SAMPLES.resolve("ts/LoginPage.ts")));
        assertEquals(TargetLanguage.TYPESCRIPT, p.language);
        assertEquals(StyleProfile.LocatorDeclaration.GETTERS, p.locatorDeclaration);
        assertEquals("BasePage", p.baseClass);
        assertTrue(p.singleQuotes);
        assertEquals(2, p.indent);
        assertFalse(p.fluentActions);
    }

    @Test
    void learnsCommonJsAndDoubleQuotes() throws Exception {
        StyleProfile p = StyleProfileExtractor.fromFiles(List.of(SAMPLES.resolve("js/login.page.js")));
        assertEquals(TargetLanguage.JAVASCRIPT, p.language);
        assertEquals("cjs", p.jsModules);
        assertFalse(p.singleQuotes);
        assertTrue(p.fluentActions);
        assertEquals(4, p.indent);
    }

    @Test
    void rejectsMixedLanguages() {
        assertThrows(IllegalArgumentException.class, () -> StyleProfileExtractor.fromFiles(
                List.of(SAMPLES.resolve("java/LoginPage.java"), SAMPLES.resolve("python/login_page.py"))));
    }

    @Test
    void handlesWindowsLineEndings() throws Exception {
        Path crlf = Files.createTempFile("login_page", ".py");
        try {
            Files.writeString(crlf, Files.readString(SAMPLES.resolve("python/login_page.py")).replace("\r\n", "\n").replace("\n", "\r\n"));
            StyleProfile p = StyleProfileExtractor.fromFiles(List.of(crlf));
            assertEquals("from pages.base_page import BasePage", p.baseClassImport);
        } finally {
            Files.deleteIfExists(crlf);
        }
    }
}

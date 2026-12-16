package dev.pomforge.generate;

import dev.pomforge.model.CapturedElement;
import dev.pomforge.model.LocatorSpec;
import dev.pomforge.model.PageElement;
import dev.pomforge.model.Strategy;
import dev.pomforge.model.TargetLanguage;
import dev.pomforge.model.ValidatedLocator;
import dev.pomforge.style.StyleProfile;
import dev.pomforge.style.StyleProfileExtractor;
import dev.pomforge.verify.CheckResult;
import dev.pomforge.verify.JavaCompileChecker;
import dev.pomforge.verify.ScriptSyntaxChecker;
import dev.pomforge.verify.StyleChecker;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Generated code must follow the style profile and compile, in every language and declaration style. */
class WritersTest {

    static PageElement el(String tag, String role, String name, String type, LocatorSpec spec, TargetLanguage lang, String suffix) {
        CapturedElement c = new CapturedElement();
        c.tag = tag;
        c.role = role;
        c.name = name;
        if (type != null) c.attrs.put("type", type);
        PageElement pe = new PageElement();
        pe.source = c;
        pe.nameWords = new ArrayList<>(Names.words(name));
        pe.fieldName = Names.fieldName(pe.nameWords, suffix, lang);
        ValidatedLocator v = new ValidatedLocator(spec);
        v.validated = true;
        v.count = 1;
        v.stable = true;
        v.visible = true;
        v.confidence = 90;
        pe.primary = v;
        pe.alternatives.add(v);
        return pe;
    }

    static PageModel model(StyleProfile s) {
        TargetLanguage l = s.language;
        PageModel m = new PageModel();
        m.style = s;
        m.url = "https://example.com/login";
        m.title = "Login";
        m.classWords = List.of("login", "page");
        m.className = "LoginPage";
        m.elements.add(el("h1", "heading", "Welcome back", null, LocatorSpec.role("HEADING", "Welcome back", List.of()), l, s.fieldSuffixes.get("heading")));
        m.elements.add(el("input", "textbox", "Username", "text", LocatorSpec.of(Strategy.LABEL, "Username", List.of()), l, s.fieldSuffixes.get("input")));
        m.elements.add(el("input", "", "Password", "password", LocatorSpec.of(Strategy.LABEL, "Password", List.of()), l, s.fieldSuffixes.get("input")));
        m.elements.add(el("input", "checkbox", "Remember me", "checkbox", LocatorSpec.role("CHECKBOX", "Remember me", List.of()), l, s.fieldSuffixes.get("checkbox")));
        m.elements.add(el("select", "combobox", "Country", null, LocatorSpec.of(Strategy.CSS, "#country", List.of()), l, s.fieldSuffixes.get("select")));
        m.elements.add(el("button", "button", "Sign in", null, LocatorSpec.of(Strategy.TEST_ID, "login-submit", List.of()), l, s.fieldSuffixes.get("button")));
        m.elements.add(el("input", "textbox", "Your email", "email", LocatorSpec.role("TEXTBOX", "Your email", List.of("iframe[title=\"News\"]")), l, s.fieldSuffixes.get("input")));
        PageElement rep = el("button", "button", "Add to cart", null, LocatorSpec.role("BUTTON", "Add to cart", List.of()), l, "Buttons");
        rep.repeated = true;
        rep.repeatCount = 3;
        m.elements.add(rep);
        m.loadMarker = m.elements.get(0);
        return m;
    }

    @ParameterizedTest
    @EnumSource(TargetLanguage.class)
    void defaultsCompileAndFollowStyle(TargetLanguage lang) {
        check(StyleProfile.defaults(lang));
    }

    @Test
    void javaSampleStyleWithBaseClassStepAndWaits() throws Exception {
        StyleProfile s = StyleProfileExtractor.fromFiles(List.of(Path.of("src/test/resources/samples/java/LoginPage.java"),
                Path.of("src/test/resources/samples/java/HomePage.java")));
        String code = check(s);
        assertTrue(code.contains("extends BasePage"));
        assertTrue(code.contains("super(page);"));
        assertFalse(code.contains("private final Page page;"), "page comes from the base class");
        assertTrue(code.contains("@Step(\"Click sign in\")"));
        assertTrue(code.contains("waitForVisible(signInBtn);"));
        assertTrue(code.contains("private final Locator usernameField;"));
        assertTrue(code.contains("public LoginPage login(String username, String password)"));
    }

    @Test
    void javaGetterStyle() {
        StyleProfile s = StyleProfile.defaults(TargetLanguage.JAVA);
        s.locatorDeclaration = StyleProfile.LocatorDeclaration.GETTERS;
        s.fluentActions = false;
        String code = check(s);
        assertTrue(code.contains("public Locator signInButton() {"));
        assertTrue(code.contains("public void clickSignIn() {"));
    }

    @Test
    void pythonSampleStyleAndAsync() throws Exception {
        StyleProfile s = StyleProfileExtractor.fromFiles(List.of(Path.of("src/test/resources/samples/python/login_page.py")));
        String code = check(s);
        assertTrue(code.contains("class LoginPage(BasePage):"));
        assertTrue(code.contains("from pages.base_page import BasePage"));
        assertTrue(code.contains("self.sign_in_btn = page.get_by_test_id(\"login-submit\")"));
        s.pythonAsync = true;
        String asyncCode = check(s);
        assertTrue(asyncCode.contains("async def click_sign_in(self)"));
        assertTrue(asyncCode.contains("await self.sign_in_btn.click()"));
    }

    @Test
    void typescriptGetters() throws Exception {
        StyleProfile s = StyleProfileExtractor.fromFiles(List.of(Path.of("src/test/resources/samples/ts/LoginPage.ts")));
        String code = check(s);
        assertTrue(code.contains("get signInButton(): Locator {"));
        assertTrue(code.contains("async clickAddCart(index: number): Promise<void>"));
    }

    @Test
    void javascriptCommonJs() throws Exception {
        StyleProfile s = StyleProfileExtractor.fromFiles(List.of(Path.of("src/test/resources/samples/js/login.page.js")));
        String code = check(s);
        assertTrue(code.contains("module.exports = { LoginPage };"));
        assertTrue(code.contains("getByTestId(\"login-submit\")"), code);
    }

    /** Writes the page object and smoke test, then runs the style and compile gates. */
    static String check(StyleProfile s) {
        PageModel m = model(s);
        CodeWriter w = CodeWriter.forLanguage(s.language);
        String po = w.pageObject(m);
        String test = w.smokeTest(m);
        CheckResult style = StyleChecker.check(po, s);
        assertEquals(CheckResult.Status.PASSED, style.status, style + "\n" + po);
        CheckResult compile = s.language == TargetLanguage.JAVA
                ? JavaCompileChecker.check(m.className, po, w.smokeTestFileName(m), test, s, null)
                : ScriptSyntaxChecker.check(s.language, w.pageObjectFileName(m), po, w.smokeTestFileName(m), test);
        assertNotEquals(CheckResult.Status.FAILED, compile.status, compile + "\n" + po + "\n" + test);
        return po;
    }
}

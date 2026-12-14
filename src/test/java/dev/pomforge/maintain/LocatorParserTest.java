package dev.pomforge.maintain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LocatorParserTest {

    @Test
    void parsesJavaFieldsInConstructor() {
        String src = """
                this.usernameField = page.getByLabel("Username");
                this.loginBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Log in"));
                this.promo = page.locator("#promo");
                """;
        List<ExistingLocator> l = LocatorParser.parse(src);
        assertEquals(3, l.size());
        assertEquals("label", l.get(0).method);
        assertEquals("Username", l.get(0).value);
        assertEquals("usernameField", l.get(0).field);
        assertEquals("role", l.get(1).method);
        assertEquals("BUTTON", l.get(1).role);
        assertEquals("Log in", l.get(1).roleName);
        assertEquals("loginBtn", l.get(1).field);
        assertEquals("css", l.get(2).method);
        assertEquals("#promo", l.get(2).value);
    }

    @Test
    void parsesPythonAndTypeScript() {
        String py = """
                self.submit = page.get_by_role("button", name="Sign in", exact=True)
                self.email = page.get_by_test_id('email')
                """;
        List<ExistingLocator> p = LocatorParser.parse(py);
        assertEquals(2, p.size());
        assertEquals("BUTTON", p.get(0).role);
        assertEquals("Sign in", p.get(0).roleName);
        assertTrue(p.get(0).exact);
        assertEquals("testid", p.get(1).method);
        assertEquals("email", p.get(1).value);

        String ts = """
                get searchBox() {
                  return this.page.getByPlaceholder('Search products');
                }
                """;
        List<ExistingLocator> t = LocatorParser.parse(ts);
        assertEquals(1, t.size());
        assertEquals("placeholder", t.get(0).method);
        assertEquals("searchBox", t.get(0).field);
    }

    @Test
    void ignoresCodeWithoutLocators() {
        assertTrue(LocatorParser.parse("int x = 1;\nfoo.bar();\n").isEmpty());
    }
}

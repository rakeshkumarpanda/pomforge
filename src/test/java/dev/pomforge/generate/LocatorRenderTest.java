package dev.pomforge.generate;

import dev.pomforge.model.LocatorSpec;
import dev.pomforge.model.Strategy;
import dev.pomforge.model.TargetLanguage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LocatorRenderTest {
    final LocatorSpec role = LocatorSpec.role("BUTTON", "Say \"hi\"", List.of());

    @Test
    void java() {
        assertEquals("page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(\"Say \\\"hi\\\"\").setExact(true))",
                role.render(TargetLanguage.JAVA, "page"));
        assertEquals("page.locator(\"xpath=/html/body\")", LocatorSpec.of(Strategy.XPATH, "/html/body", List.of()).render(TargetLanguage.JAVA, "page"));
    }

    @Test
    void typescript() {
        assertEquals("page.getByRole('button', { name: 'Say \"hi\"', exact: true })", role.render(TargetLanguage.TYPESCRIPT, "page"));
        assertEquals("page.getByText('It\\'s here', { exact: true })", LocatorSpec.of(Strategy.TEXT, "It's here", List.of()).render(TargetLanguage.JAVASCRIPT, "page"));
    }

    @Test
    void python() {
        assertEquals("self.page.get_by_role(\"button\", name=\"Say \\\"hi\\\"\", exact=True)", role.render(TargetLanguage.PYTHON, "self.page"));
        assertEquals("page.get_by_test_id(\"x\")", LocatorSpec.of(Strategy.TEST_ID, "x", List.of()).render(TargetLanguage.PYTHON, "page"));
    }

    @Test
    void frames() {
        LocatorSpec s = LocatorSpec.of(Strategy.LABEL, "Email", List.of("#outer", "iframe[title=\"x\"]"));
        assertEquals("page.frameLocator(\"#outer\").frameLocator(\"iframe[title=\\\"x\\\"]\").getByLabel(\"Email\", new FrameLocator.GetByLabelOptions().setExact(true))",
                s.render(TargetLanguage.JAVA, "page"));
        assertEquals("page.frame_locator(\"#outer\").frame_locator(\"iframe[title=\\\"x\\\"]\").get_by_label(\"Email\", exact=True)",
                s.render(TargetLanguage.PYTHON, "page"));
    }
}

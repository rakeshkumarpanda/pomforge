package dev.pomforge.locate;

import com.microsoft.playwright.FrameLocator;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import dev.pomforge.model.LocatorSpec;

/** Turns a {@link LocatorSpec} into a live Playwright locator, mirroring the generated Java code. */
public final class LocatorResolver {

    private LocatorResolver() {
    }

    public static Locator resolve(Page page, LocatorSpec spec) {
        if (spec.framePath.isEmpty()) return onPage(page, spec);
        FrameLocator fl = page.frameLocator(spec.framePath.get(0));
        for (int i = 1; i < spec.framePath.size(); i++) fl = fl.frameLocator(spec.framePath.get(i));
        return onFrame(fl, spec);
    }

    private static Locator onPage(Page page, LocatorSpec s) {
        return switch (s.strategy) {
            case TEST_ID -> page.getByTestId(s.value);
            case ROLE -> s.roleName.isEmpty()
                    ? page.getByRole(AriaRole.valueOf(s.role))
                    : page.getByRole(AriaRole.valueOf(s.role), new Page.GetByRoleOptions().setName(s.roleName).setExact(true));
            case LABEL -> page.getByLabel(s.value, new Page.GetByLabelOptions().setExact(true));
            case PLACEHOLDER -> page.getByPlaceholder(s.value, new Page.GetByPlaceholderOptions().setExact(true));
            case TEXT -> page.getByText(s.value, new Page.GetByTextOptions().setExact(true));
            case CSS -> page.locator(s.value);
            case XPATH -> page.locator("xpath=" + s.value);
        };
    }

    private static Locator onFrame(FrameLocator f, LocatorSpec s) {
        return switch (s.strategy) {
            case TEST_ID -> f.getByTestId(s.value);
            case ROLE -> s.roleName.isEmpty()
                    ? f.getByRole(AriaRole.valueOf(s.role))
                    : f.getByRole(AriaRole.valueOf(s.role), new FrameLocator.GetByRoleOptions().setName(s.roleName).setExact(true));
            case LABEL -> f.getByLabel(s.value, new FrameLocator.GetByLabelOptions().setExact(true));
            case PLACEHOLDER -> f.getByPlaceholder(s.value, new FrameLocator.GetByPlaceholderOptions().setExact(true));
            case TEXT -> f.getByText(s.value, new FrameLocator.GetByTextOptions().setExact(true));
            case CSS -> f.locator(s.value);
            case XPATH -> f.locator("xpath=" + s.value);
        };
    }
}

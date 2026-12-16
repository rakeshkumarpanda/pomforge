package dev.pomforge.locate;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.LoadState;
import dev.pomforge.model.LocatorSpec;

/** Runs locator checks on a live Playwright page. */
public class PlaywrightProbe implements LocatorProbe {
    private final Page page;
    private final Runnable reloadAction;

    public PlaywrightProbe(Page page) {
        this(page, null);
    }

    /** @param reloadAction custom reload, for example re-setting saved HTML in offline mode */
    public PlaywrightProbe(Page page, Runnable reloadAction) {
        this.page = page;
        this.reloadAction = reloadAction;
    }

    @Override
    public int count(LocatorSpec spec) {
        try {
            return LocatorResolver.resolve(page, spec).count();
        } catch (RuntimeException e) {
            return 0; // invalid selector or detached frame counts as no match
        }
    }

    @Override
    public boolean visible(LocatorSpec spec) {
        try {
            return LocatorResolver.resolve(page, spec).isVisible();
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public void reload() {
        if (reloadAction != null) {
            reloadAction.run();
            return;
        }
        page.reload();
        page.waitForLoadState(LoadState.DOMCONTENTLOADED);
        try {
            page.waitForLoadState(LoadState.NETWORKIDLE, new Page.WaitForLoadStateOptions().setTimeout(5000));
        } catch (RuntimeException ignored) {
            // Pages with long polling never reach network idle. DOM content loaded is enough.
        }
    }
}

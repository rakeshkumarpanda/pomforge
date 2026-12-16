package dev.pomforge.verify;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import dev.pomforge.generate.ElementKind;
import dev.pomforge.generate.PageModel;
import dev.pomforge.locate.LocatorResolver;
import dev.pomforge.model.PageElement;

import java.nio.file.Path;

/**
 * Runs what the generated smoke test does, in a fresh browser context: open the page, wait for it to load,
 * check every element that should be visible and fill every text field. Nothing is clicked or submitted.
 */
public final class SmokeRunner {

    private SmokeRunner() {
    }

    public static CheckResult run(Browser browser, PageModel m, String url, String savedHtml, Path storageState) {
        Browser.NewContextOptions co = new Browser.NewContextOptions();
        if (storageState != null) co.setStorageStatePath(storageState);
        CheckResult r = new CheckResult("Smoke run", CheckResult.Status.PASSED);
        try (BrowserContext ctx = browser.newContext(co)) {
            ctx.setDefaultTimeout(8000);
            Page page = ctx.newPage();
            if (savedHtml != null) page.setContent(savedHtml);
            else page.navigate(url);
            if (m.loadMarker != null) LocatorResolver.resolve(page, m.loadMarker.primary.spec).waitFor();
            int checked = 0;
            for (PageElement e : m.elements) {
                if (e.conditional) continue;
                Locator l = LocatorResolver.resolve(page, e.primary.spec);
                if (e.repeated) {
                    if (l.count() == 0) fail(r, e.fieldName + " found no items");
                    checked++;
                    continue;
                }
                if (!l.isVisible()) {
                    fail(r, e.fieldName + " is not visible in a fresh session");
                    continue;
                }
                ElementKind k = ElementKind.of(e.source);
                if (k == ElementKind.INPUT && !"file".equals(e.source.attr("type")) && l.isEditable()) {
                    l.fill("pomforge");
                }
                checked++;
            }
            if (r.status == CheckResult.Status.PASSED) r.messages.add(checked + " elements checked in a fresh browser session");
        } catch (RuntimeException ex) {
            fail(r, "Smoke run stopped: " + firstLine(ex.getMessage()));
        }
        return r;
    }

    private static void fail(CheckResult r, String msg) {
        r.status = CheckResult.Status.FAILED;
        r.messages.add(msg);
    }

    private static String firstLine(String s) {
        if (s == null) return "";
        int i = s.indexOf('\n');
        return i > 0 ? s.substring(0, i) : s;
    }
}

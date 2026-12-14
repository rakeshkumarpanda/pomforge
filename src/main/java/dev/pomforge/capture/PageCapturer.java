package dev.pomforge.capture;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.ElementHandle;
import com.microsoft.playwright.Frame;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.BoundingBox;
import com.microsoft.playwright.options.LoadState;
import dev.pomforge.model.CapturedElement;
import dev.pomforge.model.PageCapture;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Opens a page with Playwright and captures its DOM, accessibility tree, a full-page screenshot and
 * every interactive element, including those inside iframes and open shadow roots.
 */
public class PageCapturer {
    private static final ObjectMapper JSON = new ObjectMapper()
            .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    private static final String COLLECT_JS = loadScript();

    private final Browser browser;
    private final Consumer<String> log;
    private BrowserContext context;
    private Page page;
    private CaptureOptions options;

    public PageCapturer(Browser browser, Consumer<String> log) {
        this.browser = browser;
        this.log = log == null ? s -> { } : log;
    }

    private static String loadScript() {
        try (InputStream in = PageCapturer.class.getResourceAsStream("/dev/pomforge/capture/collect-elements.js")) {
            if (in == null) throw new IllegalStateException("collect-elements.js missing from the build");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The live page after capture, kept open so locators can be validated on it. */
    public Page page() {
        return page;
    }

    public PageCapture capture(CaptureOptions o) {
        this.options = o;
        Browser.NewContextOptions co = new Browser.NewContextOptions().setViewportSize(o.viewportWidth, o.viewportHeight);
        if (o.storageState != null) co.setStorageStatePath(o.storageState);
        context = browser.newContext(co);
        context.setDefaultNavigationTimeout(o.navigationTimeoutMs);
        context.setDefaultTimeout(10000);
        page = context.newPage();
        PageCapture pc = new PageCapture();
        pc.url = o.url == null ? "" : o.url;
        pc.offlineHtml = o.savedHtml != null;
        log.accept(pc.offlineHtml ? "Loading saved HTML" : "Opening " + pc.url);
        load();
        pc.title = page.title();
        pc.html = page.content();
        try {
            pc.ariaSnapshot = page.locator("body").ariaSnapshot();
        } catch (RuntimeException e) {
            pc.warnings.add("Accessibility tree could not be read: " + e.getMessage());
        }
        log.accept("Taking a full-page screenshot");
        pc.screenshotPng = page.screenshot(new Page.ScreenshotOptions().setFullPage(true));
        Object size = page.evaluate("() => [document.documentElement.scrollWidth, document.documentElement.scrollHeight]");
        if (size instanceof List<?> l && l.size() == 2) {
            pc.pageWidth = ((Number) l.get(0)).intValue();
            pc.pageHeight = ((Number) l.get(1)).intValue();
        }
        log.accept("Collecting elements");
        List<CapturedElement> base = collectAll();
        Set<String> keys = new HashSet<>();
        // Only visible elements count as known. Hidden ones may be revealed by a state change.
        base.stream().filter(e -> e.visible).forEach(e -> keys.add(key(e)));
        pc.elements.addAll(base);
        if (o.captureStates) {
            pc.elements.addAll(captureStates(base, keys));
        }
        int i = 1;
        for (CapturedElement e : pc.elements) e.id = i++;
        if (pc.offlineHtml) pc.warnings.add("Validated against saved HTML. Live behaviour was not checked.");
        log.accept("Captured " + pc.elements.size() + " elements");
        return pc;
    }

    /** Loads the page, or re-sets the saved HTML in fallback mode. Used for reloads too. */
    public void load() {
        if (options.savedHtml != null) {
            page.setContent(options.savedHtml);
        } else {
            page.navigate(options.url);
        }
        page.waitForLoadState(LoadState.DOMCONTENTLOADED);
        try {
            page.waitForLoadState(LoadState.NETWORKIDLE, new Page.WaitForLoadStateOptions().setTimeout(8000));
        } catch (RuntimeException ignored) {
            // Pages that keep connections open never reach network idle.
        }
    }

    private List<CapturedElement> collectAll() {
        List<CapturedElement> out = new ArrayList<>();
        for (Frame frame : page.frames()) {
            List<String> path;
            int offX = 0;
            int offY = 0;
            if (frame == page.mainFrame()) {
                path = List.of();
            } else {
                path = framePath(frame);
                if (path == null) continue;
                try {
                    BoundingBox bb = frame.frameElement().boundingBox();
                    if (bb != null) {
                        offX = (int) bb.x;
                        offY = (int) bb.y + scrollY();
                    }
                } catch (RuntimeException ignored) {
                    // detached frame
                }
            }
            try {
                Object raw = frame.evaluate(COLLECT_JS);
                CapturedElement[] arr = JSON.convertValue(raw, CapturedElement[].class);
                for (CapturedElement e : arr) {
                    if ("iframe".equals(e.tag)) continue;
                    e.framePath = new ArrayList<>(path);
                    e.x += offX;
                    e.y += offY;
                    out.add(e);
                }
            } catch (RuntimeException ex) {
                log.accept("Skipped a frame that could not be read: " + frame.url());
            }
        }
        return out;
    }

    private int scrollY() {
        Object v = page.evaluate("() => window.scrollY");
        return v instanceof Number n ? n.intValue() : 0;
    }

    /** CSS selectors for the iframes that lead to this frame, outermost first. Null when one cannot be built. */
    private List<String> framePath(Frame frame) {
        List<String> path = new ArrayList<>();
        Frame f = frame;
        while (f.parentFrame() != null) {
            ElementHandle el;
            try {
                el = f.frameElement();
            } catch (RuntimeException e) {
                return null;
            }
            Object sel = f.parentFrame().evaluate("el => {"
                    + " const esc = (v) => v.replace(/\\\\/g, '\\\\\\\\').replace(/\"/g, '\\\\\"');"
                    + " for (const a of ['id','data-testid','name','title']) {"
                    + "   const v = el.getAttribute(a); if (v) { const s = a === 'id' && /^[A-Za-z_][\\w-]*$/.test(v) ? '#' + v : 'iframe[' + a + '=\"' + esc(v) + '\"]';"
                    + "     if (document.querySelectorAll(s).length === 1) return s; } }"
                    + " const src = el.getAttribute('src'); if (src && src.length < 120) { const s = 'iframe[src=\"' + esc(src) + '\"]'; if (document.querySelectorAll(s).length === 1) return s; }"
                    + " const all = Array.from(document.querySelectorAll('iframe')); return 'iframe >> nth=' + all.indexOf(el); }", el);
            path.add(0, String.valueOf(sel));
            f = f.parentFrame();
        }
        return path;
    }

    private List<CapturedElement> captureStates(List<CapturedElement> base, Set<String> keys) {
        List<CapturedElement> found = new ArrayList<>();
        List<CapturedElement> triggers = base.stream()
                .filter(e -> e.visible && e.framePath.isEmpty())
                .filter(e -> "false".equals(e.attr("aria-expanded")) || "tab".equals(e.role) || "summary".equals(e.tag)
                        || (!e.attr("aria-haspopup").isEmpty() && !"false".equals(e.attr("aria-haspopup"))))
                .limit(options.maxStateTriggers)
                .toList();
        if (triggers.isEmpty()) return found;
        String startUrl = page.url();
        for (CapturedElement t : triggers) {
            String label = "click " + t.describe();
            try {
                Locator trig = page.locator(t.inShadow || t.cssPath.isEmpty() ? "xpath=" + t.xpath : t.cssPath);
                if (t.cssPath.isEmpty() && t.xpath.isEmpty()) continue;
                if (trig.count() != 1) continue;
                trig.click(new Locator.ClickOptions().setTimeout(3000));
                page.waitForTimeout(400);
                if (!page.url().equals(startUrl)) {
                    log.accept("Skipped state after " + label + " because it left the page");
                    load();
                    continue;
                }
                int added = 0;
                for (CapturedElement e : collectAll()) {
                    if (e.visible && keys.add(key(e))) {
                        e.revealedBy = label;
                        found.add(e);
                        added++;
                    }
                }
                if (added > 0) log.accept("Found " + added + " more elements after " + label);
                load();
            } catch (RuntimeException ex) {
                log.accept("Could not open state for " + label);
                try {
                    load();
                } catch (RuntimeException ignored) {
                    // keep going
                }
            }
        }
        return found;
    }

    private static String key(CapturedElement e) {
        return String.join(">", e.framePath) + "|" + (e.cssPath.isEmpty() ? e.tag + e.name + e.attrs : e.cssPath) + "|" + e.name;
    }

    public void close() {
        if (context != null) context.close();
    }

    /** Converts a map from JS to an element. Visible for tests. */
    static CapturedElement fromMap(Map<String, Object> m) {
        return JSON.convertValue(m, CapturedElement.class);
    }
}

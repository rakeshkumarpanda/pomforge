package dev.pomforge.capture;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Playwright;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Starts Playwright and a Chromium-based browser. It prefers the Chrome or Edge already installed
 * on the machine, so first use needs no download. If neither is found it downloads Playwright's Chromium once.
 */
public class BrowserSession implements AutoCloseable {
    private final Playwright playwright;
    private final Browser browser;
    private final String description;

    private BrowserSession(Playwright playwright, Browser browser, String description) {
        this.playwright = playwright;
        this.browser = browser;
        this.description = description;
    }

    public static BrowserSession open(boolean headless, Consumer<String> log) {
        List<String> errors = new ArrayList<>();
        Map<String, String> env = new HashMap<>();
        env.put("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1");
        Playwright pw = Playwright.create(new Playwright.CreateOptions().setEnv(env));
        String exe = System.getenv("POMFORGE_BROWSER");
        if (exe != null && !exe.isBlank()) {
            try {
                Browser b = pw.chromium().launch(new BrowserType.LaunchOptions().setHeadless(headless).setExecutablePath(java.nio.file.Path.of(exe)));
                return new BrowserSession(pw, b, "browser at " + exe);
            } catch (RuntimeException e) {
                errors.add("POMFORGE_BROWSER: " + firstLine(e));
            }
        }
        for (String channel : List.of("chrome", "msedge", "chromium")) {
            try {
                BrowserType.LaunchOptions o = new BrowserType.LaunchOptions().setHeadless(headless);
                if (!"chromium".equals(channel)) o.setChannel(channel);
                Browser b = pw.chromium().launch(o);
                return new BrowserSession(pw, b, "chromium".equals(channel) ? "Playwright Chromium" : "installed " + channel);
            } catch (RuntimeException e) {
                errors.add(channel + ": " + firstLine(e));
            }
        }
        pw.close();
        if (log != null) log.accept("No installed Chrome or Edge found. Downloading Playwright Chromium (one time, about 150 MB).");
        try {
            Playwright pw2 = Playwright.create(); // downloads the browser on first use
            Browser b = pw2.chromium().launch(new BrowserType.LaunchOptions().setHeadless(headless));
            return new BrowserSession(pw2, b, "Playwright Chromium");
        } catch (RuntimeException e) {
            errors.add("download: " + firstLine(e));
            throw new IllegalStateException("Could not start a browser. Install Google Chrome or Microsoft Edge, or allow the one-time download.\n"
                    + String.join("\n", errors), e);
        }
    }

    private static String firstLine(Throwable e) {
        String m = String.valueOf(e.getMessage());
        int i = m.indexOf('\n');
        return i > 0 ? m.substring(0, i) : m;
    }

    public Browser browser() {
        return browser;
    }

    public String description() {
        return description;
    }

    @Override
    public void close() {
        try {
            browser.close();
        } finally {
            playwright.close();
        }
    }
}

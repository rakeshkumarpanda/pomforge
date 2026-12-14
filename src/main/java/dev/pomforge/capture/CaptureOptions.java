package dev.pomforge.capture;

import java.nio.file.Path;

/** Settings for one page capture. */
public class CaptureOptions {
    public String url;
    /** Saved HTML for fallback mode. When set, url is only used for reporting. */
    public String savedHtml;
    /** Playwright storageState file for pages behind login. Read locally and never sent anywhere. */
    public Path storageState;
    /** Click tabs, accordions and menu triggers to find elements that are hidden on load. */
    public boolean captureStates = true;
    public int maxStateTriggers = 8;
    public int viewportWidth = 1366;
    public int viewportHeight = 900;
    public int navigationTimeoutMs = 30000;
}

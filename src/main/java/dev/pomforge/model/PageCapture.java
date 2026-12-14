package dev.pomforge.model;

import java.util.ArrayList;
import java.util.List;

/** Everything captured from one page. Screenshots and DOM stay on the user's machine. */
public class PageCapture {
    public String url = "";
    public String title = "";
    public String html = "";
    public String ariaSnapshot = "";
    public byte[] screenshotPng;
    public int pageWidth;
    public int pageHeight;
    public List<CapturedElement> elements = new ArrayList<>();
    /** True when captured from saved HTML instead of a live page. */
    public boolean offlineHtml;
    public List<String> warnings = new ArrayList<>();
}

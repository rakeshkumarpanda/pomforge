package dev.pomforge.pipeline;

import dev.pomforge.generate.PageModel;
import dev.pomforge.model.PageCapture;
import dev.pomforge.model.PageElement;
import dev.pomforge.verify.CheckResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything a run produced, shown on the review screen and written to the report. */
public class GenerationResult {
    public PageCapture capture;
    /** All selected elements, including those left out of the page object. */
    public List<PageElement> elements = new ArrayList<>();
    public PageModel model;
    /** File name to content. */
    public Map<String, String> files = new LinkedHashMap<>();
    public List<CheckResult> checks = new ArrayList<>();
    public List<String> warnings = new ArrayList<>();
    public long inputTokens;
    public long outputTokens;
    public double costUsd;
    public String aiDescription = "";
    public boolean aiCacheHit;
    public Map<String, Long> timingsMs = new LinkedHashMap<>();
    public String browser = "";

    public long totalMs() {
        return timingsMs.values().stream().mapToLong(Long::longValue).sum();
    }

    public long verifiedCount() {
        return model == null ? 0 : model.elements.stream().filter(PageElement::verified).count();
    }
}

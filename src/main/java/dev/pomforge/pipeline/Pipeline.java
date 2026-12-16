package dev.pomforge.pipeline;

import com.microsoft.playwright.Browser;
import dev.pomforge.capture.BrowserSession;
import dev.pomforge.capture.CaptureOptions;
import dev.pomforge.capture.PageCapturer;
import dev.pomforge.extract.AiNamer;
import dev.pomforge.extract.ElementSelector;
import dev.pomforge.generate.CodeWriter;
import dev.pomforge.generate.ElementKind;
import dev.pomforge.generate.Names;
import dev.pomforge.generate.PageModel;
import dev.pomforge.locate.CandidateGenerator;
import dev.pomforge.locate.LocatorValidator;
import dev.pomforge.locate.PlaywrightProbe;
import dev.pomforge.model.LocatorSpec;
import dev.pomforge.model.PageElement;
import dev.pomforge.model.TargetLanguage;
import dev.pomforge.prune.DomPruner;
import dev.pomforge.prune.ScreenshotMasker;
import dev.pomforge.style.StyleProfile;
import dev.pomforge.style.StyleProfileExtractor;
import dev.pomforge.verify.CheckResult;
import dev.pomforge.verify.DuplicateChecker;
import dev.pomforge.verify.JavaCompileChecker;
import dev.pomforge.verify.ScriptSyntaxChecker;
import dev.pomforge.verify.SmokeRunner;
import dev.pomforge.verify.StyleChecker;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Runs the stages for one page: capture, prune and mask, extract and name, locate and validate,
 * generate, then the quality gates. The browser stays open after a run so the review screen can
 * regenerate and re-check without capturing again.
 */
public class Pipeline implements AutoCloseable {
    private Consumer<String> log;
    private final Map<String, String> aiCache;
    private BrowserSession session;
    private PageCapturer capturer;
    private GenerationRequest lastRequest;

    public Pipeline(Consumer<String> log, Map<String, String> aiCache) {
        this.log = log == null ? s -> { } : log;
        this.aiCache = aiCache == null ? new HashMap<>() : aiCache;
    }

    /** Replaces the progress listener, for example when a new run starts in the window. */
    public void setLog(Consumer<String> log) {
        this.log = log == null ? s -> { } : log;
    }

    public GenerationResult run(GenerationRequest req) throws Exception {
        lastRequest = req;
        GenerationResult res = new GenerationResult();
        long t = System.currentTimeMillis();

        StyleProfile style = req.style;
        if (style == null) {
            if (!req.samples.isEmpty()) {
                log.accept("Learning style from " + req.samples.size() + " sample(s)");
                style = StyleProfileExtractor.fromFiles(req.samples);
                if (style.language != req.language) {
                    res.warnings.add("Samples are " + style.language + ", so output is " + style.language + " to match them.");
                }
            } else {
                style = StyleProfile.defaults(req.language);
                res.warnings.add("No sample page objects given. Default " + req.language + " conventions were used.");
            }
        }
        res.timingsMs.put("style", System.currentTimeMillis() - t);

        // Stage 1: capture
        t = System.currentTimeMillis();
        if (session == null) {
            log.accept("Starting browser");
            session = BrowserSession.open(req.headless, log);
            log.accept("Using " + session.description());
        }
        res.browser = session.description();
        if (capturer != null) capturer.close();
        capturer = new PageCapturer(session.browser(), log);
        CaptureOptions co = new CaptureOptions();
        co.url = req.url;
        co.savedHtml = req.savedHtml;
        co.storageState = req.storageState;
        co.captureStates = req.captureStates;
        res.capture = capturer.capture(co);
        res.warnings.addAll(res.capture.warnings);
        res.timingsMs.put("capture", System.currentTimeMillis() - t);

        // Stage 2: prune and mask
        t = System.currentTimeMillis();
        String pruned = DomPruner.prune(res.capture.html);
        byte[] maskedShot = null;
        try {
            maskedShot = ScreenshotMasker.maskAndShrink(res.capture.screenshotPng, res.capture.elements, 1024, 3000);
        } catch (Exception e) {
            res.warnings.add("Screenshot could not be masked, so it was not sent to the model.");
        }
        res.timingsMs.put("prune", System.currentTimeMillis() - t);

        // Stage 3: select and name
        t = System.currentTimeMillis();
        List<PageElement> elements = ElementSelector.select(res.capture.elements, req.maxElements);
        res.elements = elements;
        String pageName = null;
        if (req.provider.usesModel()) {
            log.accept("Naming " + elements.size() + " elements with " + req.provider.describe());
            String key = DomPruner.hash(pruned + "|" + req.provider.describe() + "|" + elements.size() + "|" + style.language);
            res.aiCacheHit = aiCache.containsKey(key);
            AiNamer.Outcome out = AiNamer.apply(req.provider, elements, res.capture.ariaSnapshot, res.capture.title, maskedShot, style, aiCache, key);
            pageName = out.pageName();
            if (out.error() != null) res.warnings.add(out.error());
            if (out.usage() != null) {
                res.inputTokens = out.usage().inputTokens();
                res.outputTokens = out.usage().outputTokens();
                res.costUsd = out.usage().costUsd();
            }
            res.aiDescription = req.provider.describe() + (res.aiCacheHit ? " (cached, no call made)" : "");
        } else {
            res.aiDescription = req.provider.describe();
        }
        assignFieldNames(elements, style);
        res.timingsMs.put("extract", System.currentTimeMillis() - t);

        // Stages 4 and 5: candidates and validation
        t = System.currentTimeMillis();
        CandidateGenerator gen = new CandidateGenerator(req.priority, req.testIdAttribute);
        Map<PageElement, List<LocatorSpec>> cands = new HashMap<>();
        for (PageElement pe : elements) cands.put(pe, gen.candidates(pe.source));
        log.accept("Validating locators on the page");
        PlaywrightProbe probe = new PlaywrightProbe(capturer.page(), capturer::load);
        new LocatorValidator(probe, req.reloads).validate(elements, cands, log);
        for (PageElement pe : elements) {
            if (pe.primary != null && pe.primary.passes() && pe.confidence() < req.reviewThreshold) {
                pe.warnings.add("Confidence " + pe.confidence() + " is below " + req.reviewThreshold + ". Please review.");
            }
        }
        res.timingsMs.put("validate", System.currentTimeMillis() - t);

        // Stages 6 to 8
        res.model = buildModel(elements, style, res.capture.url, res.capture.title, pageName, req.className);
        regenerate(res, true);
        return res;
    }

    /** Writes code from the current element choices and runs the gates. Called again after review edits. */
    public void regenerate(GenerationResult res, boolean runSmoke) {
        long t = System.currentTimeMillis();
        PageModel m = res.model;
        m.elements = new ArrayList<>(res.elements.stream().filter(e -> e.include && e.primary != null && e.primary.passes()).toList());
        dedupeFieldNames(m.elements, m.style.language);
        m.loadMarker = pickLoadMarker(m.elements);
        CodeWriter w = CodeWriter.forLanguage(m.lang());
        String poName = w.pageObjectFileName(m);
        String po = w.pageObject(m);
        String testName = w.smokeTestFileName(m);
        String test = w.smokeTest(m);
        res.files.clear();
        res.files.put(poName, po);
        res.files.put(testName, test);
        res.timingsMs.put("generate", System.currentTimeMillis() - t);

        t = System.currentTimeMillis();
        res.checks.clear();
        res.checks.add(StyleChecker.check(po, m.style));
        if (m.lang() == TargetLanguage.JAVA) {
            res.checks.add(JavaCompileChecker.check(m.className, po, testName, test, m.style, lastRequest == null ? null : lastRequest.projectRoot));
        } else {
            res.checks.add(ScriptSyntaxChecker.check(m.lang(), poName, po, testName, test));
        }
        if (runSmoke && session != null && lastRequest != null) {
            log.accept("Smoke run in a fresh browser session");
            res.checks.add(SmokeRunner.run(session.browser(), m, lastRequest.url, lastRequest.savedHtml, lastRequest.storageState));
        }
        res.checks.add(DuplicateChecker.check(m, lastRequest == null ? null : lastRequest.projectRoot, poName));
        res.timingsMs.put("verify", System.currentTimeMillis() - t);
        log.accept("Done: " + m.elements.size() + " elements in " + m.className);
    }

    /**
     * Checks an existing page object against the page from the last run. Never writes the file.
     * Returns null when no page is open yet.
     */
    public dev.pomforge.maintain.DiffChecker.Result checkExisting(GenerationResult res, String source, TargetLanguage lang) {
        if (capturer == null || res == null || res.capture == null) return null;
        capturer.load();
        return dev.pomforge.maintain.DiffChecker.check(capturer.page(), res.capture, source, lang, "page");
    }

    public Browser browser() {
        return session == null ? null : session.browser();
    }

    static void assignFieldNames(List<PageElement> elements, StyleProfile style) {
        for (PageElement pe : elements) {
            String suffix = style.fieldSuffixes.getOrDefault(ElementKind.of(pe.source).suffixKey, "");
            if (pe.repeated) suffix = suffix.isEmpty() ? "Items" : suffix + "s";
            pe.fieldName = Names.fieldName(pe.nameWords, suffix, style.language);
        }
        dedupeFieldNames(elements, style.language);
    }

    static void dedupeFieldNames(List<PageElement> elements, TargetLanguage lang) {
        Set<String> used = new HashSet<>();
        for (PageElement pe : elements) {
            String base = pe.fieldName;
            String n = base;
            int i = 2;
            while (!used.add(n.toLowerCase(Locale.ROOT))) n = base + (lang == TargetLanguage.PYTHON ? "_" : "") + i++;
            pe.fieldName = n;
        }
    }

    static PageElement pickLoadMarker(List<PageElement> elements) {
        return elements.stream().filter(e -> !e.conditional && !e.repeated && e.primary != null && e.primary.visible)
                .sorted((a, b) -> {
                    int ha = ElementKind.of(a.source) == ElementKind.HEADING ? 1 : 0;
                    int hb = ElementKind.of(b.source) == ElementKind.HEADING ? 1 : 0;
                    if (ha != hb) return hb - ha;
                    return b.confidence() - a.confidence();
                }).findFirst().orElse(null);
    }

    static PageModel buildModel(List<PageElement> elements, StyleProfile style, String url, String title, String aiPageName, String forcedName) {
        PageModel m = new PageModel();
        m.style = style;
        m.url = url;
        m.title = title;
        List<String> words;
        if (forcedName != null && !forcedName.isBlank()) words = Names.words(forcedName);
        else if (aiPageName != null) words = Names.words(aiPageName);
        else words = pageWordsFrom(url, title);
        if (words.isEmpty()) words = List.of("home");
        if (words.size() > 4) words = words.subList(0, 4);
        List<String> suffixWords = Names.words(style.classSuffix.replaceAll("([a-z])([A-Z])", "$1 $2"));
        List<String> all = new ArrayList<>(words);
        if (!suffixWords.isEmpty() && !all.get(all.size() - 1).equals(suffixWords.get(suffixWords.size() - 1))) all.addAll(suffixWords);
        m.classWords = all;
        m.className = Names.pascal(all);
        m.elements = new ArrayList<>(elements);
        return m;
    }

    static List<String> pageWordsFrom(String url, String title) {
        try {
            String path = url == null || url.isBlank() ? "" : URI.create(url).getPath();
            if (path != null) {
                String[] parts = path.split("/");
                for (int i = parts.length - 1; i >= 0; i--) {
                    String p = parts[i].replaceAll("\\.(html?|php|aspx?|jsp)$", "");
                    if (!p.isBlank() && !p.matches("\\d+") && !dev.pomforge.locate.DynamicValueDetector.isDynamic(p) && !p.equals("index")) {
                        return Names.words(p);
                    }
                }
            }
        } catch (IllegalArgumentException ignored) {
            // not a URL
        }
        return title == null ? List.of() : Names.words(title);
    }

    @Override
    public void close() {
        if (capturer != null) capturer.close();
        if (session != null) session.close();
        capturer = null;
        session = null;
    }
}

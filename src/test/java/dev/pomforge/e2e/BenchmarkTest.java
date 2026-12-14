package dev.pomforge.e2e;

import dev.pomforge.model.PageElement;
import dev.pomforge.model.Strategy;
import dev.pomforge.model.TargetLanguage;
import dev.pomforge.pipeline.GenerationRequest;
import dev.pomforge.pipeline.GenerationResult;
import dev.pomforge.pipeline.OutputWriter;
import dev.pomforge.pipeline.Pipeline;
import dev.pomforge.verify.CheckResult;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end run of the whole pipeline on the benchmark pages in all four languages, with a real browser.
 * Writes target/benchmark/results.csv with time and counts per page for the performance report.
 */
@Tag("browser")
class BenchmarkTest {
    static FixtureServer server;
    static Pipeline pipeline;
    static final List<String> rows = new ArrayList<>();
    static final Path OUT = Path.of("target/benchmark");

    @BeforeAll
    static void start() throws Exception {
        server = new FixtureServer();
        pipeline = new Pipeline(s -> { }, new HashMap<>());
        Files.createDirectories(OUT);
        rows.add("page,language,captured,inPageObject,verified,belowThreshold,timeMs,captureMs,validateMs,verifyMs,gates");
    }

    @AfterAll
    static void stop() throws Exception {
        pipeline.close();
        server.close();
        Files.write(OUT.resolve("results.csv"), rows);
    }

    static GenerationResult run(String page, TargetLanguage lang) throws Exception {
        GenerationRequest r = new GenerationRequest();
        r.url = server.url(page);
        r.language = lang;
        long t = System.currentTimeMillis();
        GenerationResult res = pipeline.run(r);
        long total = System.currentTimeMillis() - t;
        OutputWriter.write(res, OUT.resolve(lang.name().toLowerCase(Locale.ROOT)), 70, false);
        long below = res.model.elements.stream().filter(e -> e.confidence() < 70).count();
        StringBuilder gates = new StringBuilder();
        res.checks.forEach(c -> gates.append(c.gate).append('=').append(c.status).append(' '));
        rows.add(String.join(",", page, lang.name(), String.valueOf(res.capture.elements.size()), String.valueOf(res.model.elements.size()),
                String.valueOf(res.verifiedCount()), String.valueOf(below), String.valueOf(total),
                String.valueOf(res.timingsMs.get("capture")), String.valueOf(res.timingsMs.get("validate")),
                String.valueOf(res.timingsMs.get("verify")), gates.toString().trim()));
        for (CheckResult c : res.checks) {
            if (c.gate.equals("Duplicates")) continue;
            assertNotEquals(CheckResult.Status.FAILED, c.status, page + " " + lang + " " + c + "\n" + res.files.values().iterator().next());
        }
        // Rule 3 of the specification: no unvalidated locator reaches the output.
        assertTrue(res.model.elements.stream().allMatch(PageElement::verified));
        return res;
    }

    static PageElement field(GenerationResult r, String name) {
        return r.model.elements.stream().filter(e -> e.fieldName.equals(name)).findFirst()
                .orElseThrow(() -> new AssertionError("no field " + name + " in " + r.model.elements.stream().map(e -> e.fieldName).toList()));
    }

    @Test
    void loginPageInEveryLanguage() throws Exception {
        for (TargetLanguage lang : TargetLanguage.values()) {
            GenerationResult r = run("login.html", lang);
            assertEquals("LoginPage", r.model.className);
            String user = lang == TargetLanguage.PYTHON ? "username_input" : "usernameInput";
            String submit = lang == TargetLanguage.PYTHON ? "sign_in_button" : "signInButton";
            assertEquals(Strategy.TEST_ID, field(r, submit).primary.spec.strategy);
            assertNotNull(field(r, submit).backup, "important buttons keep a backup locator");
            assertNotNull(field(r, user));
            String code = r.files.values().iterator().next();
            assertFalse(code.contains("john.doe@example.com"), "personal data must not reach generated code");
            assertTrue(code.contains(lang == TargetLanguage.PYTHON ? "def login(" : "login("), "composite login method");
        }
    }

    @Test
    void shopHandlesDynamicIdsAndRepeatedItems() throws Exception {
        GenerationResult r = run("shop.html", TargetLanguage.JAVA);
        String code = r.files.values().iterator().next();
        assertFalse(code.contains("cart-83af2c1"), "generated id must not be used");
        assertFalse(code.contains("css-1x2y3z"), "generated class must not be used");
        assertFalse(code.contains("promo-"), "id that changes on reload must not be used");
        PageElement add = r.model.elements.stream().filter(e -> e.repeated).findFirst().orElseThrow();
        assertEquals(4, add.repeatCount);
        assertTrue(code.contains(".nth(index)"));
    }

    @Test
    void formsCoverEveryControlType() throws Exception {
        GenerationResult r = run("forms.html", TargetLanguage.TYPESCRIPT);
        String code = r.files.values().iterator().next();
        assertTrue(code.contains(".selectOption(option)"));
        assertTrue(code.contains(".setChecked(checked)"));
        assertTrue(code.contains(".check()"));
        assertTrue(code.contains("getByRole('button', { name: 'Submit', exact: true })"));
    }

    @Test
    void widgetsCoverFramesShadowDomAndHiddenStates() throws Exception {
        GenerationResult r = run("widgets.html", TargetLanguage.PYTHON);
        String code = r.files.values().iterator().next();
        assertTrue(code.contains("frame_locator(\"iframe[title=\\\"Newsletter\\\"]\")"), "iframe element scoped by its frame");
        assertTrue(code.contains("get_by_test_id(\"rate-5\")"), "shadow DOM element found");
        assertTrue(r.model.elements.stream().anyMatch(e -> e.conditional && e.source.revealedBy != null
                && e.source.revealedBy.contains("Billing")), "element revealed by clicking a tab");
        assertTrue(r.model.elements.stream().anyMatch(e -> e.conditional && e.source.revealedBy != null
                && e.source.revealedBy.contains("FAQ")), "element revealed by an accordion");
    }

    @Test
    void savedHtmlFallbackMode() throws Exception {
        GenerationRequest req = new GenerationRequest();
        req.savedHtml = Files.readString(Path.of("src/test/resources/benchmark/forms.html"));
        req.url = "";
        req.language = TargetLanguage.JAVA;
        GenerationResult res = pipeline.run(req);
        assertTrue(res.warnings.stream().anyMatch(w -> w.contains("saved HTML")));
        assertTrue(res.model.elements.size() >= 8);
        assertTrue(res.checks.stream().filter(c -> c.gate.equals("Compile")).allMatch(c -> c.status == CheckResult.Status.PASSED));
    }

    @Test
    void sampleStyleIsAppliedOnALivePage() throws Exception {
        GenerationRequest req = new GenerationRequest();
        req.url = server.url("login.html");
        req.samples = List.of(Path.of("src/test/resources/samples/java/LoginPage.java"), Path.of("src/test/resources/samples/java/HomePage.java"));
        req.projectRoot = Path.of("src/test/resources/samples/java");
        GenerationResult res = pipeline.run(req);
        String code = res.files.get("LoginPage.java");
        assertTrue(code.startsWith("package com.acme.pages;"));
        assertTrue(code.contains("extends BasePage"));
        assertTrue(code.contains("signInBtn"));
        assertTrue(code.contains("waitForVisible("));
        CheckResult compile = res.checks.stream().filter(c -> c.gate.equals("Compile")).findFirst().orElseThrow();
        assertEquals(CheckResult.Status.PASSED, compile.status, compile.toString());
        CheckResult dup = res.checks.stream().filter(c -> c.gate.equals("Duplicates")).findFirst().orElseThrow();
        assertEquals(CheckResult.Status.FAILED, dup.status, "the sample folder already has a LoginPage.java");
    }
}

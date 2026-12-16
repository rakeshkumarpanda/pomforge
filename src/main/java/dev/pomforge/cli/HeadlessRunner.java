package dev.pomforge.cli;

import dev.pomforge.ai.AiProvider;
import dev.pomforge.ai.AnthropicProvider;
import dev.pomforge.ai.OfflineProvider;
import dev.pomforge.ai.OpenAiCompatibleProvider;
import dev.pomforge.model.TargetLanguage;
import dev.pomforge.pipeline.GenerationRequest;
import dev.pomforge.pipeline.GenerationResult;
import dev.pomforge.pipeline.OutputWriter;
import dev.pomforge.pipeline.Pipeline;
import dev.pomforge.verify.CheckResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/**
 * Command line entry for CI and batch runs. People use the desktop window. This exists so the same
 * pipeline can run in a build or benchmark without a screen.
 *
 * <pre>
 * pomforge --url https://example.com/login --lang java --out build/pages [--samples a.java,b.java]
 *          [--project path] [--auth state.json] [--provider offline|claude|openai] [--model m] [--base-url u]
 * </pre>
 * The API key is read from ANTHROPIC_API_KEY or POMFORGE_API_KEY, never from arguments.
 */
public final class HeadlessRunner {
    static final String HELP = String.join("\n",
            "pomforge-cli: generate validated Playwright page objects without the window.",
            "",
            "  --url <url>            page to capture (repeat for several pages)",
            "  --urls <file>          text file with one URL per line",
            "  --html <file>          saved HTML file instead of a URL",
            "  --lang <language>      java, python, javascript or typescript (default java)",
            "  --out <folder>         where to write the files",
            "  --samples <a,b>        existing page objects to copy the style from",
            "  --project <folder>     project root, used to find the base class",
            "  --auth <file>          Playwright storage state for pages behind a login",
            "  --provider <name>      offline (default), claude or openai",
            "  --model <id>           model for the provider",
            "  --base-url <url>       server for the openai provider",
            "  --class <name>         class name for the page object",
            "  --no-states            do not open tabs, menus and accordions",
            "",
            "The Claude or OpenAI key is read from the POMFORGE_API_KEY environment variable.");


    private HeadlessRunner() {
    }

    public static int run(String[] args) {
        List<String> urls = new ArrayList<>();
        String lang = "java";
        Path out = Path.of("pomforge-out");
        GenerationRequest base = new GenerationRequest();
        String provider = "offline";
        String model = null;
        String baseUrl = null;
        String className = "";
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            String v = i + 1 < args.length ? args[i + 1] : null;
            switch (a) {
                case "--headless" -> { continue; }
                case "--help", "-h" -> {
                    System.out.println(HELP);
                    return 0;
                }
                case "--url" -> { urls.add(v); i++; }
                case "--urls" -> {
                    try {
                        Files.readAllLines(Path.of(v)).stream().map(String::trim).filter(s -> !s.isEmpty() && !s.startsWith("#")).forEach(urls::add);
                    } catch (Exception e) {
                        System.err.println("Could not read " + v);
                        return 2;
                    }
                    i++;
                }
                case "--lang" -> { lang = v; i++; }
                case "--out" -> { out = Path.of(v); i++; }
                case "--samples" -> { for (String s : v.split(",")) base.samples.add(Path.of(s.trim())); i++; }
                case "--project" -> { base.projectRoot = Path.of(v); i++; }
                case "--auth" -> { base.storageState = Path.of(v); i++; }
                case "--provider" -> { provider = v; i++; }
                case "--model" -> { model = v; i++; }
                case "--base-url" -> { baseUrl = v; i++; }
                case "--class" -> { className = v; i++; }
                case "--no-states" -> base.captureStates = false;
                case "--html" -> {
                    try {
                        base.savedHtml = Files.readString(Path.of(v));
                    } catch (Exception e) {
                        System.err.println("Could not read " + v);
                        return 2;
                    }
                    i++;
                }
                default -> {
                    System.err.println("Unknown option " + a + ". Run with --help to see the options.");
                    return 2;
                }
            }
        }
        if (urls.isEmpty() && base.savedHtml == null) {
            System.err.println("Give --url, --urls or --html");
            return 2;
        }
        if (urls.isEmpty()) urls.add("");
        base.language = TargetLanguage.valueOf(lang.toUpperCase(Locale.ROOT));
        String key = System.getenv("POMFORGE_API_KEY");
        AiProvider p = switch (provider) {
            case "claude" -> new AnthropicProvider(key, model);
            case "openai" -> new OpenAiCompatibleProvider(baseUrl, key, model == null ? "llama3.2-vision" : model, true);
            default -> new OfflineProvider();
        };
        base.provider = p;
        int failures = 0;
        try (Pipeline pipeline = new Pipeline(s -> System.out.println("  " + s), new HashMap<>())) {
            for (String url : urls) {
                GenerationRequest req = copy(base);
                req.url = url;
                req.className = urls.size() == 1 ? className : "";
                long t0 = System.currentTimeMillis();
                System.out.println("== " + (url.isEmpty() ? "saved HTML" : url));
                GenerationResult r = pipeline.run(req);
                List<Path> files = OutputWriter.write(r, out, req.reviewThreshold, false);
                System.out.printf(Locale.ROOT, "RESULT url=%s class=%s selected=%d inPageObject=%d verified=%d timeMs=%d tokensIn=%d tokensOut=%d costUsd=%.4f%n",
                        url, r.model.className, r.elements.size(), r.model.elements.size(), r.verifiedCount(),
                        System.currentTimeMillis() - t0, r.inputTokens, r.outputTokens, r.costUsd);
                for (CheckResult c : r.checks) {
                    System.out.println("GATE " + c);
                    if (c.status == CheckResult.Status.FAILED && !c.gate.equals("Duplicates")) failures++;
                }
                files.forEach(f -> System.out.println("WROTE " + f));
            }
        } catch (Exception e) {
            System.err.println("FAILED: " + e.getMessage());
            return 1;
        }
        return failures == 0 ? 0 : 1;
    }

    private static GenerationRequest copy(GenerationRequest b) {
        GenerationRequest r = new GenerationRequest();
        r.savedHtml = b.savedHtml;
        r.storageState = b.storageState;
        r.samples = b.samples;
        r.language = b.language;
        r.projectRoot = b.projectRoot;
        r.provider = b.provider;
        r.captureStates = b.captureStates;
        return r;
    }

    public static void main(String[] args) {
        System.exit(run(args));
    }
}

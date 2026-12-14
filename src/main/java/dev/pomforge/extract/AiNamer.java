package dev.pomforge.extract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.pomforge.ai.AiProvider;
import dev.pomforge.generate.Names;
import dev.pomforge.model.PageElement;
import dev.pomforge.prune.Masker;
import dev.pomforge.style.StyleProfile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Asks the model to name elements, describe their purpose and drop noise, using the masked screenshot,
 * the masked accessibility tree and a compact element list. Raw HTML is never sent.
 */
public final class AiNamer {
    private static final ObjectMapper JSON = new ObjectMapper();

    public static final String SYSTEM = """
            You help a test engineer write Playwright page objects. You get a screenshot of a web page with \
            input fields greyed out, its accessibility tree and a numbered list of elements. Personal data has been \
            replaced with placeholders such as [EMAIL]. Reply with JSON only, no prose and no code fences, in this shape:
            {"pageName": "words naming the page, for example login or product details",
             "elements": [{"id": 1, "name": "words for the field, for example username or sign in", \
            "purpose": "one short sentence", "include": true}]}
            Rules: name every element from its visible label and its place on the page, never from its position \
            (no button1). Use 1 to 4 plain English words. Do not add the element type (no "button" or "input"). \
            Set include to false for decorative or duplicate items that a tester would never use. Keep every id you were given.""";

    public record Outcome(String pageName, AiProvider.Result usage, String error) {
    }

    private AiNamer() {
    }

    public static String buildUserPrompt(List<PageElement> elements, String ariaSnapshot, String title, StyleProfile style) {
        StringBuilder sb = new StringBuilder();
        sb.append("Page title: ").append(Masker.mask(title)).append('\n');
        sb.append("Target language: ").append(style.language.label).append('\n');
        sb.append("\nAccessibility tree (trimmed):\n");
        String tree = Masker.mask(ariaSnapshot == null ? "" : ariaSnapshot);
        sb.append(tree.length() > 6000 ? tree.substring(0, 6000) + "\n..." : tree).append('\n');
        sb.append("\nElements:\n");
        for (int i = 0; i < elements.size(); i++) {
            PageElement pe = elements.get(i);
            var e = pe.source;
            sb.append(i + 1).append(". ").append(Masker.mask(e.describe()));
            if (!e.labelText.isBlank() && !e.labelText.equals(e.name)) sb.append(" label=\"").append(Masker.mask(e.labelText)).append('"');
            if (!e.attr("placeholder").isBlank()) sb.append(" placeholder=\"").append(Masker.mask(e.attr("placeholder"))).append('"');
            if (!e.attr("data-testid").isBlank()) sb.append(" testid=").append(Masker.mask(e.attr("data-testid")));
            if (!e.section.isBlank()) sb.append(" in ").append(Masker.mask(e.section));
            if (pe.repeated) sb.append(" repeated x").append(pe.repeatCount);
            if (e.revealedBy != null) sb.append(" shown after ").append(Masker.mask(e.revealedBy));
            sb.append('\n');
        }
        return sb.toString();
    }

    /** Applies AI names. On any failure the label-based names stay in place and the error is returned. */
    public static Outcome apply(AiProvider provider, List<PageElement> elements, String ariaSnapshot, String title,
                                byte[] maskedJpeg, StyleProfile style, Map<String, String> cache, String cacheKey) {
        if (!provider.usesModel() || elements.isEmpty()) return new Outcome(null, null, null);
        String text = cache == null ? null : cache.get(cacheKey);
        AiProvider.Result usage = null;
        if (text == null) {
            try {
                usage = provider.complete(new AiProvider.Request(SYSTEM, buildUserPrompt(elements, ariaSnapshot, title, style), maskedJpeg, 8000));
                text = usage.text();
                if (cache != null) cache.put(cacheKey, text);
            } catch (AiProvider.AiException e) {
                return new Outcome(null, null, e.getMessage());
            }
        }
        try {
            String pageName = parseInto(text, elements);
            return new Outcome(pageName, usage, null);
        } catch (Exception e) {
            if (cache != null) cache.remove(cacheKey);
            return new Outcome(null, usage, "The model reply was not valid JSON. Names come from labels instead.");
        }
    }

    /** Parses the model reply and updates names, purpose and include flags. Returns the page name. Visible for tests. */
    public static String parseInto(String text, List<PageElement> elements) throws Exception {
        String json = text.trim();
        int start = json.indexOf('{');
        int end = json.lastIndexOf('}');
        if (start < 0 || end <= start) throw new IllegalArgumentException("no JSON object");
        JsonNode root = JSON.readTree(json.substring(start, end + 1));
        Map<Integer, JsonNode> byId = new HashMap<>();
        for (JsonNode n : root.path("elements")) byId.put(n.path("id").asInt(-1), n);
        for (int i = 0; i < elements.size(); i++) {
            JsonNode n = byId.get(i + 1);
            if (n == null) continue;
            PageElement pe = elements.get(i);
            String name = n.path("name").asText("");
            List<String> words = Names.words(name);
            if (!words.isEmpty() && !Masker.containsSensitive(name) && words.size() <= 6) pe.nameWords = new ArrayList<>(words);
            String purpose = n.path("purpose").asText("");
            if (!Masker.containsSensitive(purpose)) pe.purpose = purpose.length() > 140 ? purpose.substring(0, 140) : purpose;
            if (n.has("include") && !n.path("include").asBoolean(true)) pe.include = false;
        }
        String pageName = root.path("pageName").asText("");
        return pageName.isBlank() || Masker.containsSensitive(pageName) ? null : pageName;
    }
}

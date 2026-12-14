package dev.pomforge.generate;

import dev.pomforge.model.CapturedElement;
import dev.pomforge.model.TargetLanguage;
import dev.pomforge.prune.Masker;
import dev.pomforge.locate.DynamicValueDetector;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Builds identifiers from labels, so a button labelled "Sign in" becomes signInButton, not button3. */
public final class Names {

    private static final Set<String> JAVA_KEYWORDS = Set.of("abstract", "assert", "boolean", "break", "byte", "case", "catch", "char",
            "class", "const", "continue", "default", "do", "double", "else", "enum", "extends", "final", "finally", "float", "for", "goto",
            "if", "implements", "import", "instanceof", "int", "interface", "long", "native", "new", "package", "private", "protected",
            "public", "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this", "throw", "throws", "transient",
            "try", "void", "volatile", "while", "true", "false", "null", "var", "record", "yield", "page");
    private static final Set<String> PY_KEYWORDS = Set.of("and", "as", "assert", "async", "await", "break", "class", "continue", "def",
            "del", "elif", "else", "except", "finally", "for", "from", "global", "if", "import", "in", "is", "lambda", "nonlocal", "not",
            "or", "pass", "raise", "return", "try", "while", "with", "yield", "none", "true", "false", "page", "self");
    private static final Set<String> NOISE = Set.of("the", "a", "an", "button", "btn", "link", "input", "field", "textbox", "click", "here",
            "please", "your", "to", "of", "and", "for");

    private static final String[] DIGITS = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine"};

    private Names() {
    }

    /** Words describing the element, taken from the best available label. */
    public static List<String> baseWords(CapturedElement e) {
        for (String candidate : List.of(e.labelText, e.name, e.attr("placeholder"), e.attr("aria-label"), e.attr("title"),
                e.text, e.attr("data-testid"), e.attr("data-test"), e.attr("name"), e.attr("id"), e.attr("alt"))) {
            if (candidate == null || candidate.isBlank() || Masker.containsSensitive(candidate) || DynamicValueDetector.isDynamic(candidate)) continue;
            List<String> words = words(candidate);
            if (!words.isEmpty()) return words.size() > 4 ? words.subList(0, 4) : words;
        }
        return List.of(e.tag.isEmpty() ? "element" : e.tag);
    }

    /** Splits text, camelCase, snake_case and kebab-case into lowercase words, dropping noise words. */
    public static List<String> words(String text) {
        String ascii = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String spaced = ascii.replaceAll("([a-z0-9])([A-Z])", "$1 $2").replaceAll("[^A-Za-z0-9]+", " ").trim();
        List<String> out = new ArrayList<>();
        for (String w : spaced.split("\\s+")) {
            if (w.isEmpty()) continue;
            String lw = w.toLowerCase(Locale.ROOT);
            if (NOISE.contains(lw)) continue;
            out.add(lw);
        }
        if (out.isEmpty()) {
            for (String w : spaced.split("\\s+")) if (!w.isEmpty()) out.add(w.toLowerCase(Locale.ROOT));
        }
        // A leading digit reads badly in identifiers, so "5 stars" becomes "five stars".
        if (!out.isEmpty() && out.get(0).matches("\\d")) out.set(0, DIGITS[out.get(0).charAt(0) - '0']);
        return out;
    }

    public static String camel(List<String> words) {
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (w.isEmpty()) continue;
            if (sb.length() == 0) sb.append(w.toLowerCase(Locale.ROOT));
            else sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase(Locale.ROOT));
        }
        String s = sb.toString();
        if (s.isEmpty()) s = "element";
        if (Character.isDigit(s.charAt(0))) s = "n" + s;
        return s;
    }

    public static String pascal(List<String> words) {
        String c = camel(words);
        return Character.toUpperCase(c.charAt(0)) + c.substring(1);
    }

    public static String snake(List<String> words) {
        String s = String.join("_", words.stream().map(w -> w.toLowerCase(Locale.ROOT)).toList());
        if (s.isEmpty()) s = "element";
        if (Character.isDigit(s.charAt(0))) s = "n_" + s;
        return s;
    }

    /** Field name in the language's casing, with the suffix from the style profile. */
    public static String fieldName(List<String> base, String suffix, TargetLanguage lang) {
        List<String> all = new ArrayList<>(base);
        List<String> suffixWords = words(suffix.isEmpty() ? "" : suffix.replaceAll("([a-z])([A-Z])", "$1 $2"));
        if (suffixWords.isEmpty() && !suffix.isEmpty()) suffixWords = List.of(suffix.toLowerCase(Locale.ROOT));
        // Do not repeat the suffix if the label already ends with it, for example "Search" + "Input".
        if (!suffixWords.isEmpty() && !all.isEmpty() && all.get(all.size() - 1).equals(suffixWords.get(suffixWords.size() - 1))) {
            suffixWords = List.of();
        }
        all.addAll(suffixWords);
        String name = lang == TargetLanguage.PYTHON ? snake(all) : camel(all);
        return safe(name, lang);
    }

    public static String safe(String name, TargetLanguage lang) {
        Set<String> kw = lang == TargetLanguage.PYTHON ? PY_KEYWORDS : JAVA_KEYWORDS;
        return kw.contains(name.toLowerCase(Locale.ROOT)) ? name + (lang == TargetLanguage.PYTHON ? "_el" : "El") : name;
    }

    /** Method name such as clickSignIn / click_sign_in. */
    public static String method(String verb, List<String> base, String tail, TargetLanguage lang) {
        List<String> all = new ArrayList<>();
        all.add(verb);
        all.addAll(base);
        if (tail != null && !tail.isEmpty()) all.addAll(words(tail));
        return safe(lang == TargetLanguage.PYTHON ? snake(all) : camel(all), lang);
    }

    public static boolean isIdentifier(String s, TargetLanguage lang) {
        if (s == null || s.isEmpty()) return false;
        if (lang == TargetLanguage.PYTHON) return s.matches("[a-z_][a-z0-9_]*");
        return s.matches("[a-z][A-Za-z0-9]*");
    }
}

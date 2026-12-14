package dev.pomforge.prune;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Masks personal data and secrets before anything is sent to an AI provider.
 * The same rules decide which text is unsafe to place in generated code.
 */
public final class Masker {

    private record Rule(String label, Pattern pattern) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule("JWT", Pattern.compile("\\beyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}")),
            new Rule("KEY", Pattern.compile("\\b(?:sk|pk|rk|ghp|gho|ghs|xox[abp]|AKIA)[-_A-Za-z0-9]{12,}")),
            new Rule("BEARER", Pattern.compile("(?i)\\bbearer\\s+[A-Za-z0-9._~+/-]{12,}=*")),
            new Rule("EMAIL", Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")),
            new Rule("CARD", Pattern.compile("\\b(?:\\d[ -]?){13,19}\\b")),
            new Rule("PHONE", Pattern.compile("(?<![\\w])\\+?\\d[\\d ()-]{7,}\\d(?![\\w])")),
            new Rule("TOKEN", Pattern.compile("\\b(?=[A-Za-z0-9_-]*\\d)(?=[A-Za-z0-9_-]*[A-Za-z])[A-Za-z0-9_-]{32,}\\b")),
            new Rule("IP", Pattern.compile("\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b")));

    private Masker() {
    }

    /** Replaces every sensitive match with a placeholder such as [EMAIL]. */
    public static String mask(String text) {
        if (text == null || text.isEmpty()) return text;
        String out = text;
        for (Rule rule : RULES) {
            Matcher m = rule.pattern.matcher(out);
            out = m.replaceAll("[" + rule.label + "]");
        }
        return out;
    }

    /** True when the text contains anything the masking rules would replace. */
    public static boolean containsSensitive(String text) {
        if (text == null || text.isEmpty()) return false;
        for (Rule rule : RULES) {
            if (rule.pattern.matcher(text).find()) return true;
        }
        return false;
    }
}

package dev.pomforge.locate;

import java.util.List;
import java.util.regex.Pattern;

/** Spots generated ids and class names that change between builds or page loads. */
public final class DynamicValueDetector {

    private static final List<Pattern> PATTERNS = List.of(
            Pattern.compile("^css-[a-z0-9]{4,}"),                       // emotion
            Pattern.compile("^sc-[a-zA-Z0-9]{4,}"),                     // styled-components
            Pattern.compile("^jss\\d+"),
            Pattern.compile("^(?:ember|mui|react-select|headlessui|radix|downshift|rc-tabs|ng-tns|cdk|mat-[a-z-]+)-?.*\\d"),
            Pattern.compile("^:r[0-9a-z]+:$"),                          // React useId
            Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\d{4,}"),                                 // long digit runs such as timestamps
            Pattern.compile("^[a-zA-Z]+[-_](?=[a-z0-9]*\\d)[a-z0-9]{5,}$"),   // btn-83af2
            Pattern.compile("^(?=.*\\d)(?=.*[a-zA-Z])[a-zA-Z0-9]{10,}$"),      // hash-like tokens
            Pattern.compile("__[a-zA-Z0-9]{5,}$"),                      // CSS modules suffix Button__x7Gh2
            Pattern.compile("_[a-zA-Z0-9]{5}$"));                       // CSS modules short hash

    private DynamicValueDetector() {
    }

    public static boolean isDynamic(String value) {
        if (value == null || value.isBlank()) return false;
        String v = value.trim();
        for (Pattern p : PATTERNS) {
            if (p.matcher(v).find()) return true;
        }
        return false;
    }

    /** Class names from a class attribute that look stable. */
    public static List<String> stableClasses(String classAttr) {
        if (classAttr == null) return List.of();
        return java.util.Arrays.stream(classAttr.trim().split("\\s+"))
                .filter(c -> !c.isBlank())
                .filter(c -> !isDynamic(c))
                .filter(c -> c.matches("[A-Za-z_-][A-Za-z0-9_-]*"))
                .filter(c -> !c.matches("(?i)(active|hover|focus|selected|open|show|hidden|disabled|is-.*|has-.*|ng-.*)"))
                .toList();
    }
}

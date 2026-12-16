package dev.pomforge.verify;

import dev.pomforge.style.StyleProfile;
import dev.pomforge.style.StyleProfileExtractor;

import java.util.List;
import java.util.Objects;

/** Parses the generated class again and compares the rules it follows with the style profile. */
public final class StyleChecker {

    private StyleChecker() {
    }

    public static CheckResult check(String generated, StyleProfile expected) {
        StyleProfile actual = StyleProfileExtractor.fromSources(expected.language, List.of(generated));
        CheckResult r = new CheckResult("Style", CheckResult.Status.PASSED);
        compare(r, "base class", expected.baseClass, actual.baseClass);
        compare(r, "class suffix", expected.classSuffix, actual.classSuffix);
        compare(r, "locator declaration", expected.locatorDeclaration, actual.locatorDeclaration);
        if (expected.language == dev.pomforge.model.TargetLanguage.JAVA) {
            compare(r, "package", expected.packageName, actual.packageName);
            compare(r, "action return type (fluent)", expected.fluentActions, actual.fluentActions);
        }
        if (!expected.waitHelper.isBlank()) compare(r, "wait helper", expected.waitHelper, actual.waitHelper);
        if (r.status == CheckResult.Status.PASSED) r.messages.add("Generated code follows the style profile");
        return r;
    }

    private static void compare(CheckResult r, String rule, Object want, Object got) {
        if (!Objects.equals(want, got)) {
            r.status = CheckResult.Status.FAILED;
            r.messages.add(rule + ": expected " + want + " but found " + got);
        }
    }
}

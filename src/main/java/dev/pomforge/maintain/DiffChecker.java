package dev.pomforge.maintain;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import dev.pomforge.generate.Names;
import dev.pomforge.locate.CandidateGenerator;
import dev.pomforge.locate.LocatorProbe;
import dev.pomforge.locate.PlaywrightProbe;
import dev.pomforge.model.CapturedElement;
import dev.pomforge.model.LocatorSpec;
import dev.pomforge.model.PageCapture;
import dev.pomforge.model.TargetLanguage;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Diff mode: checks every locator in an existing page object against the current page. For each broken one it
 * finds the matching element by role, name and text, then proposes a new locator that passed validation.
 * Nothing is changed in place. The caller gets a fixed copy and a report to review.
 */
public final class DiffChecker {

    public static class Finding {
        public ExistingLocator existing;
        public int count;
        public boolean ok;
        public CapturedElement match;
        public LocatorSpec proposal;
        public String note = "";
    }

    public static class Result {
        public List<Finding> findings = new ArrayList<>();
        public List<CapturedElement> newElements = new ArrayList<>();
        public String fixedSource;
        public String report;
    }

    private DiffChecker() {
    }

    public static Result check(Page page, PageCapture capture, String source, TargetLanguage lang, String rootExpr) {
        Result res = new Result();
        LocatorProbe probe = new PlaywrightProbe(page);
        CandidateGenerator gen = new CandidateGenerator();
        String fixed = source;
        Set<CapturedElement> used = new HashSet<>();
        for (ExistingLocator ex : LocatorParser.parse(source)) {
            Finding f = new Finding();
            f.existing = ex;
            f.count = count(page, ex);
            f.ok = f.count == 1;
            if (!f.ok) {
                f.match = bestMatch(ex, capture.elements, used);
                if (f.match != null) {
                    used.add(f.match);
                    for (LocatorSpec s : gen.candidates(f.match)) {
                        if (probe.count(s) == 1) {
                            f.proposal = s;
                            break;
                        }
                    }
                }
                if (f.proposal != null) {
                    String replacement = f.proposal.render(lang, "");
                    fixed = fixed.replace(ex.sourceText, replacement);
                    f.note = "Replaced with a validated locator for " + f.match.describe();
                } else {
                    f.note = f.match == null ? "Element seems to be gone from the page" : "Matching element found but no locator passed";
                }
            } else {
                capture.elements.stream().filter(e -> matchesExisting(ex, e)).findFirst().ifPresent(used::add);
            }
            res.findings.add(f);
        }
        for (CapturedElement e : capture.elements) {
            if (e.visible && !used.contains(e) && !e.name.isBlank() && !"label".equals(e.tag)) res.newElements.add(e);
        }
        res.fixedSource = fixed;
        res.report = report(res, capture.url);
        return res;
    }

    static int count(Page page, ExistingLocator ex) {
        try {
            Locator l = switch (ex.method) {
                case "testid" -> page.getByTestId(ex.value);
                case "label" -> page.getByLabel(ex.value, new Page.GetByLabelOptions().setExact(ex.exact));
                case "placeholder" -> page.getByPlaceholder(ex.value, new Page.GetByPlaceholderOptions().setExact(ex.exact));
                case "text" -> page.getByText(ex.value, new Page.GetByTextOptions().setExact(ex.exact));
                case "role" -> ex.roleName.isEmpty() ? page.getByRole(AriaRole.valueOf(ex.role))
                        : page.getByRole(AriaRole.valueOf(ex.role), new Page.GetByRoleOptions().setName(ex.roleName).setExact(ex.exact));
                default -> page.locator(ex.value);
            };
            return l.count();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    static boolean matchesExisting(ExistingLocator ex, CapturedElement e) {
        return switch (ex.method) {
            case "testid" -> ex.value.equals(e.attr("data-testid"));
            case "role" -> ex.role.equalsIgnoreCase(e.role) && ex.roleName.equalsIgnoreCase(e.name);
            case "label" -> ex.value.equalsIgnoreCase(e.labelText);
            default -> false;
        };
    }

    /** Scores elements by role, words in the name and field name, and test id. Visible for tests. */
    static CapturedElement bestMatch(ExistingLocator ex, List<CapturedElement> elements, Set<CapturedElement> used) {
        Set<String> want = new HashSet<>(Names.words(ex.field));
        want.addAll(Names.words(ex.value));
        want.addAll(Names.words(ex.roleName));
        CapturedElement best = null;
        double bestScore = 0;
        for (CapturedElement e : elements) {
            if (used.contains(e) || !e.visible) continue;
            double s = 0;
            if (ex.role != null && ex.role.equalsIgnoreCase(e.role)) s += 2;
            Set<String> have = new HashSet<>(Names.words(e.name));
            have.addAll(Names.words(e.labelText));
            have.addAll(Names.words(e.attr("data-testid")));
            have.addAll(Names.words(e.attr("placeholder")));
            have.addAll(Names.words(e.attr("id")));
            Set<String> inter = new HashSet<>(want);
            inter.retainAll(have);
            Set<String> union = new HashSet<>(want);
            union.addAll(have);
            if (!union.isEmpty()) s += 6.0 * inter.size() / union.size();
            String f = ex.field.toLowerCase();
            String kind = e.role.isEmpty() ? e.tag : e.role;
            if ((f.endsWith("button") || f.endsWith("btn")) && "button".equals(kind)) s += 1;
            if ((f.endsWith("input") || f.endsWith("field")) && ("textbox".equals(kind) || "input".equals(e.tag))) s += 1;
            if (f.endsWith("link") && "link".equals(kind)) s += 1;
            if (s > bestScore) {
                bestScore = s;
                best = e;
            }
        }
        return bestScore >= 2.5 ? best : null;
    }

    static String report(Result r, String url) {
        StringBuilder sb = new StringBuilder("# POMForge diff report\n\n- Page: ").append(url).append("\n");
        long broken = r.findings.stream().filter(f -> !f.ok).count();
        long fixed = r.findings.stream().filter(f -> f.proposal != null).count();
        sb.append("- Locators checked: ").append(r.findings.size()).append(", broken: ").append(broken).append(", fixed: ").append(fixed).append("\n\n");
        sb.append("| Line | Field | Locator | Matches | Proposal | Note |\n| --- | --- | --- | --- | --- | --- |\n");
        for (Finding f : r.findings) {
            sb.append("| ").append(f.existing.line).append(" | ").append(f.existing.field).append(" | `").append(f.existing.describe().replace("|", "\\|"))
                    .append("` | ").append(f.count).append(" | ")
                    .append(f.proposal == null ? (f.ok ? "OK" : "") : "`" + f.proposal.display().replace("|", "\\|") + "`")
                    .append(" | ").append(f.note).append(" |\n");
        }
        if (!r.newElements.isEmpty()) {
            sb.append("\n## Elements on the page that the page object does not cover\n\n");
            r.newElements.stream().limit(40).forEach(e -> sb.append("- ").append(e.describe()).append('\n'));
        }
        return sb.toString();
    }
}

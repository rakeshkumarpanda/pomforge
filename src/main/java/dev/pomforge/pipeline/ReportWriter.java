package dev.pomforge.pipeline;

import dev.pomforge.model.PageElement;
import dev.pomforge.model.ValidatedLocator;
import dev.pomforge.verify.CheckResult;

import java.util.Locale;
import java.util.Map;

/** Writes the review report: locators, confidence, warnings, skipped elements, gates, time and cost. */
public final class ReportWriter {

    private ReportWriter() {
    }

    public static String markdown(GenerationResult r, int threshold) {
        StringBuilder sb = new StringBuilder();
        var m = r.model;
        sb.append("# POMForge report: ").append(m.className).append("\n\n");
        sb.append("- Page: ").append(m.url.isBlank() ? "(saved HTML)" : m.url).append('\n');
        sb.append("- Language: ").append(m.lang().label).append('\n');
        sb.append("- Browser: ").append(r.browser).append('\n');
        sb.append("- AI: ").append(r.aiDescription).append('\n');
        sb.append("- Elements captured: ").append(r.capture.elements.size())
                .append(", selected: ").append(r.elements.size())
                .append(", in page object: ").append(m.elements.size()).append('\n');
        sb.append("- Tokens: ").append(r.inputTokens).append(" in, ").append(r.outputTokens).append(" out. Estimated cost: $")
                .append(String.format(Locale.ROOT, "%.4f", r.costUsd)).append('\n');
        sb.append("- Time: ").append(String.format(Locale.ROOT, "%.1f", r.totalMs() / 1000.0)).append(" s (");
        boolean first = true;
        for (Map.Entry<String, Long> e : r.timingsMs.entrySet()) {
            if (!first) sb.append(", ");
            sb.append(e.getKey()).append(' ').append(e.getValue()).append(" ms");
            first = false;
        }
        sb.append(")\n\n");

        sb.append("## Quality gates\n\n| Gate | Result | Details |\n| --- | --- | --- |\n");
        for (CheckResult c : r.checks) {
            sb.append("| ").append(c.gate).append(" | ").append(c.status).append(" | ")
                    .append(cell(String.join("; ", c.messages))).append(" |\n");
        }

        sb.append("\n## Locators\n\n| Field | Locator | Confidence | Backup | Notes |\n| --- | --- | --- | --- | --- |\n");
        for (PageElement e : m.elements) {
            StringBuilder notes = new StringBuilder();
            if (e.conditional) notes.append("Conditional").append(e.source.revealedBy == null ? "" : " (" + e.source.revealedBy + ")").append(". ");
            if (e.repeated) notes.append("Repeated x").append(e.repeatCount).append(". ");
            if (e.confidence() < threshold) notes.append("Needs review. ");
            e.warnings.forEach(w -> notes.append(w).append(' '));
            sb.append("| ").append(e.fieldName).append(" | `").append(cell(e.primary.spec.display())).append("` | ")
                    .append(e.confidence()).append(" | ")
                    .append(e.backup == null ? "" : "`" + cell(e.backup.spec.display()) + "`").append(" | ")
                    .append(cell(notes.toString().trim())).append(" |\n");
        }

        sb.append("\n## Elements left out\n\n");
        boolean any = false;
        for (PageElement e : r.elements) {
            if (m.elements.contains(e)) continue;
            any = true;
            String why = !e.include && e.primary != null && e.primary.passes() ? "excluded in review or by the AI" : "no locator passed all checks";
            sb.append("- ").append(cell(e.source.describe())).append(": ").append(why);
            if (e.primary != null) {
                ValidatedLocator v = e.primary;
                sb.append(". Best attempt `").append(cell(v.spec.display())).append("`");
                if (!v.notes.isEmpty()) sb.append(" (").append(cell(String.join(", ", v.notes))).append(")");
            }
            sb.append('\n');
        }
        if (!any) sb.append("None.\n");

        if (!r.warnings.isEmpty()) {
            sb.append("\n## Warnings\n\n");
            r.warnings.forEach(w -> sb.append("- ").append(w).append('\n'));
        }
        return sb.toString();
    }

    private static String cell(String s) {
        return s.replace("|", "\\|").replace("\n", " ");
    }
}

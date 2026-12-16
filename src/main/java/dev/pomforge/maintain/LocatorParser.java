package dev.pomforge.maintain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds Playwright locator calls in an existing page object written in Java, Python, JavaScript or TypeScript. */
public final class LocatorParser {
    private static final String STR = "(?:\"((?:[^\"\\\\]|\\\\.)*)\"|'((?:[^'\\\\]|\\\\.)*)')";
    private static final Pattern SIMPLE = Pattern.compile(
            "\\.(getByTestId|get_by_test_id|getByLabel|get_by_label|getByPlaceholder|get_by_placeholder|getByText|get_by_text|locator)\\(\\s*" + STR + "([^)]*)\\)");
    private static final Pattern ROLE = Pattern.compile(
            "\\.(?:getByRole|get_by_role)\\(\\s*(?:AriaRole\\.(\\w+)|" + STR + ")" // role
                    + "(\\s*,\\s*(?:new\\s+\\w+\\.GetByRoleOptions\\(\\)[^;\\n]*?|\\{[^}]*\\}|[^)]*))?\\)");
    private static final Pattern NAME_IN_OPTIONS = Pattern.compile("(?:setName\\(|name\\s*[:=]\\s*)" + STR);
    private static final Pattern FIELD_ON_LINE = Pattern.compile("(?:this\\.|self\\.)?(\\w+)\\s*=\\s*[^=]");
    private static final Pattern GETTER = Pattern.compile("(?:get\\s+(\\w+)\\s*\\(\\s*\\)|Locator\\s+(\\w+)\\s*\\(\\s*\\)|def\\s+(\\w+)\\s*\\(\\s*self\\s*\\))");

    private LocatorParser() {
    }

    public static List<ExistingLocator> parse(String source) {
        List<ExistingLocator> out = new ArrayList<>();
        String[] lines = source.replace("\r\n", "\n").split("\n", -1);
        String lastGetter = "";
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            Matcher g = GETTER.matcher(line);
            if (g.find()) lastGetter = g.group(1) != null ? g.group(1) : g.group(2) != null ? g.group(2) : g.group(3);
            String field = fieldOf(line, lastGetter);
            Matcher m = SIMPLE.matcher(line);
            while (m.find()) {
                ExistingLocator l = new ExistingLocator();
                String fn = m.group(1).toLowerCase(Locale.ROOT).replace("_", "");
                l.method = switch (fn) {
                    case "getbytestid" -> "testid";
                    case "getbylabel" -> "label";
                    case "getbyplaceholder" -> "placeholder";
                    case "getbytext" -> "text";
                    default -> "css";
                };
                l.value = unescape(m.group(2) != null ? m.group(2) : m.group(3));
                l.exact = m.group(4) != null && m.group(4).matches("(?s).*(setExact\\(true\\)|exact\\s*[:=]\\s*(true|True)).*");
                l.sourceText = m.group(0);
                l.line = i + 1;
                l.field = field;
                if ("css".equals(l.method) && l.value.startsWith("xpath=")) l.method = "xpath";
                out.add(l);
            }
            Matcher r = ROLE.matcher(line);
            while (r.find()) {
                ExistingLocator l = new ExistingLocator();
                l.method = "role";
                l.role = (r.group(1) != null ? r.group(1) : r.group(2) != null ? r.group(2) : r.group(3)).toUpperCase(Locale.ROOT);
                String opts = r.group(4) == null ? "" : r.group(4);
                Matcher n = NAME_IN_OPTIONS.matcher(opts);
                if (n.find()) l.roleName = unescape(n.group(1) != null ? n.group(1) : n.group(2));
                l.exact = opts.matches("(?s).*(setExact\\(true\\)|exact\\s*[:=]\\s*(true|True)).*");
                l.sourceText = r.group(0);
                l.line = i + 1;
                l.field = field;
                out.add(l);
            }
        }
        return out;
    }

    private static String fieldOf(String line, String lastGetter) {
        Matcher f = FIELD_ON_LINE.matcher(line.trim());
        if (f.find() && (line.contains("getBy") || line.contains("get_by") || line.contains("locator("))) return f.group(1);
        return lastGetter == null ? "" : lastGetter;
    }

    private static String unescape(String s) {
        return s.replace("\\\"", "\"").replace("\\'", "'").replace("\\\\", "\\");
    }
}

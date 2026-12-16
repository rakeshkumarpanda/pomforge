package dev.pomforge.maintain;

/** A locator found in an existing page object, with where it sits in the file. */
public class ExistingLocator {
    public String field = "";
    public String method;
    public String value = "";
    /** Role name, for getByRole. */
    public String role;
    public String roleName = "";
    public boolean exact;
    /** Exact source text of the call, so it can be replaced. */
    public String sourceText;
    public int line;

    public String describe() {
        return switch (method) {
            case "role" -> "getByRole(" + role + (roleName.isEmpty() ? "" : ", \"" + roleName + "\"") + ")";
            case "testid" -> "getByTestId(\"" + value + "\")";
            case "label" -> "getByLabel(\"" + value + "\")";
            case "placeholder" -> "getByPlaceholder(\"" + value + "\")";
            case "text" -> "getByText(\"" + value + "\")";
            default -> "locator(\"" + value + "\")";
        };
    }
}

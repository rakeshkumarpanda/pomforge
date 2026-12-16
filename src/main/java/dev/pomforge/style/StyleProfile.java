package dev.pomforge.style;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import dev.pomforge.model.TargetLanguage;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Conventions learned from the team's sample page objects. Saved as pomforge-style.json so the
 * user can read and edit it. Every generated file is checked against it.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class StyleProfile {

    public enum LocatorDeclaration {
        /** Final fields assigned in the constructor (Java), properties set in the constructor (JS/TS), attributes in __init__ (Python). */
        FIELDS_IN_CONSTRUCTOR,
        /** Getter methods or properties that return the locator each time. */
        GETTERS
    }

    public TargetLanguage language = TargetLanguage.JAVA;
    /** Java package, or empty. */
    public String packageName = "";
    public String classSuffix = "Page";
    /** Base class name such as BasePage, or empty. */
    public String baseClass = "";
    /** Import line for the base class in JS, TS or Python, for example "from pages.base_page import BasePage". */
    public String baseClassImport = "";
    /** Name of the field that holds the Playwright page. */
    public String pageField = "page";
    /** True when the base class stores the page, so the generated class must not declare it again. */
    public boolean pageFieldInherited;
    public LocatorDeclaration locatorDeclaration = LocatorDeclaration.FIELDS_IN_CONSTRUCTOR;
    /** Field name suffix per element kind, for example button -> Button. */
    public Map<String, String> fieldSuffixes = defaultSuffixes();
    /** Action methods return the page object so calls can be chained. */
    public boolean fluentActions = true;
    /** Wait helper method from the base class, for example waitForVisible. Empty when the samples do not use one. */
    public String waitHelper = "";
    /** Simple name of an annotation the samples put on action methods, for example Step. */
    public String stepAnnotation = "";
    /** Import for the step annotation. */
    public String stepAnnotationImport = "";
    /** Python only: the samples use the async Playwright API. */
    public boolean pythonAsync;
    /** JS or TS: use single quotes. */
    public boolean singleQuotes = true;
    /** JS: module system, "esm" or "cjs". */
    public String jsModules = "esm";
    public int indent = 4;
    /** Test framework for the smoke test: junit5, testng, pytest, playwright-test. */
    public String testFramework = "junit5";
    /** Where the rules came from, for the report. */
    public List<String> learnedFrom = new ArrayList<>();
    /** Things the extractor noticed but could not turn into a rule. */
    public List<String> notes = new ArrayList<>();

    public static Map<String, String> defaultSuffixes() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("button", "Button");
        m.put("link", "Link");
        m.put("input", "Input");
        m.put("checkbox", "Checkbox");
        m.put("radio", "Radio");
        m.put("select", "Select");
        m.put("tab", "Tab");
        m.put("heading", "Heading");
        m.put("text", "Text");
        m.put("menuitem", "MenuItem");
        m.put("frame", "Frame");
        m.put("element", "Element");
        return m;
    }

    public static StyleProfile defaults(TargetLanguage lang) {
        StyleProfile p = new StyleProfile();
        p.language = lang;
        switch (lang) {
            case JAVA -> {
                p.packageName = "pages";
                p.testFramework = "junit5";
            }
            case PYTHON -> {
                p.pageField = "page";
                p.testFramework = "pytest";
                p.fluentActions = false;
            }
            case JAVASCRIPT, TYPESCRIPT -> {
                p.indent = 2;
                p.testFramework = "playwright-test";
                p.fluentActions = false;
            }
        }
        return p;
    }
}

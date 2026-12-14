package dev.pomforge.style;

import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.JavaParser;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.ImportDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.AssignExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.stmt.ExplicitConstructorInvocationStmt;
import com.github.javaparser.ast.stmt.ReturnStmt;
import dev.pomforge.model.TargetLanguage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Learns a {@link StyleProfile} from sample page objects. Java is parsed with JavaParser, other languages with patterns. */
public final class StyleProfileExtractor {

    private StyleProfileExtractor() {
    }

    public static StyleProfile fromFiles(List<Path> samples) throws IOException {
        if (samples.isEmpty()) throw new IllegalArgumentException("At least one sample page object is needed");
        TargetLanguage lang = TargetLanguage.fromFileName(samples.get(0).getFileName().toString());
        if (lang == null) throw new IllegalArgumentException("Unsupported sample file: " + samples.get(0).getFileName());
        List<String> sources = new ArrayList<>();
        for (Path p : samples) {
            TargetLanguage l = TargetLanguage.fromFileName(p.getFileName().toString());
            if (l != lang) throw new IllegalArgumentException("All samples must use the same language. " + p.getFileName() + " is " + l);
            sources.add(Files.readString(p).replace("\r\n", "\n").replace('\r', '\n'));
        }
        StyleProfile profile = fromSources(lang, sources);
        samples.forEach(p -> profile.learnedFrom.add(p.getFileName().toString()));
        return profile;
    }

    public static StyleProfile fromSources(TargetLanguage lang, List<String> sources) {
        return switch (lang) {
            case JAVA -> fromJava(sources);
            case PYTHON -> fromPython(sources);
            case JAVASCRIPT, TYPESCRIPT -> fromScript(lang, sources);
        };
    }

    // ---------------------------------------------------------------- Java

    static StyleProfile fromJava(List<String> sources) {
        StyleProfile p = StyleProfile.defaults(TargetLanguage.JAVA);
        Votes votes = new Votes();
        JavaParser parser = new JavaParser(new ParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_17));
        for (String src : sources) {
            ParseResult<CompilationUnit> result = parser.parse(src);
            if (result.getResult().isEmpty() || !result.isSuccessful()) {
                p.notes.add("A sample could not be parsed: " + result.getProblems().stream().findFirst().map(Object::toString).orElse("unknown error"));
                continue;
            }
            CompilationUnit cu = result.getResult().get();
            cu.getPackageDeclaration().ifPresent(pd -> votes.add("package", pd.getNameAsString()));
            for (ImportDeclaration imp : cu.getImports()) {
                String n = imp.getNameAsString();
                if (n.startsWith("org.testng")) votes.add("test", "testng");
                if (n.startsWith("org.junit")) votes.add("test", "junit5");
            }
            votes.add("indent", String.valueOf(detectIndent(src)));
            for (ClassOrInterfaceDeclaration cls : cu.findAll(ClassOrInterfaceDeclaration.class)) {
                if (cls.isInterface() || !cls.isTopLevelType()) continue;
                String name = cls.getNameAsString();
                for (String suffix : List.of("PageObject", "Page", "Screen", "PO", "View", "Component")) {
                    if (name.endsWith(suffix) && name.length() > suffix.length()) {
                        votes.add("suffix", suffix);
                        break;
                    }
                }
                cls.getExtendedTypes().stream().findFirst().ifPresent(t -> votes.add("base", t.getNameAsString()));

                boolean hasPageField = false;
                List<String> locatorFields = new ArrayList<>();
                for (FieldDeclaration f : cls.getFields()) {
                    for (VariableDeclarator v : f.getVariables()) {
                        String type = v.getTypeAsString();
                        if (type.equals("Page")) {
                            hasPageField = true;
                            votes.add("pageField", v.getNameAsString());
                        }
                        if (type.equals("Locator")) {
                            locatorFields.add(v.getNameAsString());
                            String[] m = SuffixRules.match(v.getNameAsString());
                            if (m != null) votes.add("sfx:" + m[0], m[1]);
                        }
                    }
                }
                for (ConstructorDeclaration c : cls.getConstructors()) {
                    boolean callsSuper = c.findAll(ExplicitConstructorInvocationStmt.class).stream().anyMatch(s -> !s.isThis());
                    if (callsSuper && !hasPageField) {
                        votes.add("inherited", "true");
                        c.getParameters().stream().filter(par -> par.getTypeAsString().equals("Page"))
                                .findFirst().ifPresent(par -> votes.add("pageField", par.getNameAsString()));
                    }
                    long assigned = c.findAll(AssignExpr.class).stream()
                            .filter(a -> locatorFields.stream().anyMatch(n -> a.getTarget().toString().endsWith(n))).count();
                    if (assigned > 0) votes.add("decl", "FIELDS", (int) assigned);
                }
                for (FieldDeclaration f : cls.getFields()) {
                    for (VariableDeclarator v : f.getVariables()) {
                        if (v.getTypeAsString().equals("Locator") && v.getInitializer().isPresent()) votes.add("decl", "FIELDS");
                    }
                }
                for (MethodDeclaration m : cls.getMethods()) {
                    String ret = m.getTypeAsString();
                    if (ret.equals("Locator") && m.getParameters().isEmpty()) {
                        votes.add("decl", "GETTERS");
                        String[] sm = SuffixRules.match(m.getNameAsString().replaceFirst("^get", ""));
                        if (sm != null) votes.add("sfx:" + sm[0], sm[1]);
                    }
                    boolean isAction = m.isPublic() && !ret.equals("Locator") && !ret.equals("boolean") && !ret.equals("String")
                            && !m.getNameAsString().startsWith("get") && !m.getNameAsString().startsWith("is");
                    if (isAction) {
                        boolean returnsThis = m.findAll(ReturnStmt.class).stream()
                                .anyMatch(r -> r.getExpression().map(e -> e.isThisExpr()).orElse(false));
                        if (returnsThis) votes.add("fluent", "true");
                        else if (ret.equals("void")) votes.add("fluent", "false");
                        for (AnnotationExpr a : m.getAnnotations()) {
                            String an = a.getNameAsString();
                            if (!List.of("Override", "Test", "Deprecated", "SuppressWarnings").contains(an)) {
                                votes.add("annotation", an);
                                for (ImportDeclaration imp : cu.getImports()) {
                                    if (imp.getNameAsString().endsWith("." + an)) votes.add("annotationImport", imp.getNameAsString());
                                }
                            }
                        }
                    }
                    for (MethodCallExpr call : m.findAll(MethodCallExpr.class)) {
                        String cn = call.getNameAsString();
                        boolean local = call.getScope().isEmpty() || call.getScope().get().isThisExpr();
                        if (local && cn.startsWith("wait") && call.getArguments().size() == 1) votes.add("wait", cn);
                    }
                }
            }
        }
        votes.top("package").ifPresent(v -> p.packageName = v);
        votes.top("suffix").ifPresent(v -> p.classSuffix = v);
        votes.top("base").ifPresent(v -> p.baseClass = v);
        votes.top("pageField").ifPresent(v -> p.pageField = v);
        p.pageFieldInherited = votes.top("inherited").isPresent();
        votes.top("decl").ifPresent(v -> p.locatorDeclaration = v.equals("GETTERS")
                ? StyleProfile.LocatorDeclaration.GETTERS : StyleProfile.LocatorDeclaration.FIELDS_IN_CONSTRUCTOR);
        votes.top("fluent").ifPresent(v -> p.fluentActions = Boolean.parseBoolean(v));
        votes.top("wait").ifPresent(v -> p.waitHelper = v);
        votes.top("annotation").ifPresent(v -> p.stepAnnotation = v);
        votes.top("annotationImport").ifPresent(v -> p.stepAnnotationImport = v);
        votes.top("test").ifPresent(v -> p.testFramework = v);
        votes.top("indent").ifPresent(v -> p.indent = Integer.parseInt(v));
        applySuffixVotes(p, votes);
        return p;
    }

    // ---------------------------------------------------------------- Python

    private static final Pattern PY_CLASS = Pattern.compile("^class\\s+(\\w+)\\s*(?:\\(([\\w.]+)\\))?\\s*:", Pattern.MULTILINE);
    private static final Pattern PY_ATTR_LOCATOR = Pattern.compile("self\\.(\\w+)\\s*=\\s*(?:self\\.)?(\\w+)\\.(?:get_by_\\w+|locator|frame_locator)\\(");
    private static final Pattern PY_PROPERTY = Pattern.compile("@property\\s+def\\s+(\\w+)\\(self\\)[^:]*:\\s+return\\s+self\\.(\\w+)\\.(?:get_by_\\w+|locator)");
    private static final Pattern PY_WAIT = Pattern.compile("self\\.(wait_\\w+)\\(self\\.\\w+\\)");

    static StyleProfile fromPython(List<String> sources) {
        StyleProfile p = StyleProfile.defaults(TargetLanguage.PYTHON);
        Votes votes = new Votes();
        for (String src : sources) {
            Matcher cm = PY_CLASS.matcher(src);
            while (cm.find()) {
                classVotes(votes, snakeOrPascal(cm.group(1)));
                if (cm.group(2) != null && !cm.group(2).equals("object")) {
                    votes.add("base", cm.group(2));
                    for (String line : src.split("\n")) {
                        if (line.matches("^\\s*from\\s+\\S+\\s+import\\s+.*\\b" + Pattern.quote(cm.group(2)) + "\\b.*")) votes.add("baseImport", line.trim());
                    }
                }
            }
            Matcher am = PY_ATTR_LOCATOR.matcher(src);
            while (am.find()) {
                votes.add("decl", "FIELDS");
                votes.add("pageField", am.group(2));
                String[] m = SuffixRules.match(am.group(1));
                if (m != null) votes.add("sfx:" + m[0], m[1]);
            }
            Matcher pm = PY_PROPERTY.matcher(src);
            while (pm.find()) {
                votes.add("decl", "GETTERS");
                votes.add("pageField", pm.group(2));
                String[] m = SuffixRules.match(pm.group(1));
                if (m != null) votes.add("sfx:" + m[0], m[1]);
            }
            if (src.contains("async def")) votes.add("async", "true");
            if (src.matches("(?s).*return\\s+self\\s*\\n.*")) votes.add("fluent", "true");
            Matcher wm = PY_WAIT.matcher(src);
            while (wm.find()) votes.add("wait", wm.group(1));
            if (src.contains("super().__init__(")) votes.add("inherited", "true");
            votes.add("indent", String.valueOf(detectIndent(src)));
        }
        votes.top("base").ifPresent(v -> p.baseClass = v);
        votes.top("baseImport").ifPresent(v -> p.baseClassImport = v);
        votes.top("pageField").ifPresent(v -> p.pageField = v);
        votes.top("suffix").ifPresent(v -> p.classSuffix = v);
        votes.top("decl").ifPresent(v -> p.locatorDeclaration = v.equals("GETTERS")
                ? StyleProfile.LocatorDeclaration.GETTERS : StyleProfile.LocatorDeclaration.FIELDS_IN_CONSTRUCTOR);
        p.pythonAsync = votes.top("async").isPresent();
        p.fluentActions = votes.top("fluent").isPresent();
        p.pageFieldInherited = votes.top("inherited").isPresent();
        votes.top("wait").ifPresent(v -> p.waitHelper = v);
        votes.top("indent").ifPresent(v -> p.indent = Integer.parseInt(v));
        applySuffixVotes(p, votes);
        return p;
    }

    // ---------------------------------------------------------------- JavaScript and TypeScript

    private static final Pattern JS_CLASS = Pattern.compile("class\\s+(\\w+)(?:\\s+extends\\s+(\\w+))?");
    private static final Pattern JS_FIELD = Pattern.compile("this\\.(\\w+)\\s*=\\s*(?:this\\.)?(\\w+)\\.(?:getBy\\w+|locator|frameLocator)\\(");
    private static final Pattern JS_GETTER = Pattern.compile("get\\s+(\\w+)\\s*\\(\\s*\\)\\s*(?::\\s*Locator\\s*)?\\{\\s*return\\s+this\\.(\\w+)\\.(?:getBy\\w+|locator)");
    private static final Pattern JS_WAIT = Pattern.compile("this\\.(wait\\w+)\\(this\\.\\w+\\)");

    static StyleProfile fromScript(TargetLanguage lang, List<String> sources) {
        StyleProfile p = StyleProfile.defaults(lang);
        Votes votes = new Votes();
        for (String src : sources) {
            Matcher cm = JS_CLASS.matcher(src);
            while (cm.find()) {
                classVotes(votes, cm.group(1));
                if (cm.group(2) != null) {
                    votes.add("base", cm.group(2));
                    for (String line : src.split("\n")) {
                        String t = line.trim();
                        if ((t.startsWith("import") || t.contains("require(")) && t.matches(".*\\b" + Pattern.quote(cm.group(2)) + "\\b.*")) votes.add("baseImport", t);
                    }
                }
            }
            Matcher fm = JS_FIELD.matcher(src);
            while (fm.find()) {
                votes.add("decl", "FIELDS");
                votes.add("pageField", fm.group(2));
                String[] m = SuffixRules.match(fm.group(1));
                if (m != null) votes.add("sfx:" + m[0], m[1]);
            }
            Matcher gm = JS_GETTER.matcher(src);
            while (gm.find()) {
                votes.add("decl", "GETTERS");
                votes.add("pageField", gm.group(2));
                String[] m = SuffixRules.match(gm.group(1));
                if (m != null) votes.add("sfx:" + m[0], m[1]);
            }
            if (src.contains("return this;")) votes.add("fluent", "true");
            if (src.contains("require(")) votes.add("modules", "cjs");
            else if (src.contains("import ")) votes.add("modules", "esm");
            long single = src.chars().filter(c -> c == '\'').count();
            long dbl = src.chars().filter(c -> c == '"').count();
            votes.add("quotes", single >= dbl ? "single" : "double");
            Matcher wm = JS_WAIT.matcher(src);
            while (wm.find()) votes.add("wait", wm.group(1));
            if (src.contains("super(")) votes.add("inherited", "true");
            votes.add("indent", String.valueOf(detectIndent(src)));
        }
        votes.top("base").ifPresent(v -> p.baseClass = v);
        votes.top("baseImport").ifPresent(v -> p.baseClassImport = v);
        votes.top("pageField").ifPresent(v -> p.pageField = v);
        votes.top("suffix").ifPresent(v -> p.classSuffix = v);
        votes.top("decl").ifPresent(v -> p.locatorDeclaration = v.equals("GETTERS")
                ? StyleProfile.LocatorDeclaration.GETTERS : StyleProfile.LocatorDeclaration.FIELDS_IN_CONSTRUCTOR);
        p.fluentActions = votes.top("fluent").isPresent();
        p.pageFieldInherited = votes.top("inherited").isPresent();
        votes.top("modules").ifPresent(v -> p.jsModules = v);
        votes.top("quotes").ifPresent(v -> p.singleQuotes = v.equals("single"));
        votes.top("wait").ifPresent(v -> p.waitHelper = v);
        votes.top("indent").ifPresent(v -> p.indent = Integer.parseInt(v));
        applySuffixVotes(p, votes);
        return p;
    }

    // ---------------------------------------------------------------- helpers

    private static void classVotes(Votes votes, String name) {
        for (String suffix : List.of("PageObject", "Page", "Screen", "PO", "View", "Component")) {
            if (name.endsWith(suffix) && name.length() > suffix.length()) {
                votes.add("suffix", suffix);
                return;
            }
        }
    }

    private static String snakeOrPascal(String s) {
        return s.contains("_") ? SuffixRules.snakeToPascal(s) : s;
    }

    private static void applySuffixVotes(StyleProfile p, Votes votes) {
        for (String kind : StyleProfile.defaultSuffixes().keySet()) {
            votes.top("sfx:" + kind).ifPresent(v -> p.fieldSuffixes.put(kind, v));
        }
        // Samples that write Btn usually shorten other suffixes too, but we only change what we saw.
    }

    static int detectIndent(String src) {
        for (String line : src.split("\n")) {
            if (line.startsWith("\t")) return 1;
            int n = 0;
            while (n < line.length() && line.charAt(n) == ' ') n++;
            if (n > 0 && n < line.length()) return n == 2 || n == 4 ? n : 4;
        }
        return 4;
    }

    /** Counts observations and picks the most common value per key. */
    static final class Votes {
        private final Map<String, Map<String, Integer>> counts = new HashMap<>();

        void add(String key, String value) {
            add(key, value, 1);
        }

        void add(String key, String value, int weight) {
            counts.computeIfAbsent(key, k -> new HashMap<>()).merge(value, weight, Integer::sum);
        }

        Optional<String> top(String key) {
            Map<String, Integer> m = counts.get(key);
            if (m == null || m.isEmpty()) return Optional.empty();
            return m.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey);
        }
    }
}

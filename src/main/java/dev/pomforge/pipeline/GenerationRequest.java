package dev.pomforge.pipeline;

import dev.pomforge.ai.AiProvider;
import dev.pomforge.ai.OfflineProvider;
import dev.pomforge.model.Strategy;
import dev.pomforge.model.TargetLanguage;
import dev.pomforge.style.StyleProfile;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Inputs for one generation run. */
public class GenerationRequest {
    public String url;
    /** Saved HTML for fallback mode. */
    public String savedHtml;
    public Path storageState;
    /** Sample page objects. Optional: without them the language defaults apply. */
    public List<Path> samples = new ArrayList<>();
    /** Style profile to use instead of learning one from samples. */
    public StyleProfile style;
    public TargetLanguage language = TargetLanguage.JAVA;
    /** Existing test project, used for duplicate checks and to find the base class. */
    public Path projectRoot;
    public AiProvider provider = new OfflineProvider();
    public boolean captureStates = true;
    public int reloads = 2;
    public int maxElements = 80;
    public int reviewThreshold = 70;
    public String testIdAttribute = "data-testid";
    public List<Strategy> priority = List.of(Strategy.values());
    public boolean headless = true;
    /** Class name chosen by the user. Empty means derive it from the page. */
    public String className = "";
}

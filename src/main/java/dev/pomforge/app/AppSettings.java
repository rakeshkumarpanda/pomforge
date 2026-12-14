package dev.pomforge.app;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Preferences saved between runs. API keys and login state are never written here.
 * Everything POMForge keeps lives in one folder the user can clear from the File menu.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class AppSettings {
    public String provider = "offline";
    public String claudeModel = "claude-opus-5-5";
    public String localBaseUrl = "http://localhost:11434/v1";
    public String localModel = "llama3.2-vision";
    public boolean localSendImage = true;
    public String language = "JAVA";
    public String outputDir = "";
    public String projectDir = "";
    public int reloads = 2;
    public int threshold = 70;
    public boolean captureStates = true;
    public boolean gitBranch = false;
    public String testIdAttribute = "data-testid";

    private static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    public static Path dataDir() {
        String override = System.getenv("POMFORGE_HOME");
        return override != null && !override.isBlank() ? Path.of(override) : Path.of(System.getProperty("user.home"), ".pomforge");
    }

    public static AppSettings load() {
        Path f = dataDir().resolve("settings.json");
        try {
            if (Files.exists(f)) return JSON.readValue(f.toFile(), AppSettings.class);
        } catch (IOException ignored) {
            // corrupt settings fall back to defaults
        }
        return new AppSettings();
    }

    public void save() {
        try {
            Files.createDirectories(dataDir());
            JSON.writeValue(dataDir().resolve("settings.json").toFile(), this);
        } catch (IOException ignored) {
            // settings are a convenience
        }
    }

    @SuppressWarnings("unchecked")
    public static Map<String, String> loadCache() {
        Path f = dataDir().resolve("ai-cache.json");
        try {
            if (Files.exists(f)) return new HashMap<>(JSON.readValue(f.toFile(), Map.class));
        } catch (IOException ignored) {
            // start empty
        }
        return new HashMap<>();
    }

    public static void saveCache(Map<String, String> cache) {
        try {
            Files.createDirectories(dataDir());
            JSON.writeValue(dataDir().resolve("ai-cache.json").toFile(), cache);
        } catch (IOException ignored) {
            // cache is optional
        }
    }

    /** Deletes the settings and the AI cache. */
    public static void clearAll() throws IOException {
        Files.deleteIfExists(dataDir().resolve("settings.json"));
        Files.deleteIfExists(dataDir().resolve("ai-cache.json"));
    }
}

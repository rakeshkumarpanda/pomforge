package dev.pomforge.app;

import com.formdev.flatlaf.FlatLightLaf;
import dev.pomforge.cli.HeadlessRunner;

import javax.swing.UIManager;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Properties;

/** Entry point. Opens the desktop window. With --headless it runs the same pipeline without a window, for CI. */
public final class PomForgeApp {

    private PomForgeApp() {
    }

    public static String version() {
        try (InputStream in = PomForgeApp.class.getResourceAsStream("/dev/pomforge/version.properties")) {
            Properties p = new Properties();
            if (in != null) p.load(in);
            return p.getProperty("version", "dev");
        } catch (Exception e) {
            return "dev";
        }
    }

    public static void main(String[] args) {
        if (Arrays.asList(args).contains("--headless")) {
            System.exit(HeadlessRunner.run(args));
        }
        if (Arrays.asList(args).contains("--version")) {
            System.out.println("POMForge " + version());
            return;
        }
        System.setProperty("apple.laf.useScreenMenuBar", "true");
        System.setProperty("apple.awt.application.name", "POMForge");
        FlatLightLaf.setup();
        UIManager.put("Component.arc", 8);
        UIManager.put("Button.arc", 8);
        UIManager.put("TextComponent.arc", 6);
        MainWindow.show(version());
    }
}

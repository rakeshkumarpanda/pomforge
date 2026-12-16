package dev.pomforge.app;

import com.formdev.flatlaf.FlatLightLaf;
import dev.pomforge.model.TargetLanguage;
import dev.pomforge.pipeline.GenerationResult;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** Drives the real window: fills the form, runs a page, checks the review screen and saves the files. */
@Tag("ui")
class MainWindowUiTest {

    @Test
    void generateReviewAndSaveFromTheWindow() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "needs a display (use xvfb-run on Linux CI)");
        Path home = Files.createTempDirectory("pomforge-home");
        System.setProperty("user.home", home.toString());
        Path out = home.resolve("out");
        Path shots = Path.of("target/ui-screens");
        Files.createDirectories(shots);
        try (var server = new dev.pomforge.e2e.FixtureServerAccess()) {
            AtomicReference<MainWindow> win = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> {
                FlatLightLaf.setup();
                MainWindow w = new MainWindow("test");
                w.setVisible(true);
                win.set(w);
            });
            MainWindow w = win.get();
            SwingUtilities.invokeAndWait(() -> w.startRunForTest(server.url("login.html"), TargetLanguage.JAVA,
                    List.of(Path.of("src/test/resources/samples/java/LoginPage.java"), Path.of("src/test/resources/samples/java/HomePage.java")), out));
            GenerationResult r = null;
            for (int i = 0; i < 240 && r == null; i++) {
                Thread.sleep(500);
                AtomicReference<GenerationResult> ref = new AtomicReference<>();
                SwingUtilities.invokeAndWait(() -> ref.set(w.resultForTest()));
                r = ref.get();
            }
            assertNotNull(r, "run finished within two minutes");
            Thread.sleep(800);
            snap(w, shots.resolve("1-review.png"));
            SwingUtilities.invokeAndWait(() -> w.tabsForTest().setSelectedIndex(1));
            Thread.sleep(400);
            snap(w, shots.resolve("2-code.png"));
            SwingUtilities.invokeAndWait(() -> w.tabsForTest().setSelectedIndex(2));
            Thread.sleep(400);
            snap(w, shots.resolve("3-report.png"));
            assertTrue(r.files.containsKey("LoginPage.java"));
            assertTrue(r.files.get("LoginPage.java").contains("extends BasePage"));
            final GenerationResult done = r;
            SwingUtilities.invokeAndWait(() -> {
                try {
                    dev.pomforge.pipeline.OutputWriter.write(done, out, 70, false);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            assertTrue(Files.exists(out.resolve("LoginPage.java")));
            assertTrue(Files.exists(out.resolve("LoginPageSmokeTest.java")));
            SwingUtilities.invokeAndWait(w::dispose);
        }
    }

    private static void snap(MainWindow w, Path file) throws Exception {
        AtomicReference<BufferedImage> img = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            BufferedImage b = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB);
            w.paint(b.getGraphics());
            img.set(b);
        });
        ImageIO.write(img.get(), "png", file.toFile());
    }
}

package dev.pomforge.e2e;

import com.sun.net.httpserver.HttpServer;
import dev.pomforge.ai.OpenAiCompatibleProvider;
import dev.pomforge.model.TargetLanguage;
import dev.pomforge.pipeline.GenerationRequest;
import dev.pomforge.pipeline.GenerationResult;
import dev.pomforge.pipeline.OutputWriter;
import dev.pomforge.pipeline.Pipeline;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Captures exactly what POMForge sends to a model and checks that personal data, typed values and login
 * state never leave the machine, and never end up in generated files.
 */
@Tag("browser")
class SecurityTest {

    @Test
    void nothingSensitiveReachesTheModelOrTheOutput() throws Exception {
        List<String> requests = new ArrayList<>();
        HttpServer ai = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ai.createContext("/v1/chat/completions", ex -> {
            requests.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] b = "{\"choices\":[{\"message\":{\"content\":\"{\\\"pageName\\\":\\\"login\\\",\\\"elements\\\":[]}\"}}],\"usage\":{\"prompt_tokens\":1,\"completion_tokens\":1}}".getBytes();
            ex.sendResponseHeaders(200, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        ai.start();
        Path tmp = Files.createTempDirectory("pomforge-sec");
        // A login state with a session cookie and a token in local storage.
        Path state = tmp.resolve("state.json");
        Files.writeString(state, """
                {"cookies":[{"name":"session","value":"SECRET-COOKIE-7781","domain":"127.0.0.1","path":"/","expires":-1,"httpOnly":true,"secure":false,"sameSite":"Lax"}],
                 "origins":[]}""");
        try (FixtureServer pages = new FixtureServer(); Pipeline p = new Pipeline(s -> { }, new HashMap<>())) {
            GenerationRequest req = new GenerationRequest();
            req.url = pages.url("login.html");
            req.language = TargetLanguage.JAVA;
            req.storageState = state;
            req.provider = new OpenAiCompatibleProvider("http://127.0.0.1:" + ai.getAddress().getPort() + "/v1", "k", "test-model", true);
            GenerationResult res = p.run(req);
            assertEquals(1, requests.size(), "one model call per page");
            String body = requests.get(0);
            for (String secret : List.of("john.doe@example.com", "SECRET-COOKIE-7781", "<script", "autocomplete")) {
                assertFalse(body.contains(secret), "model request contains " + secret);
            }
            assertTrue(body.contains("[EMAIL]"), "masked placeholder is present instead");

            // Input fields are greyed out in the screenshot that is sent.
            Matcher m = Pattern.compile("data:image/jpeg;base64,([A-Za-z0-9+/=]+)").matcher(body);
            assertTrue(m.find(), "screenshot was sent");
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(m.group(1))));
            assertTrue(img.getWidth() <= 1024, "screenshot is shrunk before sending");
            var user = res.capture.elements.stream().filter(e -> "username".equals(e.attr("id"))).findFirst().orElseThrow();
            double scale = (double) img.getWidth() / Math.max(img.getWidth(), res.capture.pageWidth);
            int rgb = img.getRGB((int) ((user.x + user.width / 2) * scale), (int) ((user.y + user.height / 2) * scale));
            int r = (rgb >> 16) & 0xff, g = (rgb >> 8) & 0xff, b = rgb & 0xff;
            assertTrue(Math.abs(r - 200) < 20 && Math.abs(g - 200) < 20 && Math.abs(b - 200) < 20, "input area is masked grey, got " + r + "," + g + "," + b);

            // Generated files and the report hold no secrets either.
            List<Path> files = OutputWriter.write(res, tmp.resolve("out"), 70, false);
            for (Path f : files) {
                String text = Files.readString(f);
                assertFalse(text.contains("SECRET-COOKIE-7781"), f.toString());
                assertFalse(text.contains("john.doe@example.com"), f.toString());
                assertFalse(text.contains("state.json"), "login state path is not recorded: " + f);
            }
            // The storage state file is never copied or rewritten by POMForge.
            try (Stream<Path> s = Files.walk(tmp.resolve("out"))) {
                assertTrue(s.noneMatch(x -> x.getFileName().toString().contains("state")));
            }
        } finally {
            ai.stop(0);
        }
    }
}

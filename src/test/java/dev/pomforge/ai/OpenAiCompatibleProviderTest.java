package dev.pomforge.ai;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class OpenAiCompatibleProviderTest {

    @Test
    void sendsChatRequestAndReadsUsage() throws Exception {
        AtomicReference<String> body = new AtomicReference<>();
        AtomicReference<String> auth = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", ex -> {
            body.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            auth.set(ex.getRequestHeaders().getFirst("Authorization"));
            byte[] resp = "{\"choices\":[{\"message\":{\"content\":\"{}\"}}],\"usage\":{\"prompt_tokens\":12,\"completion_tokens\":3}}".getBytes();
            ex.sendResponseHeaders(200, resp.length);
            ex.getResponseBody().write(resp);
            ex.close();
        });
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
            var p = new OpenAiCompatibleProvider(base, "local-key", "llava", true);
            var r = p.complete(new AiProvider.Request("sys", "user text", new byte[]{1, 2, 3}, 100));
            assertEquals("{}", r.text());
            assertEquals(12, r.inputTokens());
            assertEquals(0.0, r.costUsd());
            assertTrue(body.get().contains("\"model\":\"llava\""));
            assertTrue(body.get().contains("data:image/jpeg;base64,AQID"));
            assertEquals("Bearer local-key", auth.get());
            assertFalse(p.describe().contains("local-key"), "the key must never appear in descriptions or logs");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void reportsServerErrorsWithoutTheBody() {
        var p = new OpenAiCompatibleProvider("http://127.0.0.1:1/v1", null, "m", false);
        AiProvider.AiException e = assertThrows(AiProvider.AiException.class, () -> p.complete(new AiProvider.Request("s", "u", null, 10)));
        assertTrue(e.getMessage().contains("Could not reach"));
    }
}

package dev.pomforge.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;

/**
 * Any server that speaks the OpenAI chat completions format, such as Ollama, LM Studio or vLLM.
 * This is the self-hosted option for teams that cannot send pages outside their network.
 */
public class OpenAiCompatibleProvider implements AiProvider {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final boolean sendImage;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    public OpenAiCompatibleProvider(String baseUrl, String apiKey, String model, boolean sendImage) {
        String b = baseUrl == null || baseUrl.isBlank() ? "http://localhost:11434/v1" : baseUrl.trim();
        this.baseUrl = b.endsWith("/") ? b.substring(0, b.length() - 1) : b;
        this.apiKey = apiKey;
        this.model = model;
        this.sendImage = sendImage;
    }

    @Override
    public String describe() {
        return "Local or OpenAI-compatible (" + model + " at " + baseUrl + ")";
    }

    @Override
    public boolean usesModel() {
        return true;
    }

    @Override
    public Result complete(Request r) throws AiException {
        ObjectNode body = JSON.createObjectNode();
        body.put("model", model);
        body.put("max_tokens", r.maxTokens());
        body.put("temperature", 0);
        ArrayNode messages = body.putArray("messages");
        messages.addObject().put("role", "system").put("content", r.system());
        ObjectNode user = messages.addObject();
        user.put("role", "user");
        if (sendImage && r.jpegImage() != null) {
            ArrayNode parts = user.putArray("content");
            parts.addObject().put("type", "text").put("text", r.user());
            parts.addObject().put("type", "image_url").putObject("image_url")
                    .put("url", "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(r.jpegImage()));
        } else {
            user.put("content", r.user());
        }
        try {
            HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions"))
                    .timeout(Duration.ofMinutes(5))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
            if (apiKey != null && !apiKey.isBlank()) req.header("Authorization", "Bearer " + apiKey.trim());
            HttpResponse<String> resp = http.send(req.build(), HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() / 100 != 2) {
                throw new AiException("Model server returned HTTP " + resp.statusCode());
            }
            JsonNode root = JSON.readTree(resp.body());
            String text = root.path("choices").path(0).path("message").path("content").asText("");
            long in = root.path("usage").path("prompt_tokens").asLong(0);
            long out = root.path("usage").path("completion_tokens").asLong(0);
            return new Result(text, in, out, model, Pricing.cost(model, in, out));
        } catch (AiException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiException("Interrupted", e);
        } catch (Exception e) {
            throw new AiException("Could not reach the model server at " + baseUrl + ": " + e.getMessage(), e);
        }
    }
}

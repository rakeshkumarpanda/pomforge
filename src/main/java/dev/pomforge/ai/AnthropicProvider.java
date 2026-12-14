package dev.pomforge.ai;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaBase64ImageSource;
import com.anthropic.models.beta.messages.BetaContentBlockParam;
import com.anthropic.models.beta.messages.BetaImageBlockParam;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.BetaTextBlockParam;
import com.anthropic.models.beta.messages.MessageCreateParams;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** Claude through the official Anthropic Java SDK. The API key is held in memory only. */
public class AnthropicProvider implements AiProvider {
    public static final String DEFAULT_MODEL = "claude-opus-5-5";

    private final AnthropicClient client;
    private final String model;

    public AnthropicProvider(String apiKey, String model) {
        AnthropicOkHttpClient.Builder b = AnthropicOkHttpClient.builder().timeout(Duration.ofMinutes(3)).maxRetries(2);
        if (apiKey != null && !apiKey.isBlank()) b.apiKey(apiKey.trim());
        else b.fromEnv();
        this.client = b.build();
        this.model = model == null || model.isBlank() ? DEFAULT_MODEL : model.trim();
    }

    @Override
    public String describe() {
        return "Claude (" + model + ")";
    }

    @Override
    public boolean usesModel() {
        return true;
    }

    @Override
    public Result complete(Request r) throws AiException {
        List<BetaContentBlockParam> content = new ArrayList<>();
        if (r.jpegImage() != null) {
            content.add(BetaContentBlockParam.ofImage(BetaImageBlockParam.builder()
                    .source(BetaBase64ImageSource.builder()
                            .mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG)
                            .data(Base64.getEncoder().encodeToString(r.jpegImage()))
                            .build())
                    .build()));
        }
        content.add(BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(r.user()).build()));
        MessageCreateParams.Builder params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(r.maxTokens())
                .system(r.system())
                .addUserMessageOfContentBlockParams(content);
        if (model.startsWith("claude-opus-5") || model.startsWith("claude-sonnet-5-5") || model.startsWith("claude-fable-5")) {
            // Retries a refused request on a fallback model chosen by the API.
            params.addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01).fallbacksDefault();
        }
        if (model.startsWith("claude-opus-5-5") || model.startsWith("claude-haiku-5-5")) {
            params.outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.MEDIUM).build());
        }
        try {
            BetaMessage msg = client.beta().messages().create(params.build());
            if (msg.stopReason().map(s -> s.equals(BetaStopReason.REFUSAL)).orElse(false)) {
                throw new AiException("The model declined this request. POMForge will name elements from their labels instead.");
            }
            StringBuilder text = new StringBuilder();
            msg.content().forEach(block -> block.text().ifPresent(t -> text.append(t.text())));
            long in = msg.usage().inputTokens();
            long out = msg.usage().outputTokens();
            return new Result(text.toString(), in, out, model, Pricing.cost(model, in, out));
        } catch (AnthropicServiceException e) {
            throw new AiException("Claude API error " + e.statusCode() + ". Check the API key and model name.", e);
        } catch (AnthropicException e) {
            throw new AiException("Could not reach the Claude API: " + e.getMessage(), e);
        }
    }
}

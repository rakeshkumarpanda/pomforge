package dev.pomforge.ai;

/**
 * The one interface every AI backend sits behind, so hosted and local models can be swapped without
 * touching the pipeline. Implementations must never log the request body or the API key.
 */
public interface AiProvider {

    /** Request sent to a model. The image is a masked JPEG screenshot or null. */
    record Request(String system, String user, byte[] jpegImage, int maxTokens) {
    }

    record Result(String text, long inputTokens, long outputTokens, String model, double costUsd) {
    }

    /** Human readable name such as "Claude (claude-opus-5-5)". */
    String describe();

    /** False for the offline provider, which never calls a model. */
    boolean usesModel();

    Result complete(Request request) throws AiException;

    class AiException extends Exception {
        public AiException(String message) {
            super(message);
        }

        public AiException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

package dev.pomforge.ai;

/** Runs the whole pipeline without any model. Names come from labels and accessible names. */
public class OfflineProvider implements AiProvider {
    @Override
    public String describe() {
        return "Offline (no AI, names from labels)";
    }

    @Override
    public boolean usesModel() {
        return false;
    }

    @Override
    public Result complete(Request request) throws AiException {
        throw new AiException("The offline provider does not call a model");
    }
}

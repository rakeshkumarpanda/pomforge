package dev.pomforge.ai;

import java.util.Map;

/** Price per million tokens, used for the cost report. Local models cost nothing. */
public final class Pricing {
    /** Input and output US dollars per million tokens. Anthropic list prices as of November 2026. */
    private static final Map<String, double[]> PRICES = Map.of(
            "claude-opus-5-5", new double[]{4.00, 20.00},
            "claude-sonnet-5-5", new double[]{2.00, 10.00},
            "claude-haiku-5-5", new double[]{0.10, 0.50},
            "claude-fable-5-2", new double[]{8.00, 40.00});

    private Pricing() {
    }

    public static double cost(String model, long in, long out) {
        double[] p = PRICES.get(model);
        if (p == null) return 0;
        return in / 1_000_000.0 * p[0] + out / 1_000_000.0 * p[1];
    }

    public static boolean known(String model) {
        return PRICES.containsKey(model);
    }
}

package com.devlearn.visual;

import java.util.*;
import java.util.stream.IntStream;

/** A hand-built, single-head teaching fixture. No learned weights or external calls. */
public final class TinyDecoder {
    public static final List<String> WORDS = List.of("cat", "code", "tea", "today");
    private final List<String> tokens;
    private final List<double[]> vectors;

    public TinyDecoder(String text) {
        if (text.isBlank()) throw new IllegalArgumentException("Enter a prompt");
        tokens = List.of(text.strip().split("\\s+"));
        if (tokens.size() > 8) throw new IllegalArgumentException("Use at most eight words");
        vectors = tokens.stream().map(TinyDecoder::embed).toList();
    }

    private static double[] embed(String token) {
        return switch (token.toLowerCase(Locale.ROOT)) {
            case "pet", "dog", "cat" -> new double[]{1, 0, 0};
            case "java", "write", "code" -> new double[]{0, 1, 0};
            case "drink", "cup", "tea" -> new double[]{0, 0, 1};
            default -> new double[]{0.2, 0.2, 0.2};
        };
    }

    public List<String> tokens() { return tokens; }
    public double[] vector(int i) { return vectors.get(i).clone(); }

    public double[] attention(int row) {
        var scores = new double[row + 1];
        for (int i = 0; i <= row; i++) {
            for (int j = 0; j < 3; j++) scores[i] += vectors.get(row)[j] * vectors.get(i)[j];
            scores[i] /= Math.sqrt(3);
        }
        return Arrays.copyOf(distribution(scores, 1, scores.length, 1), tokens.size());
    }

    public double[] logits() {
        var weights = attention(tokens.size() - 1);
        var scores = new double[]{0, 0, 0, 0.5};
        for (int i = 0; i < weights.length; i++) {
            for (int j = 0; j < 3; j++) scores[j] += 4 * weights[i] * vectors.get(i)[j];
        }
        return scores;
    }

    /** Stable descending order breaks ties by vocabulary position. Renormalize after each cut. */
    public static double[] distribution(double[] logits, double temperature, int topK, double topP) {
        if (logits == null || topK < 1 || topK > logits.length || !(topP > 0 && topP <= 1)
                || temperature < 0 || !Double.isFinite(temperature)
                || Arrays.stream(logits).anyMatch(v -> !Double.isFinite(v))) {
            throw new IllegalArgumentException("Invalid sampling parameters");
        }
        var order = IntStream.range(0, logits.length).boxed()
                .sorted(Comparator.<Integer>comparingDouble(i -> logits[i]).reversed()).toList();
        var result = new double[logits.length];
        int best = order.getFirst();
        if (temperature == 0) {
            result[best] = 1;
            return result;
        }
        double mass = 0;
        for (int rank = 0; rank < topK; rank++) {
            int i = order.get(rank);
            result[i] = Math.exp((logits[i] - logits[best]) / temperature);
            mass += result[i];
        }
        // Scaling a decimal cutoff into unnormalized mass can round one ULP above the prefix.
        double cutoff = Math.nextDown(mass * topP);
        double kept = 0;
        for (int rank = 0; rank < topK; rank++) {
            int i = order.get(rank);
            if (rank > 0 && topP < 1 && kept >= cutoff) result[i] = 0;
            else kept += result[i];
        }
        for (int i = 0; i < result.length; i++) result[i] /= kept;
        return result;
    }
}

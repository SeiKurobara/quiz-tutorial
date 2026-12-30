package com.devlearn.visual;

/** Illustrative calculations, never measured inference results. */
public enum TransformerTrace implements TraceScenario {
    HEADS("llm-heads", "Attention heads", new Control("Head 1 · A quarters", 0, 4, 3),
            new Control("Head 2 · A quarters", 0, 4, 1)),
    POSITION("llm-position", "Add position offsets", new Control("Token x", 0, 8, 2), new Control("Position", 0, 5, 0)),
    ROPE("llm-rope", "Rotary positions", new Control("Starting x", 1, 5, 2), new Control("Quarter turns", 0, 4, 0)),
    FFN("llm-ffn", "Feed-forward", new Control("Weight", 1, 4, 2), new Control("Input x", 0, 6, 1)),
    RESIDUAL("llm-residual", "Residual addition", new Control("Skip input", 1, 9, 5), new Control("Update", -4, 4, -2)),
    NORM("llm-norm", "Layer normalization", new Control("Mean", 1, 8, 4), new Control("Spread", 1, 5, 2)),
    BLOCK("llm-block", "Decoder block", new Control("Skip input", 1, 9, 5), new Control("Stage", 0, 2, 0)),
    CACHE("llm-cache", "KV cache", new Control("Prompt tokens", 1, 32, 4), new Control("Decode steps", 0, 16, 0)),
    PREFILL("llm-prefill", "Prefill and decoding", CACHE.input, CACHE.step),
    GENERATE("llm-autoregressive", "Greedy feedback", new Control("Prompt tokens", 1, 8, 3),
            new Control("Appended tokens", 0, 4, 0));

    public final String lessonId;
    private final String title;
    private final Control input, step;

    TransformerTrace(String id, String title, Control input, Control step) {
        this.lessonId = id;
        this.title = title;
        this.input = input;
        this.step = step;
    }

    public String title() { return title; }
    public Control input() { return input; }
    public Control step() { return step; }

    @Override public Frame frame(int a, int b) {
        if (a < input.min() || a > input.max() || b < step.min() || b > step.max())
            throw new IllegalArgumentException("Outside trace bounds");
        return switch (this) {
            case HEADS -> {
                var h = mix(a, b);
                yield new Frame(new Metric("Head 1", h.first), new Metric("Head 2", h.second),
                        "Both heads mix A = 8 and B = 4. Set A’s share in quarters; B gets the rest. Join the results as ("
                                + h.first + ", " + h.second + "). The sum is a separate exercise.",
                        "For q quarters: (q × 8 + (4 − q) × 4) / 4. Identity output projection.",
                        "Sum of both outputs?", h.first + h.second, "Add the two values on the bars.");
            }
            case POSITION -> new Frame(new Metric("Original x", a), new Metric("Shifted x", a + b),
                    "Move a token along a toy table where the x offset equals its position. The token ID stays fixed.",
                    "x at position p = x + p. This table is illustrative, not sinusoidal.",
                    "Shifted x one position later?", a+b+1, "Add one to the shifted value.");
            case ROPE -> {
                int x = a, y = 0;
                for (int i = 0; i < b; i++) {
                    int next = -y;
                    y = x;
                    x = next;
                }
                yield new Frame(new Metric("Rotated x", x), new Metric("Rotated y", y),
                        "Start at (" + a + ", 0). Each step rotates the pair 90° counterclockwise. Its length stays fixed.",
                        "(x, y) → (-y, x). This teaching rate is one quarter turn per position.",
                        "Next x after one more turn?", -y, "Negate the current y coordinate.");
            }
            case FFN -> {
                int z = a*b-3;
                yield new Frame(new Metric("Before ReLU", z), new Metric("After ReLU", Math.max(0,z)),
                        "Multiply x by the weight, subtract 3 and clip negative values to zero. The final layer adds 1.",
                        "Output = max(0, weight × x − 3) + 1.",
                        "Output after adding the bias?", Math.max(0,z)+1, "Add 1 after clipping.");
            }
            case RESIDUAL -> new Frame(new Metric("Skip", a), new Metric("Update", b),
                    "The branch can raise or lower the original value. Apply its update only once.",
                    "output = skip + update", "Residual sum?", a+b, "Include the sign of the update.");
            case NORM -> new Frame(new Metric("Feature 1", a-b), new Metric("Feature 2", a+b),
                    "These features sit equally far from the mean. With unit scale, zero shift and epsilon ignored, they normalize to (-1, 1).",
                    "Variance = ((−spread)² + spread²) / 2. Divide centered values by its square root.",
                    "Population variance?", b*b, "Square the distance from the mean.");
            case BLOCK -> {
                int current = a + (b == 0 ? 0 : b == 1 ? 3 : 1);
                yield new Frame(new Metric("Input", a), new Metric("Current", current),
                        switch (b) {
                            case 0 -> "Start with the skip input. Step to add the attention update.";
                            case 1 -> "Attention added 3. Step to apply the feed-forward update.";
                            default -> "Feed-forward added −2. The block is complete.";
                        }, "Given branch outputs after pre-normalization, the block returns input + 3 − 2.",
                        "Final block output (+3 then −2)?", a+1, "Start with the original input and add both updates.");
            }
            case CACHE, PREFILL -> {
                var t = cache(a,b);
                yield new Frame(new Metric("With cache", t.cachedWork), new Metric("Recompute prefix", t.fullWork),
                        "Compare projected positions, not seconds. Prefill processes the prompt. Each step feeds back one token. "
                                + t.positions + " positions stored at 16 bytes each. Previous keys still participate in attention.",
                        "Full projection count = (steps + 1) × prompt + steps × (steps + 1) / 2. Each position: 2 vectors × 4 coordinates × 2 bytes.",
                        this == CACHE ? "Cache bytes now?" : "Positions saved?",
                        this == CACHE ? t.bytes : t.fullWork - t.cachedWork,
                        this == CACHE ? "Multiply stored positions by 16." : "Subtract cached work from full work.");
            }
            case GENERATE -> {
                String[] words = {"blue","sky","over","water"};
                int[] scores = {70,80,60,90};
                String prefix = String.join(" ", java.util.Arrays.copyOf(words,b));
                int score = scores[Math.min(b,3)];
                yield new Frame(new Metric(b == 4 ? "Last winner %" : words[b] + " %", score),
                        new Metric("Alternative %", 100-score),
                        "Toy prefix: [prompt] " + prefix + (b == 4 ? ". Stop at four appended tokens."
                                : ". Step appends the higher-scoring token and changes the next pair of scores."),
                        "Illustrative two-choice scores. Prefix length = prompt tokens + appended tokens.",
                        "Current prefix length?", a+b, "Include all prompt tokens.");
            }
        };
    }

    public record Heads(int first, int second) {}

    public static Heads mix(int firstQuarters, int secondQuarters) {
        return new Heads(head(firstQuarters), head(secondQuarters));
    }

    private static int head(int quarters) {
        if (quarters < 0 || quarters > 4) throw new IllegalArgumentException("Use 0 to 4 quarters");
        // Both heads see scalar values A=8 and B=4. Only their weights differ.
        return (quarters * 8 + (4 - quarters) * 4) / 4;
    }

    public record Cache(int positions, int cachedWork, int fullWork, int bytes) {}

    /** Counts projected positions, including prefill, for one layer and one sequence. */
    public static Cache cache(int prompt, int steps) {
        if (prompt < 1 || prompt > 32 || steps < 0 || steps > 16)
            throw new IllegalArgumentException("Use 1–32 prompt tokens and 0–16 decode steps");
        int positions = prompt + steps;
        int full = (steps + 1) * prompt + steps * (steps + 1) / 2;
        // One KV head, four coordinates per vector, two bytes per coordinate.
        return new Cache(positions, positions, full, positions * 2 * 4 * 2);
    }
}

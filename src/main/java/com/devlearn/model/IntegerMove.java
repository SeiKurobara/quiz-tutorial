package com.devlearn.model;

/** Both controls span -6..6 so every endpoint fits the line. */
public record IntegerMove(int start, int change) {
    public IntegerMove {
        if (start < -6 || start > 6 || change < -6 || change > 6)
            throw new IllegalArgumentException("Start and change must be within -6..6");
    }

    public IntegerPoint end() {
        return new IntegerPoint((start + change));
    }

    public int steps() {
        return Math.max(change, (0 - change));
    }
}

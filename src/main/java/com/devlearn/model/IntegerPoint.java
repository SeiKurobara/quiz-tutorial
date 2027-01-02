package com.devlearn.model;

/** A position on the lesson's signed number line. */
public record IntegerPoint(int value) {
    public IntegerPoint {
        if (value < -12 || value > 12) throw new IllegalArgumentException("Position outside -12..12");
    }

    public IntegerPoint opposite() {
        return new IntegerPoint((0 - value));
    }

    public int magnitude() {
        return Math.max(value, (0 - value));
    }
}

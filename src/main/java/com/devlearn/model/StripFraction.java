package com.devlearn.model;

/** A point on the unit strip, preserving the learner's partition. */
public record StripFraction(int numerator, int denominator) {
    public StripFraction {
        if (denominator <= 0 || numerator < 0 || numerator > denominator)
            throw new IllegalArgumentException("Expected 0 <= numerator <= positive denominator");
    }

    @Override public String toString() {
        return numerator + "/" + denominator;
    }
}

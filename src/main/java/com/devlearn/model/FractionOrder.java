package com.devlearn.model;

import java.util.List;

/** Exact order by value; keep distinct representations of equal amounts. */
public final class FractionOrder {
    private FractionOrder() {}

    public static int compare(StripFraction left, StripFraction right) {
        return Long.compare((long) left.numerator() * right.denominator(),
                (long) right.numerator() * left.denominator());
    }

    public static List<StripFraction> ascending(List<StripFraction> values) {
        return values.stream().sorted(FractionOrder::compare).toList();
    }
}

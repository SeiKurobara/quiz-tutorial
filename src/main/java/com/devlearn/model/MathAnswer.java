package com.devlearn.model;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.regex.Pattern;

/** Bounded numeric literals only. Compare ratios exactly, without division or expression evaluation. */
public final class MathAnswer {
    private static final Pattern NUMBER = Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)%?");
    private static final Pattern FRACTION = Pattern.compile("([+-]?[0-9]+)\\h*/\\h*([0-9]+)");
    public static final String FORMAT = "Enter a number, fraction (7/10), decimal (0.7) or percent (70%).";

    private MathAnswer() {}

    private record Ratio(BigDecimal top, BigDecimal bottom) {
        boolean same(Ratio other) {
            return top.multiply(other.bottom).compareTo(other.top.multiply(bottom)) == 0;
        }
    }

    private static Optional<Ratio> parse(String text) {
        if (text.length() > 64) return Optional.empty();
        String value = text.strip();
        var fraction = FRACTION.matcher(value);
        if (fraction.matches()) {
            var denominator = new BigDecimal(fraction.group(2));
            if (denominator.signum() == 0) return Optional.empty();
            return Optional.of(new Ratio(new BigDecimal(fraction.group(1)), denominator));
        }
        if (!NUMBER.matcher(value).matches()) return Optional.empty();
        boolean percent = value.endsWith("%");
        return Optional.of(new Ratio(new BigDecimal(percent ? value.substring(0, value.length() - 1) : value),
                percent ? BigDecimal.valueOf(100) : BigDecimal.ONE));
    }

    public static boolean matches(String key, String input) {
        return parse(key).flatMap(expected -> parse(input).map(expected::same)).orElse(false);
    }

    public static String feedback(String key, String input, String hint) {
        if (input.length() > 64) return "Use at most 64 characters.";
        var entered = parse(input);
        if (entered.isEmpty()) {
            if (FRACTION.matcher(input.strip()).matches()) return "A fraction cannot have zero as its denominator.";
            return FORMAT + " Give the value, not a calculation.";
        }
        var value = entered.get();
        var target = parse(key).orElseThrow();
        if (key.endsWith("%") && !input.strip().endsWith("%")
                && target.same(new Ratio(value.top, value.bottom.movePointRight(2))))
            return "Did you mean a percentage? Include the % sign to express hundredths.";
        if (key.contains("/") && target.same(new Ratio(value.bottom, value.top)))
            return "Check the order: your fraction is upside down. Which quantity should be on top?";
        if (target.same(new Ratio(value.top.movePointRight(1), value.bottom))
                || target.same(new Ratio(value.top, value.bottom.movePointRight(1))))
            return "Your value differs by a factor of ten. Check the place of each digit.";
        return hint;
    }
}

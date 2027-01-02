package com.devlearn.ui;

import com.devlearn.model.*;
import javax.swing.*;
import java.util.*;

/** Independent behavioral probes. Hidden partitions are invoked only after patch selection. */
public final class RepairProbe {
    private final Set<String> failures = new TreeSet<>();
    private final boolean hidden;

    private RepairProbe(boolean hidden) { this.hidden = hidden; }

    private void check(String group, boolean condition) {
        if (!condition) failures.add(group);
    }

    private void rejects(String group, boolean invalid, Runnable construct) {
        try {
            construct.run();
            check(group, !invalid);
        } catch (IllegalArgumentException ignored) {
            check(group, invalid);
        }
    }

    private void bounds() {
        for (int n : hidden ? new int[]{Integer.MIN_VALUE, -14, -8, -2, 2, 8, 14, Integer.MAX_VALUE}
                            : new int[]{-13, -12, -7, -6, 0, 6, 7, 12, 13}) {
            rejects("pointBounds", Math.abs((long) n) > 12, () -> new IntegerPoint(n));
            boolean outside = Math.abs((long) n) > 6;
            rejects("moveBounds", outside, () -> new IntegerMove(n, 0));
            rejects("moveBounds", outside, () -> new IntegerMove(0, n));
            rejects("fractionBounds", n < 1, () -> new StripFraction(0, n));
            rejects("fractionBounds", n < 0 || n > 6, () -> new StripFraction(n, 6));
        }
    }

    private static int walk(int x, int y) {
        int position = x;
        for (int i = 0; i < Math.abs(y); i++) position += Integer.signum(y);
        return position;
    }

    private static boolean sample(int n) {
        return n == 0 || Math.abs(n) == 6 || n == -1 || n == 3;
    }

    private void signed() {
        for (int n = -12; n <= 12; n++) {
            if (sample(n) == hidden) continue;
            var point = new IntegerPoint(n);
            check("opposite", point.opposite().value() + n == 0);
            check("magnitude", point.magnitude() == Math.abs(n));
        }
        for (int x = -6; x <= 6; x++) for (int y = -6; y <= 6; y++) {
            if ((sample(x) && sample(y)) == hidden) continue;
            var move = new IntegerMove(x, y);
            check("end", move.end().value() == walk(x, y));
            check("steps", move.steps() == Math.abs(y));
        }
    }

    private void fractions() {
        var points = new ArrayList<StripFraction>();
        for (int d = 1; d <= 12; d++) for (int n = 0; n <= d; n++)
            points.add(new StripFraction(n, d));
        for (var a : points) for (var b : points) {
            if ((a.denominator() <= 4 && b.denominator() <= 4) == hidden) continue;
            int left = (27720 / a.denominator()) * a.numerator();
            int right = (27720 / b.denominator()) * b.numerator();
            check("compare", Integer.signum(FractionOrder.compare(a, b)) == Integer.compare(left, right));
        }
        int m = hidden ? Integer.MAX_VALUE : 50000;
        check("compare", FractionOrder.compare(new StripFraction(m, m), new StripFraction(1, m)) > 0);
        check("compare", FractionOrder.compare(new StripFraction(1, m), new StripFraction(m, m)) < 0);
        var original = List.of(new StripFraction(1, 2), new StripFraction(0, m), new StripFraction(2, 4));
        var sorted = FractionOrder.ascending(original);
        check("ascending", sorted.equals(List.of(original.get(1), original.get(0), original.get(2))));
        try {
            sorted.add(original.getFirst());
            failures.add("ascending");
        } catch (UnsupportedOperationException expected) { }
    }

    private static <T> T named(IntegerLine line, String name, Class<T> type) {
        return Arrays.stream(line.getComponents()).filter(c -> name.equals(c.getName()))
                .map(type::cast).findFirst().orElseThrow();
    }

    private void integration() {
        for (boolean addition : List.of(false, true)) {
            var line = new IntegerLine(16, addition);
            var start = named(line, "math.start", JSlider.class);
            var change = addition ? named(line, "math.change", JSlider.class) : null;
            var text = named(line, "math.signed", JTextArea.class);
            for (int x = -6; x <= 6; x++) for (int y = -6; y <= 6; y++) {
                if (!addition && y != 0 || (sample(x) && sample(y)) == hidden) continue;
                start.setValue(x);
                if (!addition) {
                    check("reflection", text.getText().equals("Opposite: " + (-x) +
                            ". Distance from zero: " + Math.abs(x) + "."));
                    continue;
                }
                change.setValue(y);
                String travel = y == 0 ? "Stay in place." : "Move " + Math.abs(y) +
                        (Math.abs(y) == 1 ? " step " : " steps ") + (y < 0 ? "left." : "right.");
                check("motion", text.getText().equals(travel + " " + x + " + (" + y + ") = " + walk(x, y)));
            }
        }
    }

    private String probe() {
        bounds();
        // A faulty constructor can mask downstream faults. Retest all consumers after repair.
        if (failures.isEmpty()) {
            signed();
            fractions();
            if (failures.isEmpty()) integration();
        }
        return String.join(",", failures);
    }

    public static String run(boolean hidden) {
        if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("Expected EDT");
        try {
            return new RepairProbe(hidden).probe();
        } catch (RuntimeException ex) {
            return "exception:" + ex.getClass().getSimpleName();
        }
    }
}

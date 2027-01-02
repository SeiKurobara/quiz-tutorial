package com.devlearn.model;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.assertj.core.api.Assertions.*;

class FractionOrderTest {
    @Test void boundsAndEmpty() {
        assertThatIllegalArgumentException().isThrownBy(() -> new StripFraction(0, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new StripFraction(0, -1));
        assertThatIllegalArgumentException().isThrownBy(() -> new StripFraction(-1, 3));
        assertThatIllegalArgumentException().isThrownBy(() -> new StripFraction(4, 3));
        assertThat(FractionOrder.ascending(List.of())).isEmpty();
    }

    @Test void exactAtIntegerLimits() {
        int m = Integer.MAX_VALUE;
        var a = new StripFraction(m-1, m);
        var b = new StripFraction(m-2, m-1);
        assertThat(FractionOrder.compare(a, b)).isPositive();
        assertThat(FractionOrder.compare(new StripFraction(m, m), new StripFraction(1, 2))).isPositive();
    }

    @Test void stableImmutableSnapshotPreservesDifferentNames() {
        var half = new StripFraction(1, 2);
        var two = new StripFraction(2, 4);
        var zero = new StripFraction(0, 8);
        var input = new ArrayList<>(List.of(two, zero, half));
        var output = FractionOrder.ascending(input);
        assertThat(input).containsExactly(two, zero, half);
        input.clear();
        assertThat(output).containsExactly(zero, two, half);
        assertThat(two.toString()).isEqualTo("2/4");
        assertThatThrownBy(() -> output.add(zero)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test void everyPairOnTheStripAgreesWithAnIndependentCommonGrid() {
        var points = new ArrayList<StripFraction>();
        for (int d = 1; d <= 12; d++)
            for (int n = 0; n <= d; n++) points.add(new StripFraction(n, d));
        for (var a : points) for (var b : points) {
            int left = (27720 / a.denominator()) * a.numerator();
            int right = (27720 / b.denominator()) * b.numerator();
            assertThat(Integer.signum(FractionOrder.compare(a, b))).isEqualTo(Integer.compare(left, right));
        }
    }
}

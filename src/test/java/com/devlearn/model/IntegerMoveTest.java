package com.devlearn.model;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class IntegerMoveTest {
    @Test void movingAndReflectingCommute() {
        for (int start = -6; start <= 6; start++) {
            for (int change = -6; change <= 6; change++) {
                var move = new IntegerMove(start, change);
                var end = move.end();
                assertThat(end.value()).isEqualTo(start + change);
                assertThat(end.opposite()).isEqualTo(new IntegerMove(-start, -change).end());
                assertThat(end.magnitude()).isEqualTo(Math.abs(end.value()));
                assertThat(move.steps()).isEqualTo(Math.abs(change));
            }
        }
    }

    @Test void controlsAndEndpointsRejectOutOfRangeValues() {
        for (int outside : new int[]{Integer.MIN_VALUE, -7, 7, Integer.MAX_VALUE}) {
            assertThatIllegalArgumentException().isThrownBy(() -> new IntegerMove(outside, 0));
            assertThatIllegalArgumentException().isThrownBy(() -> new IntegerMove(0, outside));
        }
        assertThatIllegalArgumentException().isThrownBy(() -> new IntegerPoint(-13));
        assertThatIllegalArgumentException().isThrownBy(() -> new IntegerPoint(13));
    }
}

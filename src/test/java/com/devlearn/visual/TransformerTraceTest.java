package com.devlearn.visual;

import static com.devlearn.visual.TransformerTrace.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class TransformerTraceTest {
    @Test void cachedWorkCountsOnlyProcessedTokensAndFullWorkIncludesPrefill() {
        for (int prompt : new int[]{1,4,32}) {
            int full = 0;
            for (int s = 0; s <= 16; s++) {
                full += prompt + s;
                var t = cache(prompt,s);
                assertEquals(full,t.fullWork());
                assertEquals(prompt+s,t.cachedWork());
                assertEquals((prompt+s)*16,t.bytes());
                assertEquals(full-prompt-s,PREFILL.frame(prompt,s).answer());
            }
        }
        assertThrows(IllegalArgumentException.class, () -> cache(0,1));
        assertThrows(IllegalArgumentException.class, () -> cache(1,17));
    }

    @Test void changingOneHeadLeavesTheOtherUnchangedAndRotationPreservesLength() {
        for (int step = 0; step <= 4; step++) {
            var pair = mix(3,step);
            assertEquals(7,pair.first());
            assertEquals(4+step,pair.second());
            var f = ROPE.frame(3,step);
            assertEquals(3,Math.hypot(f.left().value(),f.right().value()));
        }
        assertEquals(-3,ROPE.frame(3,1).answer());
        assertThrows(IllegalArgumentException.class, () -> mix(5,1));
    }

    @Test void workedExamplesMatchTheTraceAndProject() {
        assertEquals(4,POSITION.frame(2,1).answer());
        assertEquals(1,FFN.frame(2,1).answer());
        assertEquals(4,FFN.frame(2,3).answer());
        assertEquals(3,RESIDUAL.frame(5,-2).answer());
        assertEquals(9,NORM.frame(5,3).answer());
        assertEquals(8,BLOCK.frame(5,1).right().value());
        assertEquals(6,BLOCK.frame(5,2).right().value());
        assertEquals(5,GENERATE.frame(3,2).answer());
        assertTrue(GENERATE.frame(3,2).explanation().contains("blue sky"));
        assertThrows(IllegalArgumentException.class, () -> GENERATE.frame(1,5));
    }
}

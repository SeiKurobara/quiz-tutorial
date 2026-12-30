package com.devlearn.visual;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.devlearn.visual.TinyDecoder.distribution;

class TinyDecoderTest {
    @Test void stableSoftmaxKeepsVocabularyOrderAndRenormalizesEachCut() {
        var logits = new double[]{1000, 1000 + Math.log(6), 1000 + Math.log(3)};
        assertArrayEquals(new double[]{.1,.6,.3}, distribution(logits, 1, 3, 1), 1e-12);
        assertArrayEquals(new double[]{0,1,0}, distribution(logits, 1, 2, .65), 1e-12);
        assertArrayEquals(new double[]{0,2./3,1./3}, distribution(logits, 1, 2, .7), 1e-12);
        assertArrayEquals(new double[]{0,1,0}, distribution(logits, 0, 3, 1));
        assertArrayEquals(new double[]{.5,.5,0}, distribution(new double[3], 1, 2, 1));
        assertArrayEquals(new double[]{.8,.2}, distribution(new double[]{Math.log(16),0}, 2, 2, 1), 1e-12);
        assertThrows(IllegalArgumentException.class, () -> distribution(logits, 1, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> distribution(logits, Double.NaN, 2, 1));
    }

    @Test void futureTokensHaveZeroWeightAndAppendingCannotChangeEarlierRows() {
        var shortPrompt = new TinyDecoder("pet dog");
        var longPrompt = new TinyDecoder("pet dog java");
        assertArrayEquals(new double[]{1,0,0}, longPrompt.attention(0));
        assertArrayEquals(new double[]{.5,.5,0}, longPrompt.attention(1));
        assertArrayEquals(shortPrompt.attention(1), Arrays.copyOf(longPrompt.attention(1), 2));
        assertEquals(1, Arrays.stream(longPrompt.attention(2)).sum(), 1e-12);
        assertArrayEquals(new double[]{4,0,0,.5}, shortPrompt.logits());
        assertThrows(IllegalArgumentException.class, () -> new TinyDecoder("  "));
        assertThrows(IllegalArgumentException.class, () -> new TinyDecoder("a b c d e f g h i"));
    }
}

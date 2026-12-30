package com.devlearn.visual;

import com.devlearn.curriculum.Curriculum;
import com.devlearn.repository.local.JsonCourseRepository;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DecoderCurriculumTest {
    private final Curriculum catalog = Curriculum.load(new JsonCourseRepository().load());

    DecoderCurriculumTest() throws IOException {}

    @Test void workedPredictionsAndChartAgreeWithTheInteractiveLab() {
        var examples = catalog.reference().get("llm-predict").examples();
        var prompts = List.of("my pet", "write java", "drink cup");
        for (String prompt : prompts) {
            var example = examples.stream().filter(row -> row.get(1).contains(prompt)).findFirst().orElseThrow();
            var probabilities = TinyDecoder.distribution(new TinyDecoder(prompt).logits(), 1, 4, 1);
            int winner = TinyDecoder.WORDS.indexOf(example.getFirst());
            assertTrue(winner >= 0, prompt);
            for (int i = 0; i < probabilities.length; i++) {
                if (i != winner) assertTrue(probabilities[winner] > probabilities[i], prompt);
                if (prompt.equals("write java"))
                    assertEquals(Math.round(1000 * probabilities[i]), DecoderQuestion.perThousand(i));
            }
            if (prompt.equals("write java")) assertEquals(List.of(example.getFirst()), DecoderQuestion.create().answers());
        }
    }

    @Test void samplingExercisesUseTheSmallestPrefixAndConserveProbability() {
        var topic = catalog.reference().get("llm-sampling");
        var logits = Arrays.stream(new double[]{.50, .30, .15, .05}).map(Math::log).toArray();
        for (double cutoff : new double[]{.75, .92}) {
            var lab = topic.labs().stream().filter(row -> row.getFirst().contains(Double.toString(cutoff).substring(1)))
                    .findFirst().orElseThrow();
            var result = TinyDecoder.distribution(logits, 1, 4, cutoff);
            assertEquals(Integer.parseInt(lab.get(1)), Arrays.stream(result).filter(p -> p > 0).count());
            assertEquals(1, Arrays.stream(result).sum(), 1e-12);
        }
        assertArrayEquals(new double[]{.625,.375,0,0}, TinyDecoder.distribution(logits, 1, 4, .8), 1e-12);
        assertTrue(TinyDecoder.distribution(logits, 1, 4, .800000000001)[2] > 0);
        assertArrayEquals(new double[]{1,0,0,0}, TinyDecoder.distribution(logits, 1, 4, Double.MIN_VALUE));
        assertArrayEquals(new double[]{1./3,1./3,1./3,0,0},
                TinyDecoder.distribution(new double[5], 1, 3, .9), 1e-12);
    }
}

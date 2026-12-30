package com.devlearn.visual;

import com.devlearn.model.Question;
import com.devlearn.model.QuestionType;
import java.util.List;
import java.util.Locale;

/** Use the same hand-weighted distribution as the completed visual lab. */
public final class DecoderQuestion {
    public static final String ID = "llm-predict-chart";
    private static final double[] VALUES = TinyDecoder.distribution(new TinyDecoder("write java").logits(), 1, 4, 1);

    private DecoderQuestion() {}

    public static Question create() {
        int best = 0;
        for (int i = 1; i < VALUES.length; i++) if (VALUES[i] > VALUES[best]) best = i;
        return new Question(ID, QuestionType.MULTIPLE_CHOICE,
                "The toy decoder is continuing ‘write java’. Which word is most likely on the next draw?",
                TinyDecoder.WORDS, List.of(TinyDecoder.WORDS.get(best)),
                "The longest bar has the greatest probability. A shorter bar can still win a random draw.");
    }

    public static int perThousand(int index) {
        return (int) Math.round(1000 * VALUES[index]);
    }

    public static String evidence() {
        var result = new StringBuilder("write java · Temperature 1, top K 4, top P 1");
        for (int i = 0; i < VALUES.length; i++) {
            result.append(String.format(Locale.ROOT, "\n%s: %.1f%%", TinyDecoder.WORDS.get(i), 100 * VALUES[i]));
        }
        return result.toString();
    }
}

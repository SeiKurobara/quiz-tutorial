import com.devlearn.mastery.Flashcards;
import com.devlearn.mastery.Mastery;
import com.devlearn.model.*;
import com.devlearn.practice.LinuxSandbox;
import com.devlearn.service.ProgressService;
import java.util.*;
import java.util.stream.IntStream;

/** Only synthetic state and committed DevLearn behavior. No candidate input. */
public final class AssistanceProbe {
    static void emit(String family, int variant, int x, int y) {
        System.out.println(family + variant + " " + x + " " + y);
    }
    static int question(int variant, List<String> items, int x) {
        QuestionType type = switch (variant) {
            case 0 -> QuestionType.MULTIPLE_CHOICE;
            case 1, 2 -> QuestionType.MULTIPLE_SELECT;
            case 3 -> QuestionType.FILL_IN_THE_BLANK;
            default -> QuestionType.COMMAND;
        };
        int options = switch (variant) {
            case 0, 2 -> x;
            case 1 -> 9;
            default -> 0;
        };
        int answers = switch (variant) {
            case 0 -> 1;
            case 2 -> 5;
            case 4 -> Math.max(0, x - 3);
            default -> x;
        };
        try {
            new Question("fixture", type, "Q", items.subList(0, options), items.subList(0, answers), "E");
            return 1;
        } catch (IllegalArgumentException invalid) {
            return 0;
        }
    }
    public static void main(String[] args) {
        var lesson = new Lesson("sample", "t", "o", "e", List.of(new Example("a", "b")),
                "m", "t", "p", "c", "a");
        var items = IntStream.range(0, 32).mapToObj(i -> "q"+i).toList();
        int[] masks = {1, 3, 5, 6, 7};
        int[] totals = {12, 18, 24, 28, 40};
        for (int i = 0; i < 5; i++) {
            var cards = new Flashcards(Collections.nCopies(32, lesson));
            var step = new Mastery.Step(lesson, false, List.of(), 0, false, false, true);
            for (int x = 0; x <= 511; x++) {
                var entry = new LinuxSandbox.Entry(false, x, i < 3 ? "student" : "teacher", "");
                emit("mode", i, x, entry.allows(masks[i]) ? 1 : 0);
                if (x <= 16) emit("key", i, x, question(i, items, x));
                if (x <= 32) {
                    if (x > 0) {
                        cards.reveal();
                        cards.grade((x + i) % (i + 3) != 0);
                    }
                    emit("recall", i, x, cards.recalled());
                }
                if (x <= totals[i])
                    emit("quiz", i, x, new QuizAttempt("a", "b", x, totals[i], 0).percent());
                if (x <= 48) emit("clamp", i, x, ProgressService.percent(x - i - 2, 7 + 4*i));
                if (x <= 12 + i)
                    emit("course", i, x, new Mastery.Track(null, Collections.nCopies(12+i, step),
                            x, i, i+2, OptionalInt.of(i%2 == 0 ? 90 : 60)).percent());
            }
        }
    }
}

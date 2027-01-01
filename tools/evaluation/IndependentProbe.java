import com.devlearn.mastery.StudyPlan;
import com.devlearn.model.*;
import com.devlearn.practice.LinuxSandbox;
import com.devlearn.service.LearningSummary;
import com.devlearn.visual.TinyDecoder;
import java.util.*;
import java.util.stream.IntStream;

/** Fixed independent fixtures; the probe accepts no proposals or learner data. */
public final class IndependentProbe {
    static void emit(String family, int variant, int x, long result) {
        System.out.println(family + variant + " " + x + " " + result);
    }
    public static void main(String[] args) {
        var ids = IntStream.range(0, 64).mapToObj(i -> "q"+i).toList();
        for (int i = 0; i < 5; i++) {
            int size = 7 + 2*i;
            var bank = new Quiz("fixture", "Quiz", ids.subList(0, size).stream().map(id ->
                    new Question(id, QuestionType.TRUE_FALSE, id, List.of("True","False"),
                                 List.of("True"), "E")).toList());
            var prior = new ArrayList<QuizAttempt>();
            for (int j = 0; j <= i; j++)
                prior.add(new QuizAttempt("p"+j, "quiz", 23 + 7*j, 100, j));
            for (int x = 0; x <= 511; x++) {
                String mode = new LinuxSandbox.Entry(false, x, "student", "").permissions();
                emit("glyph", i, x, mode.charAt(2*i+1) == '-' ? 0 : 1);
                if (x <= 32) {
                    int valid;
                    try {
                        TinyDecoder.distribution(new double[size], 1, x-i, 1);
                        valid = 1;
                    } catch (IllegalArgumentException invalid) {
                        valid = 0;
                    }
                    emit("topk", i, x, valid);
                    var item = new StudyPlan.Item("", null, StudyPlan.Focus.PRACTICE, "", "", true,
                            StudyPlan.Level.STANDARD, null, Collections.nCopies(x, prior.getFirst()), 0, 0, false, null);
                    emit("rotate", i, x, ids.indexOf(item.practice(bank).questions().get(i+1).id()));
                    var progress = new UserProgress(Set.of(), Set.copyOf(ids.subList(0, x)), List.of(), List.of());
                    emit("installed", i, x, new LearningSummary(List.of(), progress,
                            Set.copyOf(ids.subList(i+2, i+2+size)), null).exercises());
                }
                if (x <= 100) {
                    var history = new ArrayList<>(prior);
                    history.add(new QuizAttempt("new", "quiz", x, 100, 100));
                    var progress = new UserProgress(Set.of(), Set.of(), history, List.of());
                    String average = new LearningSummary(List.of(), progress).quizAverage();
                    emit("average", i, x, Integer.parseInt(average.substring(0, average.length()-1)));
                }
                if (x <= 63) {
                    double[] p = TinyDecoder.distribution(new double[size], 1, size, (x+1)/64.0);
                    emit("nucleus", i, x, Arrays.stream(p).filter(v -> v > 0).count());
                }
            }
        }
    }
}

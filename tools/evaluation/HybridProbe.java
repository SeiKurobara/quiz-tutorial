import com.devlearn.mastery.Flashcards;
import com.devlearn.mastery.Mastery;
import com.devlearn.model.*;
import com.devlearn.practice.DockerSandbox;
import com.devlearn.practice.GitSandbox;
import com.devlearn.practice.LinuxSandbox;
import com.devlearn.service.ProgressService;
import java.util.*;

/** Fixed, synthetic in-memory fixtures. No generated code or learner profile. */
public final class HybridProbe {
    private static void emit(String name, int x, int value) {
        System.out.println(name + " " + x + " " + value);
    }
    private static int valid(Runnable build) {
        try {
            build.run();
            return 1;
        } catch (IllegalArgumentException invalid) {
            return 0;
        }
    }
    public static void main(String[] args) {
        var lesson = new Lesson("sample", "t", "o", "e", List.of(new Example("a", "b")),
                "m", "t", "p", "c", "a");
        var step = new Mastery.Step(lesson, false, List.of(), 0, false, false, true);
        var missed = new HashSet<String>();
        var states = List.of("created", "running", "stopped", "exited", "Running");
        for (int i = 0; i <= 511; i++) {
            int x = i;
            emit("rights", x, new LinuxSandbox.Entry(false, x, "student", "").allows(6) ? 1 : 0);
            if (x <= 110) emit("intensity", x, valid(() ->
                    new AppSettings.Appearance(true, true, x - 5, false, false, false)));
            if (x <= 24) emit("font", x, valid(() -> new AppSettings(false, x)));
            if (x <= 17) emit("progress", x, ProgressService.percent(x - 3, 11));
            if (x <= 6) emit("track", x, new Mastery.Track(null, Collections.nCopies(6, step),
                    x, 0, 0, OptionalInt.empty()).percent());
            if (x <= 9) {
                emit("missed", x, valid(() -> new QuizAttempt("a", "b", 5, 9, 0, missed)));
                missed.add("q" + x);
            }
            if (x <= 1) emit("port", x, new DockerSandbox.Image(
                    x == 0 ? "nginx:alpine" : "redis:alpine", "", false).port());
            if (x < states.size()) emit("running", x, new DockerSandbox.Container(0, "", null,
                    states.get(x), 0, 0, "", Set.of(), 0, 0, false, 0, List.of()).running() ? 1 : 0);
            if (x <= 12) {
                String branch = "b".repeat(x);
                emit("detached", x, new GitSandbox.State(List.of(), x == 0 ? Map.of() : Map.of(branch, 0),
                        branch, Map.of(), Map.of(), List.of(0), null, null).detached() ? 1 : 0);
                var cards = new Flashcards(Collections.nCopies(13, lesson));
                for (int j = 1; j <= x; j++) {
                    cards.reveal();
                    cards.grade(j % 4 != 0);
                }
                emit("streak", x, cards.streak());
            }
        }
    }
}

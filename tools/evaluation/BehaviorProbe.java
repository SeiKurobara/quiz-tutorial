import com.devlearn.curriculum.EnglishResearch;
import com.devlearn.mastery.Mastery;
import com.devlearn.model.EnglishAnswer;
import com.devlearn.model.MathAnswer;
import com.devlearn.model.QuizAttempt;
import java.util.List;
import java.util.OptionalInt;

/** Generates reference vectors from the reviewed application, without model input. */
public final class BehaviorProbe {
    private static void emit(String rule, int x, int value) {
        System.out.printf("%s %d %d%n", rule, x, value);
    }
    public static void main(String[] args) {
        for (int x = 0; x <= 1000; x++) {
            emit("level", x, new Mastery(List.of(), x, List.of()).level());
            if (x <= 100)
                emit("pass", x, new Mastery.Track(null, List.of(), 0, 0, 0, OptionalInt.of(x)).passed() ? 1 : 0);
            if (x <= 16) emit("percent", x, new QuizAttempt("x", "math", x, 16, 0).percent());
            if (x <= 6) emit("band", x, EnglishResearch.Level.values()[x].topicSize());
            if (x <= 3) emit("labs", x, new Mastery.Step(null, true, List.of("a", "b", "c"),
                    x, true, true, true).complete() ? 1 : 0);
            if (x <= 200) emit("share", x, MathAnswer.matches("3/4", x + "%") ? 1 : 0);
            if (x <= 32) emit("ratio", x, MathAnswer.matches("1/2", x + "/16") ? 1 : 0);
            if (x <= 72) emit("length", x, MathAnswer.matches("0", "0".repeat(x)) ? 1 : 0);
            if (x <= 127) emit("badge", x, EnglishAnswer.matches("english-alphabet", "m",
                    Character.toString((char)x)) ? 1 : 0);
            if (x <= 12) emit("spaces", x, EnglishAnswer.matches("english-be", "I am ready",
                    "i" + " ".repeat(x) + "AM ready") ? 1 : 0);
        }
    }
}

import com.devlearn.model.EnglishAnswer;
import com.devlearn.model.MathAnswer;
import java.util.Base64;
import java.nio.charset.StandardCharsets;

/** Trusted probe. Inputs are data only, including malformed learner responses. */
public final class AnswerProbe {
    public static void main(String[] args) {
        for (int i = 2; i < args.length; i++) {
            var input = new String(Base64.getDecoder().decode(args[i]), StandardCharsets.UTF_8);
            System.out.println(args[0].equals("math") ? MathAnswer.matches(args[1], input)
                    : EnglishAnswer.matches(args[0], args[1], input));
        }
    }
}

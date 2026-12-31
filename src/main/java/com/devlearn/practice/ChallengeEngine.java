package com.devlearn.practice;

import com.devlearn.practice.PracticeSession.Result;

import java.util.Set;
import java.util.stream.Collectors;

final class ChallengeEngine implements PracticeEngine {
    private final Set<String> answers;
    private final String output;
    private final boolean english;

    ChallengeEngine(PracticeService.Exercise exercise) {
        english = exercise.lessonId().startsWith("english-");
        answers = exercise.answers().stream().map(ChallengeEngine::normalize).collect(Collectors.toUnmodifiableSet());
        output = exercise.output();
    }

    @Override public String prompt() {
        return "challenge > ";
    }

    @Override public Result run(String input) {
        var value = normalize(input);
        return (answers.contains(value) || english && answers.stream().anyMatch(value::equalsIgnoreCase))
                ? new Result(output, false, true)
                : new Result("Check the input against the goal and try again.", true, false);
    }

    // Preserve literal syntax, including delimiters and escaped characters.
    static String normalize(String text) {
        var result = new StringBuilder();
        char quote = 0;
        boolean space = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote == 0 && (c == ' ' || c == '\t')) {
                space = !result.isEmpty();
                continue;
            }
            if (space) result.append(' ');
            space = false;
            result.append(c);
            if (c == '\\' && quote != '\'' && i + 1 < text.length()) {
                result.append(text.charAt(++i));
            } else if (c == quote) {
                quote = 0;
            } else if (quote == 0 && (c == '"' || c == '\'' || c == '`')) {
                quote = c;
            }
        }
        return result.toString();
    }
}

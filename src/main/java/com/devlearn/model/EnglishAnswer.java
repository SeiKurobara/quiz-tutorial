package com.devlearn.model;

/** Shared by English recall, topic quizzes and practice. Letter form is itself tested on the badge. */
public final class EnglishAnswer {
    private EnglishAnswer() {}

    public static boolean matches(String id, String answer, String input) {
        String value = input.strip().replaceAll("[ \\t]+", " ");
        if (id.equals("english-alphabet") || id.startsWith("english-alphabet-")) {
            return answer.equals(value);
        }
        return answer.equalsIgnoreCase(value);
    }
}

package com.devlearn.practice;

import com.devlearn.model.MathAnswer;

record MathEngine(PracticeService.Exercise exercise) implements PracticeEngine {
    @Override public String prompt() { return "Answer > "; }

    @Override public PracticeSession.Result run(String input) {
        String key = exercise.answers().getFirst();
        if (MathAnswer.matches(key, input)) return new PracticeSession.Result(exercise.output(), false, true);
        return new PracticeSession.Result(MathAnswer.feedback(key, input, exercise.hint()), true, false);
    }
}

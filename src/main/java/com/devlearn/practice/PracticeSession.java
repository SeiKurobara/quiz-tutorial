package com.devlearn.practice;

import java.util.function.Supplier;

public final class PracticeSession {
    public record Result(String output, boolean error, boolean solved) {}

    private final Supplier<PracticeEngine> factory;
    private PracticeEngine engine;

    PracticeSession(Supplier<PracticeEngine> factory) {
        this.factory = factory;
        reset();
    }

    public void reset() {
        engine = factory.get();
    }

    public String prompt() {
        return engine.prompt();
    }

    public Result run(String input) {
        return input == null ? new Result("Enter a command.", true, false) : engine.run(input);
    }
}

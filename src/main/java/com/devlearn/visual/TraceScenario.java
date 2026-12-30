package com.devlearn.visual;

/** A bounded, replayable comparison. Frame evaluation is pure, including when rewinding. */
public interface TraceScenario {
    record Control(String label, int min, int max, int initial) {}
    record Metric(String name, int value) {}
    record Frame(Metric left, Metric right, String explanation, String math,
                 String question, int answer, String hint) {}
    String title();
    Control input();
    Control step();
    Frame frame(int input, int step);
}

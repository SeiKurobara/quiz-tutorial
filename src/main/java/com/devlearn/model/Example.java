package com.devlearn.model;

public record Example(String command, String explanation) {
    public Example {
        Course.requireText(command, explanation);
    }
}

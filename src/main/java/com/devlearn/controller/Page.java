package com.devlearn.controller;

public enum Page {
    DASHBOARD("Dashboard"),
    COURSES("Courses"),
    PRACTICE("Practice"),
    QUIZZES("Quizzes"),
    PROGRESS("Progress"),
    SETTINGS("Settings"),
    REFERENCE("Reference"),
    MASTERY("Mastery"),
    ROADMAP("Roadmap");

    private final String title;

    Page(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }
}

package com.devlearn.practice;

interface PracticeEngine {
    String prompt();
    PracticeSession.Result run(String input);
}

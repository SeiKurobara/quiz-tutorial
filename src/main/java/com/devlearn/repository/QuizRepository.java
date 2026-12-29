package com.devlearn.repository;

import com.devlearn.model.Quiz;

import java.io.IOException;
import java.util.List;

public interface QuizRepository {
    List<Quiz> load() throws IOException;
}

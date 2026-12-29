package com.devlearn.repository;

import com.devlearn.model.UserProgress;

import java.io.IOException;

public interface ProgressRepository {
    UserProgress load() throws IOException;

    default boolean recoveredFromBackup() {
        return false;
    }

    void save(UserProgress progress) throws IOException;

    void reset() throws IOException;
}

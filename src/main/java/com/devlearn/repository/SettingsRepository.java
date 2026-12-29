package com.devlearn.repository;

import com.devlearn.model.AppSettings;

import java.io.IOException;

public interface SettingsRepository {
    AppSettings load() throws IOException;

    void save(AppSettings settings) throws IOException;
}

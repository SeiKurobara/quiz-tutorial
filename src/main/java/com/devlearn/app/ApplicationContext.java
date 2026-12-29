package com.devlearn.app;

import com.devlearn.controller.NavigationController;
import com.devlearn.ui.MainFrame;
import com.devlearn.config.ThemeConfig;
import com.devlearn.service.SettingsService;
import com.devlearn.model.Course;
import com.devlearn.practice.PracticeService;
import com.devlearn.repository.local.JsonCourseRepository;
import com.devlearn.repository.local.JsonProgressRepository;
import com.devlearn.repository.local.JsonQuizRepository;
import com.devlearn.repository.local.JsonSettingsRepository;
import com.devlearn.service.CourseService;
import com.devlearn.service.ProgressService;
import com.devlearn.service.QuizService;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public record ApplicationContext(SettingsService settings, ProgressService progress, List<Course> courses,
                                 QuizService quizzes, PracticeService practice) {
    /** Read bundled resources and the local profile before scheduling Swing work. */
    public static ApplicationContext load(Path directory) {
        var settings = new SettingsService(new JsonSettingsRepository(directory.resolve("settings.json")));
        var progress = new ProgressService(new JsonProgressRepository(directory.resolve("progress.json")));
        return new ApplicationContext(settings, progress,
                loadContent(() -> new CourseService(new JsonCourseRepository()).courses(), List.of()),
                loadContent(() -> new QuizService(new JsonQuizRepository()), null),
                loadContent(PracticeService::new, null));
    }

    @FunctionalInterface
    private interface Loader<T> {
        T load() throws IOException;
    }

    private static <T> T loadContent(Loader<T> loader, T fallback) {
        try {
            return loader.load();
        } catch (IOException | IllegalArgumentException error) {
            System.getLogger("DevLearn").log(System.Logger.Level.ERROR, "Could not read learning content", error);
            return fallback;
        }
    }

    public MainFrame createMainFrame() {
        ThemeConfig.apply(settings.initial().dark(), settings.initial().fontSize());
        return new MainFrame(new NavigationController(), this);
    }
}

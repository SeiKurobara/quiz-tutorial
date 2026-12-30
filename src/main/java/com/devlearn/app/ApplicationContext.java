package com.devlearn.app;

import com.devlearn.controller.NavigationController;
import com.devlearn.ui.MainFrame;
import com.devlearn.config.ThemeConfig;
import com.devlearn.service.SettingsService;
import com.devlearn.model.Course;
import com.devlearn.curriculum.Curriculum;
import com.devlearn.practice.PracticeService;
import com.devlearn.repository.local.JsonCourseRepository;
import com.devlearn.repository.local.JsonProgressRepository;
import com.devlearn.repository.local.JsonQuizRepository;
import com.devlearn.repository.local.JsonSettingsRepository;
import com.devlearn.repository.local.ExperimentHistory;
import com.devlearn.service.CourseService;
import com.devlearn.service.ProgressService;
import com.devlearn.service.QuizService;
import com.devlearn.service.roadmap.Roadmap;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public record ApplicationContext(SettingsService settings, ProgressService progress, Curriculum curriculum,
                                 QuizService quizzes, PracticeService practice, Roadmap roadmap, ExperimentHistory history) {
    public List<Course> courses() {
        return curriculum.courses();
    }
    /** Read bundled resources and the local profile before scheduling Swing work. */
    public static ApplicationContext load(Path directory) {
        var settings = new SettingsService(new JsonSettingsRepository(directory.resolve("settings.json")));
        var progress = new ProgressService(new JsonProgressRepository(directory.resolve("progress.json")));
        var base = loadContent(() -> new CourseService(new JsonCourseRepository()).courses(), List.<Course>of());
        var curriculum = loadContent(() -> Curriculum.load(base),
                new Curriculum(base, java.util.Map.of(), List.of(), java.util.Map.of(), java.util.Set.of(), List.of()));
        return new ApplicationContext(settings, progress, curriculum,
                loadContent(() -> new QuizService(() -> java.util.stream.Stream.concat(
                        new JsonQuizRepository().load().stream(), curriculum.subjectQuizzes().stream()).toList(), curriculum), null),
                loadContent(() -> new PracticeService(curriculum.exercises()), null),
                loadContent(() -> Roadmap.load(curriculum.courses(),
                        ApplicationContext.class.getResourceAsStream("/topics/roadmap.json")), null),
                new ExperimentHistory(directory));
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
        ThemeConfig.apply(settings.initial().dark(), settings.initial().fontSize(), settings.initial().appearance().contrast());
        return new MainFrame(new NavigationController(), this);
    }
}

package com.devlearn.curriculum;

import com.devlearn.model.QuizAttempt;
import com.devlearn.model.UserProgress;
import com.devlearn.repository.local.JsonCourseRepository;
import org.junit.jupiter.api.Test;
import java.util.*;
import static com.devlearn.curriculum.EnglishResearch.*;
import static org.assertj.core.api.Assertions.*;

class EnglishResearchTest {
    @Test void rejectsMissingBibliographyAndMismatchedLessonSource() throws Exception {
        var curriculum = Curriculum.load(new JsonCourseRepository().load());
        var registry = curriculum.english().orElseThrow();
        for (var id : registry.lessons().keySet()) {
            assertThat(curriculum.reviews().get(id).questions())
                    .extracting(q -> q.answers().getFirst()).doesNotHaveDuplicates();
        }
        var incomplete = registry.sources().stream().filter(s -> !s.id().equals("spacing")).toList();
        assertThatIllegalArgumentException().isThrownBy(() ->
                new EnglishResearch(registry.reviewed(), incomplete, registry.lessons()));
        var changed = new HashMap<>(registry.lessons());
        changed.put("english-signs", changed.get("english-count"));
        var wrong = new EnglishResearch(registry.reviewed(), registry.sources(), changed);
        var english = curriculum.courses().stream().filter(c -> c.id().equals("english")).findFirst().orElseThrow();
        assertThatIllegalArgumentException().isThrownBy(() -> wrong.validate(english, curriculum.reference()));
    }

    @Test void onlyLatestGradedTopicResultsMeasureSkills() throws Exception {
        var registry = Curriculum.load(new JsonCourseRepository().load()).english().orElseThrow();
        var attempts = List.of(new QuizAttempt("a","topic:english-signs",3,4,40),
                new QuizAttempt("b","topic:english-signs",4,4,20),
                new QuizAttempt("c","topic:english-count",4,4,10),
                new QuizAttempt("d","english",1,2,50));
        var progress = new UserProgress(Set.of(),Set.of(),attempts,List.of(),Set.of(),Set.of(),Set.of(),Set.of(),
                List.of(new QuizAttempt("e","topic:english-count",0,4,60)));
        assertThat(registry.scores(progress)).containsExactlyInAnyOrderEntriesOf(
                Map.of(Skill.Reading, new Score(3,4), Skill.Vocabulary, new Score(4,4)));
    }
}

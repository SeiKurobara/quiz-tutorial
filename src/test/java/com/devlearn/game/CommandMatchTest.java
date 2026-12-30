package com.devlearn.game;

import com.devlearn.curriculum.Curriculum;
import com.devlearn.repository.local.JsonCourseRepository;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class CommandMatchTest {
    @Test void drawsOnlyFromAvailableCommandsAndNeverOffersDuplicateChoices() throws IOException {
        var catalog = Curriculum.load(new JsonCourseRepository().load());
        var available = List.of("linux-1", "linux-2", "git-1", "git-2", "docker-1", "docker-2")
                .stream().map(catalog.reference()::get).toList();
        var names = available.stream().collect(Collectors.toMap(t -> t.meaning(), t -> t.name()));
        var random = new Random(33);
        assertThat(CommandMatch.rounds(List.of(available.getFirst(), available.getFirst(), available.getLast()),
                random)).isEmpty();
        var rounds = CommandMatch.rounds(available, random);
        assertThat(rounds).hasSize(5).extracting(CommandMatch.Round::clue).doesNotHaveDuplicates();
        for (var round : rounds) {
            assertThat(round.answer()).isEqualTo(names.get(round.clue()));
            assertThat(round.choices()).hasSize(3).doesNotHaveDuplicates().contains(round.answer())
                    .isSubsetOf(names.values());
        }
    }
}

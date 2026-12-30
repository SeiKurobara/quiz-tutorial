package com.devlearn.repository.local;

import java.io.IOException;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.Assertions.*;

class ExperimentHistoryTest {
    @Test void survivesRestartBoundsRetentionAndClearsBothCopies(@TempDir Path dir) throws Exception {
        var history = new ExperimentHistory(dir);
        assertThat(history.load()).isEmpty();
        for (int i = 1; i <= 21; i++) history.save("run " + i);
        var reopened = new ExperimentHistory(dir);
        assertThat(reopened.load()).hasSize(20).startsWith("run 21").endsWith("run 2");
        Files.writeString(dir.resolve("experiments.json"), "null");
        assertThat(reopened.load()).hasSize(20);
        Files.writeString(dir.resolve("experiments.json.bak"), "[false]");
        assertThatThrownBy(() -> reopened.save("other")).isInstanceOf(IOException.class);
        assertThat(Files.readString(dir.resolve("experiments.json"))).isEqualTo("null");
        reopened.clear();
        assertThat(history.load()).isEmpty();
    }
}

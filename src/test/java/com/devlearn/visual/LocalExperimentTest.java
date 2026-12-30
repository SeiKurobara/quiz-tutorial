package com.devlearn.visual;

import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class LocalExperimentTest {
    private final JsonMapper json = JsonMapper.builder().build();

    @Test void excludesRemoteEmbeddingAndExcludedModels() throws Exception {
        var tags = json.readTree("""
                {"models":[{"name":"qwen3:8b","size":12},{"name":"remote","size":1,"remote_host":"other"},
                  {"name":"qwen3-coder:30b","size":16},{"name":"foo:cloud","size":44},{"name":"embed:1","size":17}]}
                """);
        assertThat(LocalExperiment.localNames(tags)).containsExactly("qwen3:8b");
    }

    @Test void usesGenerationNanosecondsRatherThanTotalTime() throws Exception {
        var response = json.readTree("""
                {"eval_count":60,"eval_duration":3000000000,"total_duration":8000000000,"response":"hello"}
                """);
        assertThat(LocalExperiment.report(response)).contains("20.00 tokens/s", "hello");
        assertThat(LocalExperiment.report(json.readTree("{}"))).contains("Rate unavailable");
    }
}

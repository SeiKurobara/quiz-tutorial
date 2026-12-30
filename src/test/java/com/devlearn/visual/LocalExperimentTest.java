package com.devlearn.visual;

import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;

class LocalExperimentTest {
    private final JsonMapper json = JsonMapper.builder().build();
    private static final String TAGS = """
            {"models":[{"name":"demo","size":1073741824},{"name":"demo-embed","size":20},
            {"name":"nonlocal","size":12,"remote_model":"elsewhere"},{"name":"cloud-embed","size":12},
            {"name":"qwen3-coder:30b","size":42}]}
            """;

    @Test void comparesOnlyVerifiedLocalModelsWithBoundedOptionsAndReportsMemory() throws Exception {
        var client = new LocalExperiment((op, body) -> switch (op) {
            case "tags" -> json.readTree(TAGS);
            case "ps" -> json.readTree("""
                    {"models":[{"name":"demo","size":2147483648,"size_vram":1610612736}]}
                    """);
            case "generate" -> {
                var request = json.readTree(body);
                assertThat(request.path("model").asText()).isEqualTo("demo");
                assertThat(request.path("stream").asBoolean(true)).isFalse();
                assertThat(request.path("options")).isEqualTo(json.readTree("""
                        {"temperature":0.2,"top_k":7,"top_p":0.8,"num_predict":128}
                        """));
                yield json.readTree("""
                        {"response":"done","eval_duration":500000000,"eval_count":10,"total_duration":3000000000}
                        """);
            }
            default -> throw new AssertionError(op);
        });
        var catalog = client.discover();
        assertThat(catalog.generators()).containsExactly("demo");
        assertThat(catalog.embeddings()).containsExactly("demo-embed");
        assertThat(catalog.resources()).contains("1.00 GiB", "VRAM 1.50 GiB");
        assertThat(client.run("demo","hello",new LocalExperiment.Sampling(.2,7,.8)))
                .contains("20.00 tokens/s","3.00 s total","done");
        for (String name : List.of("demo-embed","nonlocal","qwen3-coder:30b","unknown"))
            assertThatThrownBy(() -> client.run(name,"hi")).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> new LocalExperiment.Sampling(Double.NaN,1,.5)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void embeddingBatchRanksDirectionsRatherThanMagnitudeAndKeepsSourceNumbers() throws Exception {
        var client = new LocalExperiment((op, body) -> {
            if (op.equals("tags")) return json.readTree(TAGS);
            assertThat(op).isEqualTo("embed");
            assertThat(json.readTree(body).path("input").size()).isEqualTo(4);
            return json.readTree("{\"embeddings\":[[1,0],[8,8],[1,0],[-1,0]]}");
        });
        var result = Retrieval.rank(client,"demo-embed","query","first\nsecond\nthird");
        assertThat(result.ranking()).contains("2 dimensions","0.707","-1.000");
        assertThat(result.prompt()).containsSubsequence("[2] second","[1] first","Question: query").doesNotContain("third");
        assertThatThrownBy(() -> client.embed("demo", List.of("a","b"))).isInstanceOf(IOException.class);
    }

    @Test void offlineRankingNeverContactsModelsOrAddsUnrelatedContext() throws Exception {
        var offline = new LocalExperiment((op, body) -> { throw new AssertionError(op); });
        assertThat(Retrieval.rank(offline,null,"branch","Docker\nGit BRANCH").prompt()).contains("[2] Git").doesNotContain("Docker");
        assertThat(Retrieval.rank(offline,null,"branch","Linux").prompt()).isEmpty();
        assertThatThrownBy(() -> Retrieval.rank(offline,null,"hi","one\n".repeat(9))).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> Retrieval.rank(offline,null,"!","hello")).isInstanceOf(IOException.class);
    }

    @Test void missingMetricsAndMalformedVectorsAreHandled() throws Exception {
        for (var rows : List.of("[]", "[[1],[1,2]]", "[[1],[null]]", "[[1],[0]]")) {
            var client = new LocalExperiment((op, body) -> switch (op) {
                case "tags" -> json.readTree(TAGS);
                case "ps" -> throw new IOException();
                case "embed" -> json.readTree("{\"embeddings\":" + rows + "}");
                default -> throw new AssertionError(op);
            });
            assertThat(client.discover().resources()).contains("Allocation data unavailable");
            assertThatThrownBy(() -> Retrieval.rank(client,"demo-embed","a","b")).isInstanceOf(IOException.class);
        }
    }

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

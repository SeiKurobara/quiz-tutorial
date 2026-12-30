package com.devlearn.visual;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.stream.StreamSupport;

/** Explicitly requested, loopback-only experiments. No pulling, tools or shell access. */
public final class LocalExperiment {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final int LIMIT = 1_048_576;

    public List<String> installed() throws IOException {
        return localNames(request("tags", null));
    }

    static List<String> localNames(JsonNode inventory) {
        return StreamSupport.stream(inventory.path("models").spliterator(), false)
                .filter(m -> !m.hasNonNull("remote_host") && !m.hasNonNull("remote_model"))
                .filter(m -> m.path("size").asLong() > 0)
                .map(m -> m.path("name").asText(""))
                .filter(name -> !name.isBlank() && !name.toLowerCase(Locale.ROOT).contains("cloud")
                        && !name.toLowerCase(Locale.ROOT).contains("qwen3-coder")
                        && !name.toLowerCase(Locale.ROOT).contains("embed"))
                .sorted().distinct().toList();
    }

    public String run(String name, String prompt) throws IOException {
        if (prompt.isBlank() || prompt.length() > 1000) throw new IOException("Enter 1–1000 characters.");
        if (!installed().contains(name)) throw new IOException("Refresh the installed models first.");
        var body = JSON.createObjectNode().put("model", name).put("prompt", prompt).put("stream", false);
        body.putObject("options").put("num_predict", 128);
        return report(request("generate", JSON.writeValueAsBytes(body)));
    }

    static String report(JsonNode response) {
        long count = response.path("eval_count").asLong();
        long ns = response.path("eval_duration").asLong();
        String rate = ns > 0 && count > 0 ? String.format(Locale.ROOT, "%.2f tokens/s", count * 1e9 / ns)
                : "Rate unavailable";
        String answer = response.path("response").asText("").strip();
        return rate + " · " + count + " generated tokens · decoding only\n\n"
                + (answer.isEmpty() ? "No final text within the 128-token budget." : answer);
    }

    private JsonNode request(String operation, byte[] body) throws IOException {
        var url = URI.create("http://127.0.0.1:11434/api/" + operation).toURL();
        var connection = (HttpURLConnection) url.openConnection(Proxy.NO_PROXY);
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(2000);
            connection.setReadTimeout(body == null ? 5000 : 120000);
            if (body != null) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json");
                try (var out = connection.getOutputStream()) { out.write(body); }
            }
            if (connection.getResponseCode() != 200) throw new IOException("Local model request failed.");
            try (var in = connection.getInputStream()) {
                byte[] bytes = in.readNBytes(LIMIT + 1);
                if (bytes.length > LIMIT) throw new IOException("Response too large.");
                var result = JSON.readTree(bytes);
                if (!result.isObject() || result.has("error")) throw new IOException("Invalid Ollama response.");
                return result;
            }
        } finally {
            connection.disconnect();
        }
    }
}

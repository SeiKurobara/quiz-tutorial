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
import java.util.ArrayList;
import java.lang.management.ManagementFactory;

/** Explicitly requested, loopback-only experiments. No pulling, tools or shell access. */
public final class LocalExperiment {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final int LIMIT = 1_048_576;
    @FunctionalInterface
    interface Transport {
        JsonNode send(String operation, byte[] body) throws IOException;
    }
    private final Transport transport;

    public LocalExperiment() { this(LocalExperiment::request); }
    LocalExperiment(Transport transport) { this.transport = transport; }

    public record Sampling(double temperature, int topK, double topP) {
        public Sampling {
            if (!(temperature >= 0 && temperature <= 2 && topK >= 1 && topK <= 100 && topP > 0 && topP <= 1))
                throw new IllegalArgumentException("Invalid sampling parameters.");
        }
    }

    public record Inventory(List<String> generators, List<String> embeddings, String resources) {}

    public Inventory discover() throws IOException {
        var tags = transport.send("tags", null);
        var ram = new StringBuilder();
        long free = -1;
        if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
            free = os.getFreeMemorySize();
            ram.append("System RAM: ").append(gib(free)).append(" free of ").append(gib(os.getTotalMemorySize()));
        } else ram.append("System RAM unavailable");
        ram.append("\n\nInstalled size vs free RAM (rough CPU-only estimate)\n")
           .append("Runtime overhead and context need extra space. GPU offload can reduce RAM use.\n");
        var generators = localNames(tags);
        var embeddings = names(tags, true);
        for (var model : tags.path("models")) {
            String name = model.path("name").asText();
            if (!generators.contains(name) && !embeddings.contains(name)) continue;
            long bytes = model.path("size").asLong();
            ram.append("\n").append(name).append(" · ").append(gib(bytes));
            if (free >= 0) ram.append(bytes > free ? " · exceeds free RAM" : " · within RAM before overhead");
        }
        ram.append("\n\nLoaded models · Ollama allocation snapshot (not total GPU capacity)\n");
        try {
            int count = 0;
            for (var model : transport.send("ps", null).path("models")) {
                String name = model.path("name").asText();
                if (!generators.contains(name) && !embeddings.contains(name)) continue;
                ram.append(name).append(" · total ").append(gib(model.path("size").asLong(-1)))
                        .append(" · VRAM ").append(gib(model.path("size_vram").asLong(-1))).append('\n');
                count++;
            }
            if (count == 0) ram.append("No eligible models loaded.");
        } catch (IOException unavailable) {
            ram.append("Allocation data unavailable.");
        }
        return new Inventory(generators, embeddings, ram.toString());
    }

    private static String gib(long bytes) {
        return bytes < 0 ? "unavailable" : String.format(Locale.ROOT, "%.2f GiB", bytes / 1073741824d);
    }

    public List<String> installed() throws IOException {
        return localNames(transport.send("tags", null));
    }

    static List<String> localNames(JsonNode inventory) {
        return names(inventory, false);
    }

    private static List<String> names(JsonNode inventory, boolean embedding) {
        return StreamSupport.stream(inventory.path("models").spliterator(), false)
                .filter(m -> !m.hasNonNull("remote_host") && !m.hasNonNull("remote_model"))
                .filter(m -> m.path("size").asLong() > 0)
                .map(m -> m.path("name").asText(""))
                .filter(name -> !name.isBlank() && !name.toLowerCase(Locale.ROOT).contains("cloud")
                        && !name.toLowerCase(Locale.ROOT).contains("qwen3-coder")
                        && name.toLowerCase(Locale.ROOT).contains("embed") == embedding)
                .sorted().distinct().toList();
    }

    public String run(String name, String prompt) throws IOException {
        return run(name, prompt, new Sampling(.7, 40, .9));
    }

    public String run(String name, String prompt, Sampling options) throws IOException {
        if (prompt.isBlank() || prompt.length() > 1000) throw new IOException("Enter 1–1000 characters.");
        if (!installed().contains(name)) throw new IOException("Refresh the installed models first.");
        var body = JSON.createObjectNode().put("model", name).put("prompt", prompt).put("stream", false);
        body.putObject("options").put("num_predict", 128).put("temperature", options.temperature())
                .put("top_k", options.topK()).put("top_p", options.topP());
        return report(transport.send("generate", JSON.writeValueAsBytes(body)));
    }

    public List<double[]> embed(String name, List<String> texts) throws IOException {
        if (texts.size() < 2 || texts.size() > 9 || texts.stream().anyMatch(t -> t.isBlank() || t.length() > 500))
            throw new IOException("Use a query and 1–8 passages of at most 500 characters each.");
        if (!names(transport.send("tags", null), true).contains(name)) throw new IOException("Refresh embedding models.");
        var body = JSON.createObjectNode().put("model", name).put("truncate", false);
        body.set("input", JSON.valueToTree(texts));
        var data = transport.send("embed", JSON.writeValueAsBytes(body)).path("embeddings");
        if (!data.isArray() || data.size() != texts.size()) throw new IOException("Missing embeddings.");
        var result = new ArrayList<double[]>();
        for (var row : data) {
            if (!row.isArray() || row.isEmpty() || row.size() != data.get(0).size())
                throw new IOException("Invalid embedding dimensions.");
            var vector = new double[row.size()];
            for (int i = 0; i < vector.length; i++) {
                vector[i] = row.get(i).isNumber() ? row.get(i).asDouble() : Double.NaN;
                if (!Double.isFinite(vector[i]) || Math.abs(vector[i]) > Float.MAX_VALUE)
                    throw new IOException("Invalid embedding component.");
            }
            result.add(vector);
        }
        return result;
    }

    static String report(JsonNode response) {
        long count = response.path("eval_count").asLong();
        long ns = response.path("eval_duration").asLong();
        String rate = ns > 0 && count > 0 ? String.format(Locale.ROOT, "%.2f tokens/s", count * 1e9 / ns)
                : "Rate unavailable";
        String answer = response.path("response").asText("").strip();
        long total = response.path("total_duration").asLong();
        return rate + " · " + count + " generated tokens · decoding only"
                + (total > 0 ? String.format(Locale.ROOT, "\n%.2f s total (including loading and prompt)", total / 1e9) : "") + "\n\n"
                + (answer.isEmpty() ? "No final text within the 128-token budget." : answer);
    }

    private static JsonNode request(String operation, byte[] body) throws IOException {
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

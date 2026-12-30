package com.devlearn.visual;

import java.io.IOException;
import java.util.*;

/** Compare word counts or local embeddings over the same small set of passages. */
public record Retrieval(String ranking, String prompt) {
    private record Hit(int index, double score) {}

    public static Retrieval rank(LocalExperiment client, String model, String query, String passages) throws IOException {
        var texts = new ArrayList<String>();
        texts.add(query.strip());
        passages.lines().map(String::strip).filter(s -> !s.isEmpty()).limit(9).forEach(texts::add);
        if (texts.size() < 2 || texts.size() > 9 || texts.getFirst().isEmpty() || texts.getFirst().length() > 250
                || texts.stream().skip(1).anyMatch(s -> s.length() > 300))
            throw new IOException("Use a question (1–250 characters) and 1–8 lines (up to 300 characters each).");
        var vectors = model == null ? counts(texts) : client.embed(model, texts);
        var hits = new ArrayList<Hit>();
        for (int i = 1; i < texts.size(); i++) hits.add(new Hit(i, cosine(vectors.getFirst(), vectors.get(i))));
        hits.sort(Comparator.comparingDouble(Hit::score).reversed());
        var report = new StringBuilder(model == null ? "Word counts" : model)
                .append(" · ").append(vectors.getFirst().length).append(" dimensions · cosine similarity\n");
        var context = new StringBuilder();
        for (var hit : hits) {
            String line = "[" + hit.index() + "] " + texts.get(hit.index()) + "\n";
            report.append(String.format(Locale.ROOT, "%.3f  ", hit.score())).append(line);
            if (hit.score() > 0 && hits.indexOf(hit) < 2) context.append(line);
        }
        String prompt = context.isEmpty() ? "" : "Use only these passages. Cite [numbers]. If unsure, say so.\n"
                + context + "Question: " + texts.getFirst();
        return new Retrieval(report.toString(), prompt);
    }

    private static List<double[]> counts(List<String> texts) {
        var vocab = new LinkedHashSet<String>();
        var rows = texts.stream().map(text -> {
            var row = new HashMap<String,Integer>();
            for (String word : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
                if (!word.isEmpty()) row.merge(word, 1, Integer::sum);
            }
            vocab.addAll(row.keySet());
            return row;
        }).toList();
        return rows.stream().map(row -> vocab.stream().mapToDouble(w -> row.getOrDefault(w, 0)).toArray()).toList();
    }

    private static double cosine(double[] a, double[] b) throws IOException {
        double dot = 0, left = 0, right = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i]*b[i];
            left += a[i]*a[i];
            right += b[i]*b[i];
        }
        if (left == 0 || right == 0) throw new IOException("Zero vector: use meaningful words in each input.");
        return dot / (Math.sqrt(left) * Math.sqrt(right));
    }
}

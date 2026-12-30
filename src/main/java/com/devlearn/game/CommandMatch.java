package com.devlearn.game;

import com.devlearn.curriculum.Topic;
import java.util.*;

/** A short practice-only round set; no writes to graded learning progress. */
public final class CommandMatch {
    public record Round(String clue, List<String> choices, String answer) {}

    public static List<Round> rounds(List<Topic> topics, Random random) {
        var names = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        var clues = new HashSet<String>();
        var pool = new ArrayList<Topic>();
        for (var t : topics) {
            if (names.add(t.name()) && clues.add(t.meaning())) pool.add(t);
        }
        if (pool.size() < 3) return List.of();
        Collections.shuffle(pool, random);
        var result = new ArrayList<Round>();
        for (var t : pool.subList(0, Math.min(5, pool.size()))) {
            var others = new ArrayList<>(pool);
            others.remove(t);
            Collections.shuffle(others, random);
            var choices = new ArrayList<>(List.of(t.name(), others.get(0).name(), others.get(1).name()));
            Collections.shuffle(choices, random);
            result.add(new Round(t.meaning(), List.copyOf(choices), t.name()));
        }
        return List.copyOf(result);
    }
}

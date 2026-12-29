package com.devlearn.practice;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

record Command(String name, List<String> args) {
    // The entire line must consist of simple words or quoted arguments.
    private static final Pattern WORD = Pattern.compile(
            "(?:[\\w./=-]+|\"[\\w ./=-]+\"|'[\\w ./=-]+')(?=[ \\t]|\\z)[ \\t]*");

    static Command parse(String input) {
        var matcher = WORD.matcher(input.replaceFirst("^[ \\t]+", ""));
        var words = new ArrayList<String>();
        while (matcher.regionStart() < matcher.regionEnd()) {
            if (!matcher.lookingAt()) {
                throw new IllegalArgumentException("Use one simple command. Check quotes and remove shell operators.");
            }
            String word = matcher.group().stripTrailing();
            if (word.startsWith("\"") || word.startsWith("'")) word = word.substring(1, word.length() - 1);
            words.add(word);
            matcher.region(matcher.end(), matcher.regionEnd());
        }
        if (words.isEmpty()) throw new IllegalArgumentException("Enter a command.");
        return new Command(words.removeFirst(), List.copyOf(words));
    }
}

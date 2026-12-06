package com.lingo.model;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Shared text normalization utilities for flexible Vietnamese/English input parsing.
 */
public final class TextSupport {
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
    private static final Pattern MULTI_WHITESPACE = Pattern.compile("\\s+");

    private TextSupport() {
    }

    /**
     * Folds Vietnamese diacritics, collapses whitespace, and lowercases text for reliable matching.
     */
    public static String fold(String input) {
        if (input == null) {
            return "";
        }
        String trimmed = input.trim();
        String decomposed = Normalizer.normalize(trimmed, Normalizer.Form.NFD);
        String noMarks = COMBINING_MARKS.matcher(decomposed).replaceAll("");
        String normalizedD = noMarks.replace('đ', 'd').replace('Đ', 'D');
        return MULTI_WHITESPACE.matcher(normalizedD).replaceAll(" ").toLowerCase(Locale.ROOT);
    }

    public static String safeTrim(String input) {
        return input == null ? "" : input.trim();
    }
}

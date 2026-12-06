package com.lingo.model;

import com.lingo.exception.ValidationException;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Supported languages taught at Lingo Language Center, along with each language's
 * standardized proficiency level list (CEFR for English, JLPT for Japanese, TOPIK for Korean).
 */
public enum Language {
    ENGLISH(
            "Tiếng Anh",
            new String[]{"A1", "A2", "B1", "B2", "C1", "C2"},
            new String[]{
                    "A1 (Sơ cấp 1)",
                    "A2 (Sơ cấp 2)",
                    "B1 (Trung cấp 1)",
                    "B2 (Trung cấp 2)",
                    "C1 (Cao cấp 1)",
                    "C2 (Thành thạo)"
            }
    ),
    JAPANESE(
            "Tiếng Nhật",
            new String[]{"N5", "N4", "N3", "N2", "N1"},
            new String[]{
                    "N5 (Sơ cấp)",
                    "N4 (Sơ trung cấp)",
                    "N3 (Trung cấp)",
                    "N2 (Trung cao cấp)",
                    "N1 (Cao cấp)"
            }
    ),
    KOREAN(
            "Tiếng Hàn",
            new String[]{"TOPIK 1", "TOPIK 2", "TOPIK 3", "TOPIK 4", "TOPIK 5", "TOPIK 6"},
            new String[]{
                    "TOPIK 1 (Cấp 1)",
                    "TOPIK 2 (Cấp 2)",
                    "TOPIK 3 (Cấp 3)",
                    "TOPIK 4 (Cấp 4)",
                    "TOPIK 5 (Cấp 5)",
                    "TOPIK 6 (Cấp 6)"
            }
    );

    private final String displayName;
    private final String[] levelCodes;
    private final String[] levelLabels;

    Language(String displayName, String[] levelCodes, String[] levelLabels) {
        this.displayName = displayName;
        this.levelCodes = levelCodes;
        this.levelLabels = levelLabels;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getMaxLevel() {
        return levelCodes.length;
    }

    public boolean isValidLevel(int level) {
        return level >= 1 && level <= levelCodes.length;
    }

    public String getLevelCode(int level) {
        validateLevel(level);
        return levelCodes[level - 1];
    }

    public String getLevelLabel(int level) {
        validateLevel(level);
        return levelLabels[level - 1];
    }

    public List<String> getLevelCodes() {
        return Collections.unmodifiableList(Arrays.asList(levelCodes));
    }

    public List<String> getLevelLabels() {
        return Collections.unmodifiableList(Arrays.asList(levelLabels));
    }

    public void validateLevel(int level) {
        if (!isValidLevel(level)) {
            throw new ValidationException(
                    "Trinh do (level) cho " + displayName + " phai trong khoang 1.." + levelCodes.length
                            + " (" + String.join(", ", levelCodes) + "), nhan duoc: " + level
            );
        }
    }

    /**
     * Parses a level from either a numeric index (1..N) or a language-specific code (e.g., A1, N4, TOPIK 2).
     */
    public int parseLevel(String raw) {
        String trimmed = TextSupport.safeTrim(raw);
        if (trimmed.isEmpty()) {
            throw new ValidationException("Trinh do (level) cho " + displayName + " khong duoc de trong.");
        }
        try {
            int numeric = Integer.parseInt(trimmed);
            validateLevel(numeric);
            return numeric;
        } catch (NumberFormatException ignored) {
            // Fall through to match level code/label text
        }

        String folded = TextSupport.fold(trimmed);
        String compact = folded.replace(" ", "");
        if (compact.startsWith("lv") || compact.startsWith("level")) {
            String digits = compact.replaceFirst("^(level|lv)", "");
            try {
                int numeric = Integer.parseInt(digits);
                validateLevel(numeric);
                return numeric;
            } catch (NumberFormatException ignored) {
                // Fall through
            }
        }

        for (int i = 0; i < levelCodes.length; i++) {
            String foldedCode = TextSupport.fold(levelCodes[i]);
            String foldedLabel = TextSupport.fold(levelLabels[i]);
            if (folded.equals(foldedCode)
                    || compact.equals(foldedCode.replace(" ", ""))
                    || folded.equals(foldedLabel)) {
                return i + 1;
            }
        }

        throw new ValidationException(
                "Trinh do (level) khong hop le cho " + displayName + ": '" + raw
                        + "'. Chon tu 1.." + levelCodes.length + " (" + String.join(", ", levelCodes) + ")."
        );
    }

    /**
     * Parses Vietnamese (with or without accents), English names, or short codes.
     */
    public static Language fromText(String raw) {
        String key = TextSupport.fold(raw);
        switch (key) {
            case "tieng anh":
            case "anh":
            case "english":
            case "en":
            case "1":
                return ENGLISH;
            case "tieng nhat":
            case "nhat":
            case "japanese":
            case "jp":
            case "ja":
            case "2":
                return JAPANESE;
            case "tieng han":
            case "han":
            case "korean":
            case "kr":
            case "ko":
            case "3":
                return KOREAN;
            default:
                throw new ValidationException(
                        "Ngon ngu khong hop le: '" + raw + "'. Chi chap nhan Tieng Anh, Tieng Nhat, Tieng Han."
                );
        }
    }
}

package com.lingo.model;

import com.lingo.exception.ValidationException;

/**
 * Learner groups served by Lingo Language Center.
 */
public enum TargetAudience {
    WORKING_ADULT("Người đi làm"),
    UNIVERSITY_STUDENT("Sinh viên"),
    KIDS("Thiếu nhi");

    private final String displayName;

    TargetAudience(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    /**
     * Parses Vietnamese (with or without accents), English enum names, or numeric menu shortcuts.
     */
    public static TargetAudience fromText(String raw) {
        String key = TextSupport.fold(raw);
        switch (key) {
            case "nguoi di lam":
            case "di lam":
            case "working_adult":
            case "working adult":
            case "adult":
            case "1":
                return WORKING_ADULT;
            case "sinh vien":
            case "university_student":
            case "university student":
            case "student":
            case "sv":
            case "2":
                return UNIVERSITY_STUDENT;
            case "thieu nhi":
            case "tre em":
            case "kids":
            case "kid":
            case "children":
            case "3":
                return KIDS;
            default:
                throw new ValidationException(
                        "Doi tuong hoc vien khong hop le: '" + raw
                                + "'. Chi chap nhan Nguoi di lam, Sinh vien, Thieu nhi."
                );
        }
    }
}

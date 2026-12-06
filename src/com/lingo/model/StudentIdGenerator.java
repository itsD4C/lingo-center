package com.lingo.model;

import java.util.Locale;

/**
 * Generates sequential student identifiers (HV0001..HV9999, expanding seamlessly to HV10000+).
 */
public class StudentIdGenerator {
    private int nextSequence = 1;

    public String nextId() {
        int current = nextSequence++;
        if (current < 10_000) {
            return String.format(Locale.ROOT, "HV%04d", current);
        }
        return "HV" + current;
    }

    public void syncWithExistingId(String existingId) {
        if (!isValidFormat(existingId)) {
            return;
        }
        try {
            int numericPart = Integer.parseInt(existingId.trim().substring(2));
            if (numericPart >= nextSequence) {
                nextSequence = numericPart + 1;
            }
        } catch (NumberFormatException ignored) {
            // Ignored: sequence stays unchanged for overflowing integer values
        }
    }

    public void initNextSequence(int sequence) {
        if (sequence > nextSequence) {
            this.nextSequence = sequence;
        }
    }

    public int getNextSequence() {
        return nextSequence;
    }

    public static boolean isValidFormat(String id) {
        return id != null && Student.STUDENT_ID_PATTERN.matcher(id.trim().toUpperCase(Locale.ROOT)).matches();
    }
}

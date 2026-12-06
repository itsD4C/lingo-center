package com.lingo.ui;

import com.lingo.config.CenterPolicy;
import com.lingo.exception.ValidationException;
import com.lingo.model.CourseSchedule;
import com.lingo.model.Language;
import com.lingo.model.TargetAudience;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;

/**
 * Helper for safe console input parsing with retry loops and optional-keep defaults during updates.
 */
public class InputHelper {
    private final BufferedReader reader;

    public InputHelper() {
        this.reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
    }

    public String readLine(String prompt) {
        System.out.print(prompt);
        try {
            String line = reader.readLine();
            return line == null ? "" : line.trim();
        } catch (IOException ex) {
            throw new IllegalStateException("Loi doc du lieu tu ban phim.", ex);
        }
    }

    public String readRequiredString(String prompt) {
        while (true) {
            String value = readLine(prompt);
            if (!value.isEmpty()) {
                return value;
            }
            System.out.println("  [!] Gia tri khong duoc de trong. Vui long nhap lai.");
        }
    }

    public String readOptionalKeep(String prompt, String currentValue) {
        String input = readLine(prompt + " [Enter de giu '" + currentValue + "']: ");
        return input.isEmpty() ? currentValue : input;
    }

    public int readInt(String prompt) {
        while (true) {
            String input = readLine(prompt);
            try {
                return Integer.parseInt(input);
            } catch (NumberFormatException ex) {
                System.out.println("  [!] Vui long nhap so nguyen hop le.");
            }
        }
    }

    public int readOptionalIntKeep(String prompt, int currentValue) {
        while (true) {
            String input = readLine(prompt + " [Enter de giu " + currentValue + "]: ");
            if (input.isEmpty()) {
                return currentValue;
            }
            try {
                return Integer.parseInt(input);
            } catch (NumberFormatException ex) {
                System.out.println("  [!] Vui long nhap so nguyen hop le.");
            }
        }
    }

    public long readLong(String prompt) {
        while (true) {
            String input = readLine(prompt);
            try {
                return Long.parseLong(input);
            } catch (NumberFormatException ex) {
                System.out.println("  [!] Vui long nhap so nguyen hop le.");
            }
        }
    }

    public long readOptionalLongKeep(String prompt, long currentValue) {
        while (true) {
            String input = readLine(prompt + " [Enter de giu " + currentValue + "]: ");
            if (input.isEmpty()) {
                return currentValue;
            }
            try {
                return Long.parseLong(input);
            } catch (NumberFormatException ex) {
                System.out.println("  [!] Vui long nhap so nguyen hop le.");
            }
        }
    }

    public Language readLanguage(String prompt) {
        while (true) {
            String input = readLine(prompt + " (1. Tieng Anh | 2. Tieng Nhat | 3. Tieng Han): ");
            try {
                return Language.fromText(input);
            } catch (ValidationException ex) {
                System.out.println("  [!] " + ex.getMessage());
            }
        }
    }

    public Language readOptionalLanguageKeep(String prompt, Language currentValue) {
        while (true) {
            String input = readLine(prompt + " (1. Tieng Anh | 2. Tieng Nhat | 3. Tieng Han) [Enter de giu '"
                    + currentValue.getDisplayName() + "']: ");
            if (input.isEmpty()) {
                return currentValue;
            }
            try {
                return Language.fromText(input);
            } catch (ValidationException ex) {
                System.out.println("  [!] " + ex.getMessage());
            }
        }
    }

    public int readLevel(Language language) {
        printLevelOptions(language);
        while (true) {
            String input = readLine("Chon trinh do cho " + language.getDisplayName()
                    + " (1.." + language.getMaxLevel() + " hoac ma trinh do): ");
            try {
                return language.parseLevel(input);
            } catch (ValidationException ex) {
                System.out.println("  [!] " + ex.getMessage());
            }
        }
    }

    public int readOptionalLevelKeep(Language language, int currentLevel) {
        printLevelOptions(language);
        boolean canKeep = language.isValidLevel(currentLevel);
        while (true) {
            String prompt = canKeep
                    ? "Chon trinh do cho " + language.getDisplayName()
                    + " [Enter de giu " + currentLevel + " - " + language.getLevelLabel(currentLevel) + "]: "
                    : "Chon trinh do moi cho " + language.getDisplayName()
                    + " (1.." + language.getMaxLevel() + ", bat buoc vi level cu khong phu hop): ";
            String input = readLine(prompt);
            if (input.isEmpty() && canKeep) {
                return currentLevel;
            }
            try {
                return language.parseLevel(input);
            } catch (ValidationException ex) {
                System.out.println("  [!] " + ex.getMessage());
            }
        }
    }

    private static void printLevelOptions(Language language) {
        System.out.println("  Danh sach trinh do (" + language.getDisplayName() + "):");
        java.util.List<String> labels = language.getLevelLabels();
        for (int i = 0; i < labels.size(); i++) {
            System.out.println("    " + (i + 1) + ". " + labels.get(i));
        }
    }

    public TargetAudience readAudience(String prompt) {
        while (true) {
            String input = readLine(prompt + " (1. Nguoi di lam | 2. Sinh vien | 3. Thieu nhi): ");
            try {
                return TargetAudience.fromText(input);
            } catch (ValidationException ex) {
                System.out.println("  [!] " + ex.getMessage());
            }
        }
    }

    public TargetAudience readOptionalAudienceKeep(String prompt, TargetAudience currentValue) {
        while (true) {
            String input = readLine(prompt + " (1. Nguoi di lam | 2. Sinh vien | 3. Thieu nhi) [Enter de giu '"
                    + currentValue.getDisplayName() + "']: ");
            if (input.isEmpty()) {
                return currentValue;
            }
            try {
                return TargetAudience.fromText(input);
            } catch (ValidationException ex) {
                System.out.println("  [!] " + ex.getMessage());
            }
        }
    }

    public CourseSchedule readSchedule(CenterPolicy policy) {
        EnumSet<DayOfWeek> days;
        while (true) {
            String daysText = readLine("  Thu hoc (VD: T2, T4, T6 hoac CN): ");
            try {
                days = CourseSchedule.parseStudyDays(daysText);
                break;
            } catch (ValidationException ex) {
                System.out.println("  [!] " + ex.getMessage());
            }
        }

        LocalDate startDate;
        while (true) {
            String dateText = readLine("  Ngay khai giang (dd/MM/yyyy, VD 15/05/2026): ");
            try {
                startDate = CourseSchedule.parseStartDate(dateText, policy);
                break;
            } catch (ValidationException ex) {
                System.out.println("  [!] " + ex.getMessage());
            }
        }

        LocalTime startTime;
        while (true) {
            String timeText = readLine("  Gio hoc (HH:mm, VD 18:30): ");
            try {
                startTime = CourseSchedule.parseStartTime(timeText);
                break;
            } catch (ValidationException ex) {
                System.out.println("  [!] " + ex.getMessage());
            }
        }

        return new CourseSchedule(days, startDate, startTime, policy);
    }

    public CourseSchedule readOptionalScheduleKeep(CourseSchedule current, CenterPolicy policy) {
        EnumSet<DayOfWeek> days;
        while (true) {
            String daysText = readLine("  Thu hoc [Enter de giu '" + current.formatStudyDays() + "']: ");
            if (daysText.isEmpty()) {
                days = current.getStudyDays();
                break;
            }
            try {
                days = CourseSchedule.parseStudyDays(daysText);
                break;
            } catch (ValidationException ex) {
                System.out.println("  [!] " + ex.getMessage());
            }
        }

        LocalDate startDate;
        while (true) {
            String dateText = readLine("  Ngay khai giang [Enter de giu '" + current.formatStartDate() + "']: ");
            if (dateText.isEmpty()) {
                startDate = current.getStartDate();
                break;
            }
            try {
                startDate = CourseSchedule.parseStartDate(dateText, policy);
                break;
            } catch (ValidationException ex) {
                System.out.println("  [!] " + ex.getMessage());
            }
        }

        LocalTime startTime;
        while (true) {
            String timeText = readLine("  Gio hoc [Enter de giu '" + current.formatStartTime() + "']: ");
            if (timeText.isEmpty()) {
                startTime = current.getStartTime();
                break;
            }
            try {
                startTime = CourseSchedule.parseStartTime(timeText);
                break;
            } catch (ValidationException ex) {
                System.out.println("  [!] " + ex.getMessage());
            }
        }

        return new CourseSchedule(days, startDate, startTime, policy);
    }

    public boolean confirm(String prompt) {
        String answer = readLine(prompt + " (y/n): ");
        return "y".equalsIgnoreCase(answer) || "yes".equalsIgnoreCase(answer) || "co".equalsIgnoreCase(answer);
    }
}

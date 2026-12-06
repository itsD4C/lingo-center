package com.lingo.ui;

import com.lingo.model.Course;
import com.lingo.model.Student;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

/**
 * Formats Course and Student collections as clean console tables.
 */
public final class ConsoleTablePrinter {
    private static final NumberFormat VN_NUMBER = NumberFormat.getInstance(new Locale("vi", "VN"));

    private ConsoleTablePrinter() {
    }

    public static void printCourses(List<Course> courses, int maxCoursesLimit) {
        if (courses.isEmpty()) {
            System.out.println("(Danh sach khoa hoc trong)");
            return;
        }
        String line = "------------------------------------------------------------------------------------------------------------------------------------";
        System.out.println(line);
        System.out.printf("%-7s | %-24s | %-11s | %-9s | %-5s | %-5s | %-8s | %-12s | %-5s | %-32s%n",
                "MaKhoa", "Ten khoa hoc", "Ngon ngu", "TrinhDo", "Buoi", "Phut", "TongGio", "Hoc phi", "MaxSV", "Lich hoc");
        System.out.println(line);
        for (Course c : courses) {
            System.out.printf("%-7s | %-24s | %-11s | %-9s | %-5d | %-5d | %-8.2f | %-12s | %-5d | %-32s%n",
                    c.getCourseCode(),
                    truncate(c.getCourseName(), 24),
                    c.getLanguage().getDisplayName(),
                    c.getLevel() + "-" + c.getLevelCode(),
                    c.getTotalSessions(),
                    c.getMinutesPerSession(),
                    c.getTotalHours(),
                    VN_NUMBER.format(c.getTuitionFee()),
                    c.getMaxStudents(),
                    truncate(c.getSchedule().formatSummary(c.getMinutesPerSession()), 32));
        }
        System.out.println(line);
        System.out.println("Hien thi: " + courses.size() + " khoa hoc (Gioi han trung tam: " + maxCoursesLimit + ")");
    }

    public static void printCourseDetail(Course c) {
        System.out.println("--- CHI TIET KHOA HOC ---");
        System.out.println("  Ma khoa hoc   : " + c.getCourseCode());
        System.out.println("  Ten khoa hoc  : " + c.getCourseName());
        System.out.println("  Ngon ngu      : " + c.getLanguage().getDisplayName());
        System.out.println("  Trinh do (Lv) : " + c.getLevel() + " - " + c.getLevelLabel());
        System.out.println("  So buoi hoc   : " + c.getTotalSessions());
        System.out.println("  Thoi luong    : " + c.getMinutesPerSession() + " phut/buoi");
        System.out.printf("  Tong gio hoc  : %.2f gio%n", c.getTotalHours());
        System.out.println("  Hoc phi       : " + VN_NUMBER.format(c.getTuitionFee()) + " VND");
        System.out.println("  Si so toi da  : " + c.getMaxStudents() + " hoc vien");
        System.out.println("  Lich hoc      : " + c.getSchedule().formatSummary(c.getMinutesPerSession()));
    }

    public static void printStudents(List<Student> students, int activeCount, int totalProfilesCreated) {
        if (students.isEmpty()) {
            System.out.println("(Danh sach hoc vien trong)");
            System.out.println("Thong ke ho so: Dang co " + activeCount + " | Tong ho so da tao: " + totalProfilesCreated);
            return;
        }
        String line = "----------------------------------------------------------------------------------------------------------";
        System.out.println(line);
        System.out.printf("%-9s | %-24s | %-8s | %-12s | %-14s | %-28s%n",
                "MaHV", "Ho ten", "NamSinh", "So DT", "Doi tuong", "Ghi chu");
        System.out.println(line);
        for (Student s : students) {
            System.out.printf("%-9s | %-24s | %-8d | %-12s | %-14s | %-28s%n",
                    s.getStudentId(),
                    truncate(s.getFullName(), 24),
                    s.getBirthYear(),
                    s.getPhoneNumber(),
                    s.getAudience().getDisplayName(),
                    truncate(s.getNote(), 28));
        }
        System.out.println(line);
        System.out.println("Hien thi: " + students.size() + " | Dang co: " + activeCount
                + " | Tong ho so da tao trong he thong: " + totalProfilesCreated);
    }

    public static void printStudentDetail(Student s) {
        System.out.println("--- CHI TIET HOC VIEN ---");
        System.out.println("  Ma hoc vien : " + s.getStudentId());
        System.out.println("  Ho ten      : " + s.getFullName());
        System.out.println("  Nam sinh    : " + s.getBirthYear());
        System.out.println("  Dien thoai  : " + s.getPhoneNumber());
        System.out.println("  Doi tuong   : " + s.getAudience().getDisplayName());
        System.out.println("  Ghi chu     : " + (s.getNote().isEmpty() ? "(khong co)" : s.getNote()));
    }

    private static String truncate(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        if (text.length() <= maxLen) {
            return text;
        }
        return text.substring(0, Math.max(0, maxLen - 3)) + "...";
    }
}

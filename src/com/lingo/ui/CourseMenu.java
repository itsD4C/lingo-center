package com.lingo.ui;

import com.lingo.config.CenterPolicy;
import com.lingo.exception.LingoException;
import com.lingo.model.Course;
import com.lingo.model.CourseSchedule;
import com.lingo.model.Language;
import com.lingo.service.CourseService;

import java.util.Comparator;
import java.util.List;

/**
 * Interactive console menu for managing courses, schedules, and total course hours.
 */
public class CourseMenu {
    private final CourseService courseService;
    private final InputHelper input;

    public CourseMenu(CourseService courseService, InputHelper input) {
        this.courseService = courseService;
        this.input = input;
    }

    public void show() {
        while (true) {
            System.out.println("\n===== QUAN LY KHOA HOC (Hien co: " + courseService.count()
                    + "/" + courseService.getPolicy().getMaxTotalCourses() + ") =====");
            System.out.println("1. Xem danh sach khoa hoc");
            System.out.println("2. Them khoa hoc moi");
            System.out.println("3. Tim kiem khoa hoc");
            System.out.println("4. Sap xep danh sach khoa hoc");
            System.out.println("5. Xem chi tiet & Tong so gio hoc");
            System.out.println("6. Sua thong tin khoa hoc");
            System.out.println("7. Xoa khoa hoc");
            System.out.println("0. Quay lai menu chinh");

            String choice = input.readLine("Chon chuc nang: ");
            try {
                switch (choice) {
                    case "1":
                        listCourses();
                        break;
                    case "2":
                        addCourse();
                        break;
                    case "3":
                        searchCourses();
                        break;
                    case "4":
                        sortCourses();
                        break;
                    case "5":
                        viewDetailAndHours();
                        break;
                    case "6":
                        updateCourse();
                        break;
                    case "7":
                        deleteCourse();
                        break;
                    case "0":
                        return;
                    default:
                        System.out.println("  [!] Lua chon khong hop le.");
                }
            } catch (LingoException ex) {
                System.out.println("  [LOI] " + ex.getMessage());
            }
        }
    }

    private void listCourses() {
        ConsoleTablePrinter.printCourses(
                courseService.findAll(),
                courseService.getPolicy().getMaxTotalCourses()
        );
    }

    private void addCourse() {
        CenterPolicy policy = courseService.getPolicy();
        String code = input.readRequiredString("Ma khoa hoc (toi da " + policy.getMaxCourseCodeLength() + " ky tu): ");
        String name = input.readRequiredString("Ten khoa hoc: ");
        Language language = input.readLanguage("Ngon ngu");
        int level = input.readLevel(language);
        int sessions = input.readInt("So buoi hoc (>= 1): ");
        int minutes = input.readInt("So phut moi buoi ("
                + policy.getMinMinutesPerSession() + ".." + policy.getMaxMinutesPerSession() + "): ");
        long tuition = input.readLong("Hoc phi (0.." + policy.getMaxTuitionFee() + " VND): ");
        int maxStudents = input.readInt("Si so toi da ("
                + policy.getMinStudentsPerCourse() + ".." + policy.getMaxStudentsPerCourse() + "): ");
        System.out.println("Nhap lich hoc cho khoa hoc:");
        CourseSchedule schedule = input.readSchedule(policy);

        Course course = new Course(
                code, name, language, level, sessions,
                minutes, tuition, maxStudents, schedule, policy
        );
        courseService.addCourse(course);
        System.out.printf("  [+] Da them khoa hoc %s thanh cong! Tong gio hoc: %.2f gio.%n",
                course.getCourseCode(), course.getTotalHours());
    }

    private void searchCourses() {
        String keyword = input.readLine("Tu khoa (Ma hoac Ten khoa, Enter bo qua): ");
        String langRaw = input.readLine("Loc Ngon ngu (1. Anh | 2. Nhat | 3. Han, Enter bo qua): ");
        Language lang = langRaw.isEmpty() ? null : Language.fromText(langRaw);
        Integer level = null;
        if (lang != null) {
            String levelRaw = input.readLine("Loc Trinh do (1.." + lang.getMaxLevel()
                    + ": " + String.join(", ", lang.getLevelCodes()) + ", Enter bo qua): ");
            level = levelRaw.isEmpty() ? null : lang.parseLevel(levelRaw);
        } else {
            String levelRaw = input.readLine("Loc Trinh do (1..6, Enter bo qua): ");
            level = levelRaw.isEmpty() ? null : Integer.parseInt(levelRaw);
        }

        List<Course> results = courseService.search(keyword, lang, level);
        ConsoleTablePrinter.printCourses(results, courseService.getPolicy().getMaxTotalCourses());
    }

    private void sortCourses() {
        System.out.println("Tieu chi sap xep:");
        System.out.println("1. Theo Ma khoa hoc (A-Z)");
        System.out.println("2. Theo Hoc phi (Tang dan)");
        System.out.println("3. Theo Tong so gio hoc (Giam dan)");
        System.out.println("4. Theo Trinh do (Tang dan)");
        System.out.println("5. Theo Ngay khai giang (Som nhat)");

        String opt = input.readLine("Chon: ");
        Comparator<Course> comparator;
        switch (opt) {
            case "1":
                comparator = Comparator.comparing(Course::getCourseCode);
                break;
            case "2":
                comparator = Comparator.comparingLong(Course::getTuitionFee);
                break;
            case "3":
                comparator = Comparator.comparingDouble(Course::getTotalHours).reversed();
                break;
            case "4":
                comparator = Comparator.comparingInt(Course::getLevel).thenComparing(Course::getCourseCode);
                break;
            case "5":
                comparator = Comparator.comparing(c -> c.getSchedule().getStartDate());
                break;
            default:
                System.out.println("  [!] Lua chon khong hop le.");
                return;
        }
        ConsoleTablePrinter.printCourses(
                courseService.listSorted(comparator),
                courseService.getPolicy().getMaxTotalCourses()
        );
    }

    private void viewDetailAndHours() {
        String code = input.readRequiredString("Nhap ma khoa hoc: ");
        Course course = courseService.findByCode(code)
                .orElseThrow(() -> new LingoException("Khong tim thay khoa hoc co ma: " + code));
        ConsoleTablePrinter.printCourseDetail(course);
    }

    private void updateCourse() {
        CenterPolicy policy = courseService.getPolicy();
        String code = input.readRequiredString("Nhap ma khoa hoc can sua: ");
        Course existing = courseService.findByCode(code)
                .orElseThrow(() -> new LingoException("Khong tim thay khoa hoc co ma: " + code));

        ConsoleTablePrinter.printCourseDetail(existing);
        String name = input.readOptionalKeep("Ten khoa hoc", existing.getCourseName());
        Language language = input.readOptionalLanguageKeep("Ngon ngu", existing.getLanguage());
        int level = input.readOptionalLevelKeep(language, existing.getLevel());
        int sessions = input.readOptionalIntKeep("So buoi hoc", existing.getTotalSessions());
        int minutes = input.readOptionalIntKeep("So phut/buoi", existing.getMinutesPerSession());
        long tuition = input.readOptionalLongKeep("Hoc phi", existing.getTuitionFee());
        int maxStudents = input.readOptionalIntKeep("Si so toi da", existing.getMaxStudents());
        System.out.println("Cap nhat lich hoc (nhan Enter o moi dong de giu cu):");
        CourseSchedule schedule = input.readOptionalScheduleKeep(existing.getSchedule(), policy);

        Course updated = courseService.updateCourse(
                existing.getCourseCode(), name, language, level, sessions,
                minutes, tuition, maxStudents, schedule
        );
        System.out.println("  [+] Da cap nhat khoa hoc " + updated.getCourseCode() + " va ghi audit log.");
    }

    private void deleteCourse() {
        String code = input.readRequiredString("Nhap ma khoa hoc can xoa: ");
        Course existing = courseService.findByCode(code)
                .orElseThrow(() -> new LingoException("Khong tim thay khoa hoc co ma: " + code));
        ConsoleTablePrinter.printCourseDetail(existing);
        if (input.confirm("Ban chac chan muon xoa khoa hoc nay?")) {
            courseService.deleteCourse(existing.getCourseCode());
            System.out.println("  [+] Da xoa khoa hoc " + existing.getCourseCode() + ".");
        } else {
            System.out.println("  [-] Da huy thao tac xoa.");
        }
    }
}

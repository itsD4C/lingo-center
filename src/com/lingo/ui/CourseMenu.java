package com.lingo.ui;

import com.lingo.config.CenterPolicy;
import com.lingo.exception.LingoException;
import com.lingo.model.Course;
import com.lingo.model.CourseSchedule;
import com.lingo.model.Language;
import com.lingo.model.Student;
import com.lingo.model.TargetAudience;
import com.lingo.service.CourseService;
import com.lingo.service.EnrollmentService;
import com.lingo.service.StudentService;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Interactive console menu for managing courses, schedules, total course hours, and enrolled students.
 */
public class CourseMenu {
    private final CourseService courseService;
    private final StudentService studentService;
    private final EnrollmentService enrollmentService;
    private final InputHelper input;

    public CourseMenu(
            CourseService courseService,
            StudentService studentService,
            EnrollmentService enrollmentService,
            InputHelper input) {
        this.courseService = courseService;
        this.studentService = studentService;
        this.enrollmentService = enrollmentService;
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
            System.out.println("8. Quan ly hoc vien trong khoa hoc (Xem / Them / Go)");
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
                    case "8":
                        manageCourseStudents();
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

        System.out.println("\n--- BUOC 2: CHON HOC VIEN MO LOP (toi thieu 1 hoc vien) ---");
        List<Student> existingStudents = studentService.listSorted(Student.BY_ID_ASC);
        List<String> initialStudentIds = new ArrayList<>();
        if (existingStudents.isEmpty()) {
            System.out.println("  [!] Chua co hoc vien nao trong he thong. Vui long tao 1 hoc vien dau tien:");
            String fullName = input.readRequiredString("  Ho ten hoc vien: ");
            int birthYear = input.readInt("  Nam sinh: ");
            String phone = input.readRequiredString("  So dien thoai (10 so VN): ");
            TargetAudience audience = input.readAudience("  Doi tuong");
            String note = input.readLine("  Ghi chu (Enter bo qua): ");
            Student created = studentService.createStudentManually(fullName, birthYear, phone, audience, note);
            initialStudentIds.add(created.getStudentId());
        } else {
            int previewLimit = Math.min(20, existingStudents.size());
            System.out.println("  Danh sach hoc vien hien co (" + existingStudents.size() + " HV):");
            for (int i = 0; i < previewLimit; i++) {
                Student s = existingStudents.get(i);
                System.out.println("    - " + s.getStudentId() + " | " + s.getFullName() + " (" + s.getPhoneNumber() + ")");
            }
            String rawIds = input.readRequiredString(
                    "Nhap ma hoc vien tham gia (cach nhau boi dau phay, VD HV0001, HV0002): "
            );
            for (String token : rawIds.split("[,;\\s]+")) {
                if (!token.trim().isEmpty()) {
                    initialStudentIds.add(token.trim());
                }
            }
        }

        enrollmentService.createCourseWithInitialStudents(course, initialStudentIds);
        System.out.printf("  [+] Da them khoa hoc %s (%d HV) thanh cong! Tong gio hoc: %.2f gio.%n",
                course.getCourseCode(), initialStudentIds.size(), course.getTotalHours());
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
            int removedEnrollments = enrollmentService.removeAllByCourse(existing.getCourseCode());
            courseService.deleteCourse(existing.getCourseCode());
            System.out.println("  [+] Da xoa khoa hoc " + existing.getCourseCode()
                    + (removedEnrollments > 0 ? " (va huy " + removedEnrollments + " luot ghi danh)." : "."));
        } else {
            System.out.println("  [-] Da huy thao tac xoa.");
        }
    }

    private void manageCourseStudents() {
        String code = input.readRequiredString("Nhap ma khoa hoc can quan ly hoc vien: ");
        Course course = courseService.findByCode(code)
                .orElseThrow(() -> new LingoException("Khong tim thay khoa hoc co ma: " + code));

        while (true) {
            List<Student> enrolled = enrollmentService.findStudentsInCourse(course.getCourseCode());
            System.out.println("\n--- KHOA " + course.getCourseCode() + ": " + course.getCourseName()
                    + " (Si so: " + enrolled.size() + "/" + course.getMaxStudents() + ") ---");
            if (enrolled.isEmpty()) {
                System.out.println("  (Chua co hoc vien nao dang ky khoa nay)");
            } else {
                for (Student s : enrolled) {
                    System.out.println("  - " + s.getStudentId() + " | " + s.getFullName()
                            + " | " + s.getPhoneNumber() + " | " + s.getAudience().getDisplayName());
                }
            }
            System.out.println("1. Them hoc vien vao khoa hoc");
            System.out.println("2. Go hoc vien khoi khoa hoc");
            System.out.println("0. Quay lai");

            String opt = input.readLine("Chon: ");
            try {
                if ("1".equals(opt)) {
                    String sid = input.readRequiredString("Nhap ma hoc vien can them (VD HV0001): ");
                    enrollmentService.enroll(course.getCourseCode(), sid);
                    System.out.println("  [+] Da them hoc vien " + sid.toUpperCase() + " vao khoa " + course.getCourseCode());
                } else if ("2".equals(opt)) {
                    String sid = input.readRequiredString("Nhap ma hoc vien can go: ");
                    enrollmentService.unenroll(course.getCourseCode(), sid);
                    System.out.println("  [+] Da go hoc vien " + sid.toUpperCase() + " khoi khoa " + course.getCourseCode());
                } else if ("0".equals(opt)) {
                    return;
                } else {
                    System.out.println("  [!] Lua chon khong hop le.");
                }
            } catch (LingoException ex) {
                System.out.println("  [LOI] " + ex.getMessage());
            }
        }
    }
}

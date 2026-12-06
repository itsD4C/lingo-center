package com.lingo.ui;

import com.lingo.exception.LingoException;
import com.lingo.model.Course;
import com.lingo.model.Student;
import com.lingo.model.TargetAudience;
import com.lingo.service.CourseService;
import com.lingo.service.EnrollmentService;
import com.lingo.service.StudentService;

import java.util.Comparator;
import java.util.List;

/**
 * Interactive console menu for managing students, cumulative profile statistics, and course enrollments.
 */
public class StudentMenu {
    private final StudentService studentService;
    private final CourseService courseService;
    private final EnrollmentService enrollmentService;
    private final InputHelper input;

    public StudentMenu(
            StudentService studentService,
            CourseService courseService,
            EnrollmentService enrollmentService,
            InputHelper input) {
        this.studentService = studentService;
        this.courseService = courseService;
        this.enrollmentService = enrollmentService;
        this.input = input;
    }

    public void show() {
        while (true) {
            System.out.println("\n===== QUAN LY HOC VIEN (Dang co: " + studentService.countActiveStudents()
                    + " | Tong ho so da tao: " + studentService.getTotalProfilesCreated() + ") =====");
            System.out.println("1. Xem danh sach hoc vien");
            System.out.println("2. Them hoc vien moi (tu sinh ma HVxxxx)");
            System.out.println("3. Tim kiem hoc vien");
            System.out.println("4. Sap xep danh sach hoc vien");
            System.out.println("5. Sua thong tin hoc vien");
            System.out.println("6. Xoa hoc vien");
            System.out.println("7. Xem cac khoa dang hoc & Dang ky them khoa");
            System.out.println("0. Quay lai menu chinh");

            String choice = input.readLine("Chon chuc nang: ");
            try {
                switch (choice) {
                    case "1":
                        listStudents();
                        break;
                    case "2":
                        addStudentManually();
                        break;
                    case "3":
                        searchStudents();
                        break;
                    case "4":
                        sortStudents();
                        break;
                    case "5":
                        updateStudent();
                        break;
                    case "6":
                        deleteStudent();
                        break;
                    case "7":
                        manageStudentCourses();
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

    private void listStudents() {
        ConsoleTablePrinter.printStudents(
                studentService.findAll(),
                studentService.countActiveStudents(),
                studentService.getTotalProfilesCreated()
        );
    }

    private void addStudentManually() {
        String fullName = input.readRequiredString("Ho ten hoc vien: ");
        int birthYear = input.readInt("Nam sinh (VD: 2003): ");
        String phone = input.readRequiredString("So dien thoai (10 so VN, VD 0912345678): ");
        TargetAudience audience = input.readAudience("Doi tuong");
        String note = input.readLine("Ghi chu rieng (toi da "
                + studentService.getPolicy().getMaxNoteLength() + " ky tu, Enter de bo qua): ");

        Student created = studentService.createStudentManually(fullName, birthYear, phone, audience, note);
        System.out.println("  [+] Da tao ho so hoc vien thanh cong! Ma HV: " + created.getStudentId()
                + " | Tong ho so da tao: " + studentService.getTotalProfilesCreated());
    }

    private void searchStudents() {
        String keyword = input.readLine("Tu khoa (Ma HV, Ho ten hoac SDT, Enter bo qua): ");
        String audienceRaw = input.readLine("Loc Doi tuong (1. Nguoi di lam | 2. Sinh vien | 3. Thieu nhi, Enter bo qua): ");
        TargetAudience audience = audienceRaw.isEmpty() ? null : TargetAudience.fromText(audienceRaw);

        List<Student> results = studentService.search(keyword, audience);
        ConsoleTablePrinter.printStudents(
                results,
                studentService.countActiveStudents(),
                studentService.getTotalProfilesCreated()
        );
    }

    private void sortStudents() {
        System.out.println("Tieu chi sap xep:");
        System.out.println("1. Theo Ma HV (A-Z)");
        System.out.println("2. Theo Ho ten (A-Z)");
        System.out.println("3. Theo Nam sinh (Tang dan)");

        String opt = input.readLine("Chon: ");
        Comparator<Student> comparator;
        switch (opt) {
            case "1":
                comparator = Student.BY_ID_ASC;
                break;
            case "2":
                comparator = Comparator.comparing(Student::getFullName, String.CASE_INSENSITIVE_ORDER);
                break;
            case "3":
                comparator = Comparator.comparingInt(Student::getBirthYear).thenComparing(Student::getStudentId);
                break;
            default:
                System.out.println("  [!] Lua chon khong hop le.");
                return;
        }
        ConsoleTablePrinter.printStudents(
                studentService.listSorted(comparator),
                studentService.countActiveStudents(),
                studentService.getTotalProfilesCreated()
        );
    }

    private void updateStudent() {
        String id = input.readRequiredString("Nhap ma hoc vien can sua (VD HV0001): ");
        Student existing = studentService.findById(id)
                .orElseThrow(() -> new LingoException("Khong tim thay hoc vien co ma: " + id));

        ConsoleTablePrinter.printStudentDetail(existing);
        String fullName = input.readOptionalKeep("Ho ten", existing.getFullName());
        int birthYear = input.readOptionalIntKeep("Nam sinh", existing.getBirthYear());
        String phone = input.readOptionalKeep("So dien thoai", existing.getPhoneNumber());
        TargetAudience audience = input.readOptionalAudienceKeep("Doi tuong", existing.getAudience());
        String noteInput = input.readLine("Ghi chu [Enter de giu '" + existing.getNote()
                + "', nhap '-' de xoa ghi chu]: ");
        String note = "-".equals(noteInput) ? "" : (noteInput.isEmpty() ? existing.getNote() : noteInput);

        Student updated = studentService.updateStudent(
                existing.getStudentId(), fullName, birthYear, phone, audience, note
        );
        System.out.println("  [+] Da cap nhat hoc vien " + updated.getStudentId() + " va ghi audit log.");
    }

    private void deleteStudent() {
        String id = input.readRequiredString("Nhap ma hoc vien can xoa: ");
        Student existing = studentService.findById(id)
                .orElseThrow(() -> new LingoException("Khong tim thay hoc vien co ma: " + id));
        ConsoleTablePrinter.printStudentDetail(existing);
        if (input.confirm("Ban chac chan muon xoa hoc vien nay?")) {
            int removedEnrollments = enrollmentService.removeAllByStudent(existing.getStudentId());
            studentService.deleteStudent(existing.getStudentId());
            System.out.println("  [+] Da xoa hoc vien " + existing.getStudentId()
                    + (removedEnrollments > 0 ? " (va huy " + removedEnrollments + " luot ghi danh)." : ".")
                    + " Tong ho so da tao van la: " + studentService.getTotalProfilesCreated());
        } else {
            System.out.println("  [-] Da huy thao tac xoa.");
        }
    }

    private void manageStudentCourses() {
        String id = input.readRequiredString("Nhap ma hoc vien can xem khoa hoc (VD HV0001): ");
        Student student = studentService.findById(id)
                .orElseThrow(() -> new LingoException("Khong tim thay hoc vien co ma: " + id));

        while (true) {
            List<Course> courses = enrollmentService.findCoursesOfStudent(student.getStudentId());
            System.out.println("\n--- HOC VIEN " + student.getStudentId() + ": " + student.getFullName()
                    + " (Dang hoc " + courses.size() + " khoa) ---");
            if (courses.isEmpty()) {
                System.out.println("  (Hoc vien chua dang ky khoa hoc nao)");
            } else {
                for (Course c : courses) {
                    System.out.println("  - " + c.getCourseCode() + " | " + c.getCourseName()
                            + " (" + c.getLanguage().getDisplayName() + " " + c.getLevelCode() + ")"
                            + " | Lich: " + c.getSchedule().formatSummary(c.getMinutesPerSession()));
                }
            }
            System.out.println("1. Dang ky them khoa hoc cho hoc vien");
            System.out.println("2. Huy dang ky mot khoa hoc");
            System.out.println("0. Quay lai");

            String opt = input.readLine("Chon: ");
            try {
                if ("1".equals(opt)) {
                    List<Course> allCourses = courseService.findAll();
                    for (Course c : allCourses) {
                        int count = enrollmentService.countStudentsInCourse(c.getCourseCode());
                        System.out.println("    * " + c.getCourseCode() + " | " + c.getCourseName()
                                + " (" + count + "/" + c.getMaxStudents() + " HV) | "
                                + c.getSchedule().formatSummary(c.getMinutesPerSession()));
                    }
                    String code = input.readRequiredString("Nhap ma khoa hoc muon dang ky: ");
                    enrollmentService.enroll(code, student.getStudentId());
                    System.out.println("  [+] Da dang ky thanh cong khoa " + code.toUpperCase()
                            + " cho hoc vien " + student.getStudentId());
                } else if ("2".equals(opt)) {
                    String code = input.readRequiredString("Nhap ma khoa hoc muon huy: ");
                    enrollmentService.unenroll(code, student.getStudentId());
                    System.out.println("  [+] Da huy dang ky khoa " + code.toUpperCase());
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

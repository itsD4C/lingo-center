package com.lingo.ui;

import com.lingo.logging.AuditLogger;
import com.lingo.service.CourseService;
import com.lingo.service.EnrollmentService;
import com.lingo.service.StudentService;

import java.util.List;

/**
 * Root CLI menu coordinator for Lingo Language Center Management System (Phase 1).
 */
public class ConsoleApp {
    private final CourseService courseService;
    private final StudentService studentService;
    private final EnrollmentService enrollmentService;
    private final AuditLogger auditLogger;
    private final CourseMenu courseMenu;
    private final StudentMenu studentMenu;
    private final ImportMenu importMenu;
    private final InputHelper input;

    public ConsoleApp(
            CourseService courseService,
            StudentService studentService,
            EnrollmentService enrollmentService,
            AuditLogger auditLogger,
            CourseMenu courseMenu,
            StudentMenu studentMenu,
            ImportMenu importMenu,
            InputHelper input) {
        this.courseService = courseService;
        this.studentService = studentService;
        this.enrollmentService = enrollmentService;
        this.auditLogger = auditLogger;
        this.courseMenu = courseMenu;
        this.studentMenu = studentMenu;
        this.importMenu = importMenu;
        this.input = input;
    }

    public void run() {
        while (true) {
            System.out.println("\n=======================================================");
            System.out.println("  HE THONG QUAN LY TRUNG TAM NGOAI NGU LINGO (GD 1)");
            System.out.println("=======================================================");
            System.out.println("1. Quan ly Khoa hoc");
            System.out.println("2. Quan ly Hoc vien");
            System.out.println("3. Import du lieu tu Excel (.xlsx) / CSV");
            System.out.println("4. Thong ke tong quan");
            System.out.println("5. Xem nhat ky thay doi (logs/audit.log)");
            System.out.println("6. Xoa toan bo nhat ky thay doi (giai phong dung luong)");
            System.out.println("0. Thoat chuong trinh");

            String choice = input.readLine("Chon chuc nang: ");
            switch (choice) {
                case "1":
                    courseMenu.show();
                    break;
                case "2":
                    studentMenu.show();
                    break;
                case "3":
                    importMenu.show();
                    break;
                case "4":
                    printOverview();
                    break;
                case "5":
                    printRecentLogs();
                    break;
                case "6":
                    clearAllLogs();
                    break;
                case "0":
                    System.out.println("Da luu du lieu an toan. Tam biet!");
                    return;
                default:
                    System.out.println("  [!] Lua chon khong hop le.");
            }
        }
    }

    private void printOverview() {
        System.out.println("\n--- THONG KE TONG QUAN TRUNG TAM LINGO ---");
        System.out.println("  So khoa hoc hien co      : " + courseService.count()
                + " / " + courseService.getPolicy().getMaxTotalCourses());
        System.out.println("  So hoc vien dang co      : " + studentService.countActiveStudents());
        System.out.println("  Tong ho so HV da duoc tao: " + studentService.getTotalProfilesCreated());
        System.out.println("  Tong luot ghi danh lop   : " + enrollmentService.countAllEnrollments());
    }

    private void printRecentLogs() {
        List<String> logs = auditLogger.readRecentLogs(20);
        System.out.println("\n--- NHAT KY THAY DOI GAN DAY (toi da 20 dong) ---");
        if (logs.isEmpty()) {
            System.out.println("  (Chua co ban ghi log nao)");
            return;
        }
        for (String line : logs) {
            System.out.println("  " + line);
        }
    }

    private void clearAllLogs() {
        if (input.confirm("Ban chac chan muon xoa toan bo nhat ky thay doi (logs/audit.log)?")) {
            int cleared = auditLogger.clearLogs();
            System.out.println("  [+] Da xoa toan bo " + cleared + " dong nhat ky thay doi.");
        } else {
            System.out.println("  [-] Da huy thao tac xoa nhat ky.");
        }
    }
}

package com.lingo.ui;

import com.lingo.exception.LingoException;
import com.lingo.importer.CourseImporter;
import com.lingo.importer.ImportReport;
import com.lingo.importer.StudentImporter;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Interactive console menu for importing courses and students from Excel (.xlsx) or CSV files.
 */
public class ImportMenu {
    private final CourseImporter courseImporter;
    private final StudentImporter studentImporter;
    private final InputHelper input;

    public ImportMenu(CourseImporter courseImporter, StudentImporter studentImporter, InputHelper input) {
        this.courseImporter = courseImporter;
        this.studentImporter = studentImporter;
        this.input = input;
    }

    public void show() {
        while (true) {
            System.out.println("\n===== IMPORT DU LIEU TU EXCEL (.xlsx) / CSV (.csv) =====");
            System.out.println("1. Import danh sach Khoa hoc");
            System.out.println("2. Import danh sach Hoc vien");
            System.out.println("3. Xem huong dan cau truc cot chuan");
            System.out.println("0. Quay lai menu chinh");

            String choice = input.readLine("Chon chuc nang: ");
            try {
                switch (choice) {
                    case "1":
                        runImportCourses();
                        break;
                    case "2":
                        runImportStudents();
                        break;
                    case "3":
                        printSchemaGuide();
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

    private void runImportCourses() {
        String pathText = input.readRequiredString(
                "Nhap duong dan file (.xlsx/.csv, VD sample-data/courses_sample.xlsx): ");
        Path path = Paths.get(pathText);
        ImportReport report = courseImporter.importFromFile(path);
        System.out.println();
        System.out.println(report.formatReport());
    }

    private void runImportStudents() {
        String pathText = input.readRequiredString(
                "Nhap duong dan file (.xlsx/.csv, VD sample-data/students_sample.xlsx): ");
        Path path = Paths.get(pathText);
        ImportReport report = studentImporter.importFromFile(path);
        System.out.println();
        System.out.println(report.formatReport());
    }

    private void printSchemaGuide() {
        System.out.println("--- CAU TRUC COT CHUAN (DONG 1 LA TIEU DE) ---");
        System.out.println("1) File Khoa hoc (11 cot):");
        System.out.println("   MaKhoa | TenKhoa | NgonNgu | TrinhDo | SoBuoi | SoPhutMoiBuoi | HocPhi | SiSoToiDa | ThuHoc | NgayKhaiGiang | GioHoc");
        System.out.println("   VD: EN101 | Giao tiep co ban | Tieng Anh | 1 | 24 | 90 | 3500000 | 20 | T2, T4, T6 | 15/05/2026 | 18:30");
        System.out.println("2) File Hoc vien (5-6 cot):");
        System.out.println("   MaHocVien | HoTen | NamSinh | SoDienThoai | DoiTuong | GhiChu (tuy chon)");
        System.out.println("   VD: HV0001 | Nguyen Van An | 2002 | 0912345678 | Sinh vien | Hoc buoi toi");
    }
}

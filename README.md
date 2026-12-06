# Lingo Language Center Management System

Hệ thống Quản lý Trung tâm Ngoại ngữ **Lingo** xây dựng theo kiến trúc hướng đối tượng (**OOP phân tầng DAG**), viết hoàn toàn bằng **Pure Java (tương thích JDK 8+, 0 thư viện ngoài)** kết hợp giao diện **Web Admin SPA** và **Console CLI** dùng chung một lõi nghiệp vụ và kho dữ liệu cục bộ.

---

## Tính năng Chính (Trích xuất từ Code Thực tế)

- **Hai giao diện đồng bộ (Dual UI):**
  - **Web Admin SPA (`WebMain` + `web/`):** Embedded HTTP Server (`127.0.0.1:8080`, tự fallback `8081`), 5 tab trực quan (*Tổng quan*, *Khóa học*, *Học viên*, *Import Excel/CSV*, *Nhật ký thay đổi*), chạy trên `SingleThreadExecutor` đảm bảo thread-safe.
  - **Console CLI (`Main` + `com.lingo.ui`):** Menu tương tác UTF-8 đầy đủ CRUD, tìm kiếm không dấu, sắp xếp, Enter-để-giữ-giá-trị-cũ khi cập nhật.
- **Quản lý Khóa học & Lịch học chặt chẽ (`Course` + `CourseSchedule`):**
  - Giới hạn tối đa **200 khóa học**, mã khóa duy nhất `1..6` ký tự (`A-Z`, `0-9`, `_`, `-`).
  - **Trình độ (Level) chọn theo danh sách chuẩn của từng ngôn ngữ:** Tiếng Anh (`A1..C2`, 1..6), Tiếng Nhật (`N5..N1`, 1..5), Tiếng Hàn (`TOPIK 1..6`, 1..6) — đồng bộ trên cả Web UI dropdown, Console CLI và Import Excel/CSV.
  - Ràng buộc `CenterPolicy`: thời lượng `45..180` phút/buổi, học phí `0..30.000.000` VNĐ, sĩ số `1..30` học viên, tự tính **tổng số giờ học** và **giờ kết thúc**.
  - Lịch học gồm Thứ (`T2..T7`, `CN`), Ngày khai giảng (`dd/MM/yyyy` chuẩn `ResolverStyle.STRICT` — tự chặn `31/04/2026`, `29/02/2025`), Giờ học (`HH:mm`).
- **Quản lý Học viên Quy mô 10.000+ (`Student` + `StudentIdGenerator`):**
  - Tự sinh mã nối tiếp `HV0001..HV9999` và tự mở rộng `HV10000+`.
  - Validate SĐT Việt Nam 10 chữ số (`03/05/07/08/09`), năm sinh (`1920 .. năm hiện tại - 3`), đối tượng (`Người đi làm`, `Sinh viên`, `Thiếu nhi`), ghi chú tối đa `200` ký tự.
  - Phân biệt rõ **Học viên đang có** vs **Tổng hồ sơ đã tạo** (`totalProfilesCreated` bền vững qua restart nhờ `MetadataStore`, không giảm khi xóa, không tăng sai khi import lỗi/reload).
  - **Phân trang phía server** (`20/50/100` dòng/trang) & sắp xếp số tự nhiên (`Student.BY_ID_ASC`).
- **Quản lý Ghi danh Nhiều–Nhiều (`Enrollment` — Association Class):**
  - Tách riêng lớp trung gian `Enrollment` (`data/enrollments.csv`), giữ `Course` và `Student` độc lập không phụ thuộc vòng.
  - **Tạo khóa học mới theo quy trình 2 bước (Web UI & CLI):** sau bước nhập thông tin/lịch khóa học, bắt buộc chọn **tối thiểu 1 học viên** (hỗ trợ tạo nhanh học viên ngay trong modal nếu hệ thống chưa có HV).
  - **Trang Khóa học:** hiển thị sĩ số thực tế (`enrolled/max HV`) và nút **Học viên** để xem danh sách, thêm học viên mới hoặc gỡ học viên khỏi lớp.
  - **Trang Học viên:** hiển thị trực tiếp các badge **Khóa học đang theo học** và nút **Khóa học** để xem chi tiết, đăng ký thêm khóa hoặc hủy đăng ký (tự động chặn đăng ký trùng, quá sĩ số `maxStudents`, hoặc **trùng lịch học** cùng Thứ & giao khung giờ).
- **Import Excel (`.xlsx`) & CSV (`.csv`) không cần thư viện ngoài:**
  - `XlsxFileReader` đọc trực tiếp OOXML bằng `ZipFile` + XML DOM chống XXE (hỗ trợ `sharedStrings`, `inlineStr`, serial ngày/giờ Excel).
  - Bỏ qua dòng lỗi mà không dừng tiến trình, xuất báo cáo chi tiết từng dòng (`ImportReport`).
- **Lưu trữ An toàn & Nhật ký Kiểm toán (`AuditLogger`):**
  - Ghi file CSV & `metadata.properties` theo cơ chế nguyên tử `.tmp -> ATOMIC_MOVE`.
  - Ghi mọi thao tác `ADD`, `UPDATE` (đầy đủ `BEFORE` / `AFTER`), `DELETE`, `IMPORT` vào `logs/audit.log`, hỗ trợ **Xóa toàn bộ log** (`DELETE /api/logs`, nút trên Web UI & menu CLI) để giải phóng dung lượng.

---

## Kiến trúc Tổng quan

```mermaid
flowchart LR
    classDef ui fill:#eff6ff,stroke:#2563eb,stroke-width:2px,color:#0f172a
    classDef core fill:#ecfdf5,stroke:#059669,stroke-width:2px,color:#0f172a
    classDef imp fill:#fffbeb,stroke:#d97706,stroke-width:2px,color:#0f172a
    classDef store fill:#f1f5f9,stroke:#475569,stroke-width:2px,color:#0f172a

    Web["Web SPA + LingoWebServer\n(WebMain :8080 | 18 REST APIs)"]
    Cli["Console CLI\n(Main | Course/Student/Import Menu)"]

    Svc["Service Layer\nCourseService | StudentService | EnrollmentService"]
    Imp["Importer Pipeline\nCourseImporter | StudentImporter\nXlsxFileReader | CsvFileReader"]
    Domain["Domain & Policy\nCourse | CourseSchedule | Student | Enrollment\nStudentIdGenerator | CenterPolicy"]
    Storage["Atomic CSV + Metadata + Audit Log\ndata/courses.csv | data/students.csv | data/enrollments.csv\ndata/metadata.properties | logs/audit.log"]

    Web --> Svc
    Web --> Imp
    Cli --> Svc
    Cli --> Imp
    Imp --> Svc
    Svc --> Domain
    Svc --> Storage

    class Web,Cli ui
    class Svc,Domain core
    class Imp imp
    class Storage store
```

> Xem đầy đủ **5 sơ đồ chi tiết** (System Architecture, OOP Class Diagram, Import Pipeline, REST API Sequence Diagram, Crash-Safe Storage Lifecycle) tại:
> - Markdown + Mermaid: [docs/architecture.md](docs/architecture.md)
> - Trình xem sơ đồ trực quan (hỗ trợ zoom & xuất SVG): [docs/diagrams.html](docs/diagrams.html)

---

## Cấu trúc Thư mục

```text
.
├── src/com/lingo/
│   ├── Main.java                 # Entry point Console CLI
│   ├── WebMain.java              # Entry point Web Admin Server (:8080 / :8081)
│   ├── config/                   # CenterPolicy (quy định nghiệp vụ bất biến)
│   ├── exception/                # Hệ thống ngoại lệ LingoException (5 lớp con)
│   ├── model/                    # Course, CourseSchedule, Student, Enrollment, Enums...
│   ├── logging/                  # AuditLogger, FileAuditLogger, AuditEntry
│   ├── repository/               # Repository, AbstractCsvRepository, CsvCodec, MetadataStore
│   ├── service/                  # CourseService, StudentService, EnrollmentService
│   ├── importer/                 # AbstractTabularImporter, XlsxFileReader, CsvFileReader...
│   ├── ui/                       # ConsoleApp, CourseMenu, StudentMenu, ImportMenu...
│   └── web/                      # LingoWebServer, LingoApiHandler, StaticFileHandler, JsonCodec...
├── web/                          # Giao diện Web SPA (index.html, styles.css, app.js)
├── sample-data/                  # SampleDataGenerator.java + 4 file mẫu (.xlsx/.csv)
├── test/com/lingo/               # LingoTestSuite.java (9 nhóm) & WebApiTestSuite.java (6 nhóm)
├── docs/
│   ├── architecture.md           # Bộ 5 sơ đồ Mermaid & đặc tả API đầy đủ
│   ├── diagrams.html             # Trình xem sơ đồ tương tác (zoom + tải SVG)
│   └── requirements/             # Tài liệu yêu cầu gốc (GiaiDoan1, GiaiDoan2, yeu_cau.html)
├── .gitignore
└── README.md
```

---

## Hướng dẫn Biên dịch & Chạy Dự án

> **Yêu cầu:** JDK 8 trở lên (`javac` và `java` đã có trong `PATH`, hoặc dùng đường dẫn tới JDK trong máy).

### 1. Biên dịch toàn bộ mã nguồn (`src`, `sample-data`, `test`)

**Windows PowerShell:**
```powershell
New-Item -ItemType Directory -Path out -Force | Out-Null
$files = Get-ChildItem -Path src, sample-data, test -Filter *.java -Recurse | ForEach-Object { $_.FullName }
javac --release 8 -Xlint:-options -encoding UTF-8 -d out $files
```
*(Nếu dùng JDK 8 cũ chưa có cờ `--release 8`, bỏ `--release 8 -Xlint:-options`.)*

**Linux / macOS / WSL:**
```bash
mkdir -p out
javac --release 8 -Xlint:-options -encoding UTF-8 -d out $(find src sample-data test -name "*.java")
```

### 2. Chạy Giao diện Web (Khuyến nghị)
```powershell
java "-Dfile.encoding=UTF-8" -cp out com.lingo.WebMain
```
Mở trình duyệt tại **`http://localhost:8080`** (hoặc truyền `--port 9000`).

### 3. Chạy Giao diện Console (CLI)
```powershell
java "-Dfile.encoding=UTF-8" -cp out com.lingo.Main
```

### 4. Chạy Bộ Kiểm thử Tự động (Automated Tests)
```powershell
java "-Dfile.encoding=UTF-8" -cp out com.lingo.LingoTestSuite
java "-Dfile.encoding=UTF-8" -cp out com.lingo.WebApiTestSuite
```

### 5. Sinh lại Bộ file Excel/CSV Mẫu
```powershell
java "-Dfile.encoding=UTF-8" -cp out com.lingo.SampleDataGenerator
```

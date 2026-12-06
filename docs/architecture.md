# Kiến trúc Hệ thống & Bộ Sơ đồ Kỹ thuật — Lingo Language Center

Tài liệu này mô tả chính xác **100% kiến trúc và mã nguồn thực tế** của dự án **Lingo Language Center Management System** (Pure Java JDK 8+ & Vanilla Web SPA, không phụ thuộc thư viện ngoài).

> **Mẹo xem sơ đồ chất lượng cao:** Bạn có thể xem trực tiếp các sơ đồ Mermaid bên dưới trên GitHub/VS Code, hoặc mở file [diagrams.html](./diagrams.html) bằng trình duyệt để phóng to, chuyển tab và xuất ảnh **SVG**.

---

## 1. Kiến trúc Tổng thể & Phân tầng DAG (System Architecture)

Hệ thống áp dụng kiến trúc phân tầng theo đồ thị có hướng không chu trình (DAG). Cả hai giao diện **Web Admin SPA** (`WebMain`) và **Console CLI** (`Main`) cùng dùng chung một lõi OOP (`service`, `importer`, `repository`, `logging`, `model`, `config`, `exception`) và chia sẻ cùng kho dữ liệu `data/` + nhật ký `logs/audit.log`.

```mermaid
flowchart TB
    %% === Palette ===
    classDef client fill:#eff6ff,stroke:#2563eb,stroke-width:2px,color:#0f172a
    classDef entry fill:#f5f3ff,stroke:#7c3aed,stroke-width:2px,color:#0f172a
    classDef ui fill:#ecfeff,stroke:#0891b2,stroke-width:2px,color:#0f172a
    classDef service fill:#ecfdf5,stroke:#059669,stroke-width:2px,color:#0f172a
    classDef importer fill:#fffbeb,stroke:#d97706,stroke-width:2px,color:#0f172a
    classDef domain fill:#fef2f2,stroke:#dc2626,stroke-width:2px,color:#0f172a
    classDef storage fill:#f1f5f9,stroke:#475569,stroke-width:2px,color:#0f172a

    subgraph Clients["1. Lớp Giao diện Người dùng (Clients)"]
        Browser["Web SPA - web/index.html + app.js + styles.css\n5 Tabs: Tổng quan | Khóa học | Học viên | Import | Audit Log"]
        Terminal["Terminal / Console UTF-8\nMenu tương tác bàn phím"]
    end

    subgraph Entrypoints["2. Composition Roots (com.lingo)"]
        WebMain["WebMain\n--port 8080 (fallback 8081) + ShutdownHook"]
        CliMain["Main\nUTF-8 Console + Wire Core OOP"]
    end

    subgraph Presentation["3. Lớp Trình diễn Song song (Dual Presentation)"]
        subgraph WebPkg["com.lingo.web"]
            WebServer["LingoWebServer\nHttpServer 127.0.0.1 + SingleThreadExecutor"]
            StaticH["StaticFileHandler\nChặn Path Traversal '..'"]
            ApiH["LingoApiHandler\n18 REST API /api/*"]
            WebUtil["JsonCodec + HttpUtils\nJSON Parser + HTTP 400/404/409/500"]
        end
        subgraph UiPkg["com.lingo.ui"]
            ConsoleApp["ConsoleApp\nĐiều phối Menu chính"]
            Menus["CourseMenu | StudentMenu | ImportMenu"]
            CliUtil["InputHelper + ConsoleTablePrinter"]
        end
    end

    subgraph Application["4. Lớp Nghiệp vụ & Import Pipeline"]
        subgraph ServicePkg["com.lingo.service"]
            CourseSvc["CourseService\nCRUD, Search, Sort, Capacity <= 200"]
            StudentSvc["StudentService\nAuto-ID HVxxxx, Counter Sync, CRUD, Search"]
            EnrollSvc["EnrollmentService\nGhi danh N-M, MaxStudents, Trung lich, Cascade"]
        end
        subgraph ImportPkg["com.lingo.importer"]
            Importers["AbstractTabularImporter\nCourseImporter | StudentImporter"]
            Readers["TabularFileReader\nXlsxFileReader (OOXML/XXE-safe) | CsvFileReader"]
        end
    end

    subgraph Core["5. Lõi Miền, Chính sách & Ngoại lệ"]
        ModelPkg["com.lingo.model\nCourse | CourseSchedule | Student | Enrollment\nStudentIdGenerator | Language | TargetAudience | Identifiable"]
        ConfigPkg["com.lingo.config\nCenterPolicy (Immutable Rules)"]
        ExPkg["com.lingo.exception\nLingoException -> Validation | DuplicateId\nCapacityExceeded | EntityNotFound | Storage"]
    end

    subgraph Infra["6. Lưu trữ & Nhật ký (Persistence & Audit)"]
        RepoPkg["com.lingo.repository\nRepository | AbstractCsvRepository | CsvCodec\nCsvFileCourseRepository | CsvFileStudentRepository\nCsvFileEnrollmentRepository | MetadataStore"]
        LogPkg["com.lingo.logging\nAuditLogger | FileAuditLogger | AuditEntry"]
    end

    subgraph Files["7. Tệp Dữ liệu Cục bộ (Local File Storage)"]
        DataFiles["data/courses.csv\ndata/students.csv\ndata/enrollments.csv\ndata/metadata.properties"]
        LogFile["logs/audit.log\nAppend-only UTF-8"]
        SampleFiles["sample-data/\ncourses_sample & students_sample (.xlsx/.csv)"]
    end

    Browser -->|"HTTP GET / & /api/*"| WebServer
    Terminal -->|"Stdin / Stdout"| ConsoleApp

    WebMain --> WebServer
    CliMain --> ConsoleApp

    WebServer --> StaticH
    WebServer --> ApiH
    ApiH --> WebUtil
    ConsoleApp --> Menus
    Menus --> CliUtil

    ApiH --> CourseSvc
    ApiH --> StudentSvc
    ApiH --> EnrollSvc
    ApiH --> Importers
    ApiH --> LogPkg
    ApiH -.->|"GET /api/samples/*"| SampleFiles

    Menus --> CourseSvc
    Menus --> StudentSvc
    Menus --> EnrollSvc
    Menus --> Importers
    ConsoleApp --> LogPkg

    Importers --> Readers
    Importers --> CourseSvc
    Importers --> StudentSvc

    EnrollSvc --> CourseSvc
    EnrollSvc --> StudentSvc
    EnrollSvc --> RepoPkg
    EnrollSvc --> LogPkg

    CourseSvc --> RepoPkg
    StudentSvc --> RepoPkg
    CourseSvc --> LogPkg
    StudentSvc --> LogPkg

    CourseSvc --> ModelPkg
    StudentSvc --> ModelPkg
    EnrollSvc --> ModelPkg
    RepoPkg --> ModelPkg
    ModelPkg --> ConfigPkg
    ModelPkg --> ExPkg
    CourseSvc --> ConfigPkg
    StudentSvc --> ConfigPkg

    RepoPkg -->|"Atomic .tmp -> move"| DataFiles
    LogPkg -->|"Synchronized Append"| LogFile

    class Browser,Terminal client
    class WebMain,CliMain entry
    class WebServer,StaticH,ApiH,WebUtil,ConsoleApp,Menus,CliUtil ui
    class CourseSvc,StudentSvc,EnrollSvc service
    class Importers,Readers importer
    class ModelPkg,ConfigPkg,ExPkg domain
    class RepoPkg,LogPkg,DataFiles,LogFile,SampleFiles storage
```

---

## 2. Sơ đồ Lớp OOP — Lõi Miền, Dịch vụ & Lưu trữ (Class Diagram)

Sơ đồ lớp phản ánh đầy đủ thuộc tính, phương thức, đóng gói (Encapsulation), đa hình (Polymorphism), mẫu **Template Method** (`AbstractCsvRepository`) và phân cấp ngoại lệ (`LingoException`) hiện có trong `src/com/lingo/`.

```mermaid
classDiagram
    direction TB

    class Identifiable~ID~ {
        <<interface>>
        +getId() ID
    }

    class CenterPolicy {
        <<immutable>>
        -int maxCourseCodeLength = 6
        -int minMinutesPerSession = 45
        -int maxMinutesPerSession = 180
        -int minStudentsPerCourse = 1
        -int maxStudentsPerCourse = 30
        -long minTuitionFee = 0
        -long maxTuitionFee = 30000000
        -int maxTotalCourses = 200
        -int maxNoteLength = 200
        -int minBirthYear = 1920
        -int minStudentAge = 3
        -int minScheduleYear = 2000
        -int maxScheduleYear = 2100
        +defaultPolicy()$ CenterPolicy
    }

    class Language {
        <<enumeration>>
        ENGLISH
        JAPANESE
        KOREAN
        -String displayName
        -String[] levelCodes
        -String[] levelLabels
        +getDisplayName() String
        +getMaxLevel() int
        +isValidLevel(int) boolean
        +getLevelCode(int) String
        +getLevelLabel(int) String
        +parseLevel(String) int
        +fromText(String)$ Language
    }

    class TargetAudience {
        <<enumeration>>
        WORKING_ADULT
        UNIVERSITY_STUDENT
        KIDS
        -String displayName
        +getDisplayName() String
        +fromText(String)$ TargetAudience
    }

    class CourseSchedule {
        <<value object>>
        -EnumSet~DayOfWeek~ studyDays
        -LocalDate startDate
        -LocalTime startTime
        +of(String, String, String, CenterPolicy)$ CourseSchedule
        +parseStudyDays(String)$ EnumSet~DayOfWeek~
        +parseStartDate(String, CenterPolicy)$ LocalDate
        +parseStartTime(String)$ LocalTime
        +getEndTime(int) LocalTime
        +formatSummary(int) String
    }

    class Course {
        -final String courseCode
        -String courseName
        -Language language
        -int level
        -int totalSessions
        -int minutesPerSession
        -long tuitionFee
        -int maxStudents
        -CourseSchedule schedule
        +getId() String
        +getTotalHours() double
        +updateAll(...) void
        +toAuditString() String
    }

    class Student {
        -int totalProfilesCreated$
        -final String studentId
        -String fullName
        -int birthYear
        -String phoneNumber
        -TargetAudience audience
        -String note
        +createNew(...)$ Student
        +rehydrate(...)$ Student
        +getTotalProfilesCreated()$ int
        +initTotalProfilesCreated(int)$ void
        +incrementTotalProfilesCreated(int)$ void
        +updateAll(...) void
        +toAuditString() String
    }

    class StudentIdGenerator {
        -int nextSequence
        +nextId() String
        +syncWithExistingId(String) void
        +initNextSequence(int) void
        +getNextSequence() int
        +isValidFormat(String)$ boolean
    }

    class Repository~T, ID~ {
        <<interface>>
        +save(T) void
        +saveAll(Collection~T~) void
        +update(T) void
        +findById(ID) Optional~T~
        +findAll() List~T~
        +existsById(ID) boolean
        +deleteById(ID) boolean
        +count() int
    }

    class AbstractCsvRepository~T~ {
        <<abstract>>
        #Path storageFile
        #CenterPolicy policy
        #Map~String, T~ store
        #getHeaderColumns()* List~String~
        #serialize(T)* List~String~
        #deserialize(List~String~)* T
        #load() void
        #persist() void
    }

    class CsvFileCourseRepository {
        +CsvFileCourseRepository(Path, CenterPolicy)
    }

    class CsvFileStudentRepository {
        +CsvFileStudentRepository(Path, CenterPolicy)
    }

    class Enrollment {
        -final String enrollmentId
        -final String courseCode
        -final String studentId
        -final LocalDateTime enrolledAt
        +buildId(String, String)$ String
        +getId() String
        +formatEnrolledAt() String
        +toAuditString() String
    }

    class CsvFileEnrollmentRepository {
        +CsvFileEnrollmentRepository(Path, CenterPolicy)
    }

    class EnrollmentService {
        -Repository~Enrollment, String~ enrollmentRepo
        -CourseService courseService
        -StudentService studentService
        -AuditLogger auditLogger
        +enroll(String, String) Enrollment
        +enrollBatch(String, List~String~) List~Enrollment~
        +createCourseWithInitialStudents(Course, List~String~) List~Enrollment~
        +unenroll(String, String) void
        +removeAllByCourse(String) int
        +removeAllByStudent(String) int
        +findStudentsInCourse(String) List~Student~
        +findCoursesOfStudent(String) List~Course~
    }

    class MetadataStore {
        -Path metadataFile
        -int totalProfilesCreated
        -int nextStudentSequence
        +save(int, int) void
        +getTotalProfilesCreated() int
        +getNextStudentSequence() int
    }

    class AuditLogger {
        <<interface>>
        +log(String, String, String, String) void
        +logBatch(List~AuditEntry~) void
        +readRecentLogs(int) List~String~
        +clearLogs() int
    }

    class FileAuditLogger {
        -Path logFile
        +log(...) void
        +logBatch(List~AuditEntry~) void
        +readRecentLogs(int) List~String~
        +clearLogs() int
    }

    class CourseService {
        -Repository~Course, String~ courseRepo
        -CenterPolicy policy
        -AuditLogger auditLogger
        +addCourse(Course) void
        +addCoursesBatch(...) void
        +updateCourse(...) Course
        +deleteCourse(String) void
        +search(String, Language, Integer) List~Course~
        +listSorted(Comparator~Course~) List~Course~
        +getTotalHours(String) double
    }

    class StudentService {
        -Repository~Student, String~ studentRepo
        -StudentIdGenerator idGenerator
        -MetadataStore metadataStore
        -CenterPolicy policy
        -AuditLogger auditLogger
        +createStudentManually(...) Student
        +importStudentsBatch(...) void
        +updateStudent(...) Student
        +deleteStudent(String) void
        +search(String, TargetAudience) List~Student~
        +countActiveStudents() int
        +getTotalProfilesCreated() int
    }

    Identifiable <|.. Course
    Identifiable <|.. Student
    Identifiable <|.. Enrollment
    Course *-- "1" CourseSchedule : schedule
    Course --> Language
    Student --> TargetAudience
    Course ..> CenterPolicy : validates
    CourseSchedule ..> CenterPolicy : validates
    Student ..> CenterPolicy : validates

    Repository <|.. AbstractCsvRepository
    AbstractCsvRepository <|-- CsvFileCourseRepository
    AbstractCsvRepository <|-- CsvFileStudentRepository
    AbstractCsvRepository <|-- CsvFileEnrollmentRepository
    CsvFileCourseRepository ..> Course : serializes
    CsvFileStudentRepository ..> Student : rehydrates
    CsvFileEnrollmentRepository ..> Enrollment : serializes

    AuditLogger <|.. FileAuditLogger

    CourseService --> Repository : uses
    CourseService --> AuditLogger : logs
    CourseService --> CenterPolicy
    StudentService --> Repository : uses
    StudentService --> StudentIdGenerator : generates IDs
    StudentService --> MetadataStore : persists counters
    StudentService --> AuditLogger : logs
    StudentService --> CenterPolicy
    EnrollmentService --> Repository : uses
    EnrollmentService --> CourseService : checks capacity/schedule
    EnrollmentService --> StudentService : checks existence
    EnrollmentService --> AuditLogger : logs
    EnrollmentService ..> Enrollment : manages
    Course "1" .. "*" Enrollment : courseCode
    Student "1" .. "*" Enrollment : studentId
```

### Phân cấp Ngoại lệ & Ánh xạ HTTP (`com.lingo.exception` → `HttpUtils`)

```mermaid
flowchart LR
    classDef base fill:#f5f3ff,stroke:#7c3aed,stroke-width:2px,color:#0f172a
    classDef err400 fill:#fffbeb,stroke:#d97706,stroke-width:2px,color:#0f172a
    classDef err404 fill:#eff6ff,stroke:#2563eb,stroke-width:2px,color:#0f172a
    classDef err409 fill:#fef2f2,stroke:#dc2626,stroke-width:2px,color:#0f172a
    classDef err500 fill:#f1f5f9,stroke:#475569,stroke-width:2px,color:#0f172a

    Runtime["RuntimeException"] --> LingoEx["LingoException\n(Base Domain Exception)"]
    LingoEx --> ValEx["ValidationException\nSai định dạng, học phí âm,\nngày 31/04, SĐT sai..."] --> H400["HTTP 400\nBad Request"]
    LingoEx --> NotFoundEx["EntityNotFoundException\nKhông tìm thấy mã KH/HV"] --> H404["HTTP 404\nNot Found"]
    LingoEx --> DupEx["DuplicateIdException\nTrùng mã khóa / mã HV"] --> H409["HTTP 409\nConflict"]
    LingoEx --> CapEx["CapacityExceededException\nVượt giới hạn 200 khóa học"] --> H409
    LingoEx --> StoreEx["StorageException\nLỗi đọc/ghi CSV, metadata, log"] --> H500["HTTP 500\nInternal Server Error"]

    class Runtime,LingoEx base
    class ValEx,H400 err400
    class NotFoundEx,H404 err404
    class DupEx,CapEx,H409 err409
    class StoreEx,H500 err500
```

---

## 3. Pipeline Import Excel (`.xlsx`) / CSV & Báo cáo Lỗi Chi tiết

Module `com.lingo.importer` kết hợp **Strategy Pattern** (`TabularFileReader`) và **Template Method Pattern** (`AbstractTabularImporter`). Điểm mạnh của thiết kế thực tế:
- Đọc trực tiếp file `.xlsx` chuẩn OOXML thuần JDK (`ZipFile` + XML DOM chống XXE), hỗ trợ `sharedStrings.xml`, `inlineStr`, cột thưa (sparse columns), chuyển đổi serial ngày/giờ Excel sang `dd/MM/yyyy` & `HH:mm`.
- Dòng lỗi bị cô lập vào `ImportReport` mà **không làm gián đoạn** các dòng hợp lệ còn lại.
- Học viên được khởi tạo qua `Student.rehydrate()` trong giai đoạn staging để **không làm tăng sai** `totalProfilesCreated` khi có dòng lỗi.

```mermaid
flowchart TD
    classDef input fill:#eff6ff,stroke:#2563eb,stroke-width:2px,color:#0f172a
    classDef strategy fill:#fffbeb,stroke:#d97706,stroke-width:2px,color:#0f172a
    classDef process fill:#ecfeff,stroke:#0891b2,stroke-width:2px,color:#0f172a
    classDef decision fill:#f5f3ff,stroke:#7c3aed,stroke-width:2px,color:#0f172a
    classDef ok fill:#ecfdf5,stroke:#059669,stroke-width:2px,color:#0f172a
    classDef err fill:#fef2f2,stroke:#dc2626,stroke-width:2px,color:#0f172a

    Start(["Đầu vào: Web Upload Binary <= 20MB\nhoặc Console CLI Path"]) --> CheckFile{"File tồn tại &\nđuôi .xlsx / .csv?"}
    CheckFile -->|"Không"| ThrowVal["Ném ValidationException\n(Web: 400 | CLI: in lỗi)"]
    CheckFile -->|"Có"| SelectReader["AbstractTabularImporter.selectReader()"]

    SelectReader -->|"ext == xlsx"| XlsxReader["XlsxFileReader\nZipFile + XXE-hardened DOM\nsharedStrings + styles date/time serial"]
    SelectReader -->|"ext == csv"| CsvReader["CsvFileReader\nTái sử dụng CsvCodec RFC 4180 + UTF-8 BOM"]

    XlsxReader --> RawRows["List RawRow (bỏ dòng 0 tiêu đề)"]
    CsvReader --> RawRows

    RawRows --> Loop{"Duyệt từng RawRow i = 1..n"}
    Loop --> Validate["validateAndParse(row, seenIds, stagedCount)\n- Kiểm tra số cột (KH: 11 | HV: 5-6)\n- Kiểm tra trùng trong Repo & seenIds\n- KH: kiểm tra giới hạn <= 200 khóa\n- Validate Policy, CourseSchedule STRICT, SĐT VN"]

    Validate -->|"Hợp lệ"| Stage["Thêm vào validBatch & seenIds\n(HV dùng Student.rehydrate)\nreport.incrementSuccessCount()"]
    Validate -->|"LingoException /\nIllegalArgumentException"| RecordErr["report.addError(rowNumber, rawSummary, reason)\nKHÔNG dừng tiến trình"]

    Stage --> Loop
    RecordErr --> Loop

    Loop -->|"Hết file"| Commit["commitBatch(validBatch, sourceFile, totalRows, errorCount)"]
    Commit --> SaveRepo["Repository.saveAll(validBatch)\nGhi 1 lần duy nhất (Atomic .tmp -> move)"]
    SaveRepo --> SyncMeta["Nếu là Student:\n+totalProfilesCreated += batch.size()\n+StudentIdGenerator.syncWithExistingId()\n+MetadataStore.save()"]
    SyncMeta --> LogBatch["FileAuditLogger.logBatch()\nGhi ADD từng bản ghi + 1 dòng IMPORT tổng kết"]
    LogBatch --> Done(["Trả về ImportReport\n(Web: JSON bảng lỗi | CLI: formatReport)\nWeb xóa file tạm trong khối finally"])

    class Start,Done input
    class XlsxReader,CsvReader strategy
    class SelectReader,RawRows,Validate,Commit,SaveRepo,SyncMeta,LogBatch process
    class CheckFile,Loop decision
    class Stage ok
    class ThrowVal,RecordErr err
```

---

## 4. Luồng Tương tác Web SPA & REST API (Sequence Diagram)

Mọi request HTTP vào `LingoWebServer` được tuần tự hóa trên `SingleThreadExecutor` để bảo đảm an toàn tuyệt đối cho `LinkedHashMap`, `StudentIdGenerator`, tệp CSV và `logs/audit.log`.

```mermaid
sequenceDiagram
    autonumber
    actor User as Quản trị viên (Browser)
    participant SPA as Web SPA (app.js)
    participant Server as LingoWebServer (SingleThread)
    participant API as LingoApiHandler
    participant Svc as CourseService / StudentService
    participant Repo as AbstractCsvRepository + MetadataStore
    participant Log as FileAuditLogger (audit.log)

    rect rgb(239, 246, 255)
        note over User,Log: Kịch bản A: Sửa Khóa học kèm Strict Date Validation & Audit Log BEFORE/AFTER
        User->>SPA: Mở Modal sửa EN101, chọn Thứ + Ngày + Giờ -> Lưu
        SPA->>Server: PUT /api/courses/EN101 (JSON body)
        Server->>API: handleUpdateCourse("EN101")
        API->>API: JsonCodec.parseObject() & CourseSchedule.of() (STRICT)
        alt Dữ liệu sai (VD: 31/04/2026 hoặc học phí âm)
            API-->>SPA: HTTP 400 {"error": "Ngay thang khong hop le...", "status": 400}
            SPA-->>User: Hiển thị banner lỗi ngay trong Modal
        else Dữ liệu hợp lệ
            API->>Svc: courseService.updateCourse(...)
            Svc->>Svc: existing.updateAll(...) (Atomic, không sửa dở dang)
            Svc->>Repo: courseRepo.update(existing) -> ghi atomic courses.csv
            Svc->>Log: log("UPDATE", "COURSE", "EN101", "BEFORE: ... | AFTER: ...")
            API-->>SPA: HTTP 200 Course JSON (gồm totalHours, endTime, scheduleSummary)
            SPA-->>User: Đóng Modal, Toast thành công, tải lại KPI & bảng
        end
    end

    rect rgb(236, 253, 245)
        note over User,Log: Kịch bản B: Tra cứu & Phân trang 10.000+ Học viên phía Server
        User->>SPA: Nhập từ khóa / chọn Đối tượng / chuyển trang (size 20/50/100)
        SPA->>Server: GET /api/students?q=...&audience=...&sort=id_asc&page=2&size=50
        Server->>API: handleListStudents()
        API->>Svc: studentService.search(q, audience) (TextSupport.fold không dấu)
        API->>API: Sắp xếp tự nhiên (Student.BY_ID_ASC) & cắt lát [fromIndex..toIndex]
        API-->>SPA: HTTP 200 {items[50], page, totalPages, totalFiltered, activeCount, totalProfilesCreated}
        SPA-->>User: Render 50 dòng mượt mà + thanh điều hướng trang
    end

    rect rgb(255, 251, 235)
        note over User,Log: Kịch bản C: Kéo-thả Upload file .xlsx/.csv Import Học viên
        User->>SPA: Kéo thả file students_sample.xlsx vào Dropzone
        SPA->>Server: POST /api/import/students?filename=students_sample.xlsx (binary <= 20MB)
        Server->>API: handleImport() -> sanitize filename -> ghi temp file
        API->>Svc: studentImporter.importFromFile(tempFile) -> commitBatch()
        Svc->>Repo: saveAll(validBatch) + MetadataStore.save()
        Svc->>Log: logBatch(ADD... + IMPORT summary)
        API->>API: finally { Files.deleteIfExists(tempFile & tempDir) }
        API-->>SPA: HTTP 200 ImportReport JSON {totalRows, successCount, errorCount, errors[]}
        SPA-->>User: Hiển thị 3 thẻ KPI Import & bảng chi tiết từng dòng lỗi
    end
```

---

## 5. Lưu trữ An toàn (Crash-Safe Persistence) & Vòng đời Bộ đếm Học viên

Dự án không cần cài đặt hệ quản trị CSDL rời mà sử dụng lưu trữ tệp thuần JDK với cơ chế **ghi nguyên tử (atomic temp-file swap)** và đồng bộ bộ đếm khi khởi động lại:

```mermaid
flowchart LR
    classDef mem fill:#eff6ff,stroke:#2563eb,stroke-width:2px,color:#0f172a
    classDef op fill:#ecfdf5,stroke:#059669,stroke-width:2px,color:#0f172a
    classDef disk fill:#f1f5f9,stroke:#475569,stroke-width:2px,color:#0f172a
    classDef rule fill:#fffbeb,stroke:#d97706,stroke-width:2px,color:#0f172a

    subgraph Startup["Khởi động Hệ thống (Main / WebMain)"]
        LoadCSV["CsvFileCourseRepository.load()\nCsvFileStudentRepository.load()\nCsvFileEnrollmentRepository.load()\n(dùng Student.rehydrate -> không tăng counter)"]
        LoadMeta["MetadataStore.load()\nđọc student.totalProfilesCreated\nvà student.nextSequence"]
        Sync["StudentService.synchronizeCountersOnStartup()\n1. initNextSequence(meta)\n2. syncWithExistingId(tất cả HV hiện có)\n3. totalProfilesCreated = max(meta, repo.count())"]
    end

    subgraph Runtime["Bộ nhớ RAM (O(1) Lookup)"]
        MapCourse["LinkedHashMap String, Course\n(tối đa 200 khóa)"]
        MapStudent["LinkedHashMap String, Student\n(hỗ trợ 10.000+ HV)"]
        MapEnroll["LinkedHashMap String, Enrollment\n(khóa COURSE::STUDENT)"]
        Counters["Student.totalProfilesCreated (static)\nStudentIdGenerator.nextSequence\nHV0001..HV9999 -> HV10000+"]
    end

    subgraph AtomicWrite["Cơ chế Ghi An toàn Chống Hỏng File"]
        Temp["1. Ghi UTF-8 BOM ra *.tmp"]
        Swap["2. Files.move(.tmp -> target)\nATOMIC_MOVE + REPLACE_EXISTING"]
        AppendLog["3. FileAuditLogger.logBatch()\nSynchronized APPEND UTF-8"]
    end

    subgraph Disk["Tệp Bền vững trên Ổ đĩa"]
        F1["data/courses.csv (11 cột)"]
        F2["data/students.csv (6 cột)"]
        F3["data/enrollments.csv (4 cột)"]
        F4["data/metadata.properties"]
        F5["logs/audit.log"]
    end

    F1 --> LoadCSV
    F2 --> LoadCSV
    F3 --> LoadCSV
    F4 --> LoadMeta
    LoadCSV --> MapCourse
    LoadCSV --> MapStudent
    LoadCSV --> MapEnroll
    LoadCSV --> Sync
    LoadMeta --> Sync
    Sync --> Counters

    MapCourse --> Temp
    MapStudent --> Temp
    MapEnroll --> Temp
    Counters --> Temp
    Temp --> Swap
    Swap --> F1
    Swap --> F2
    Swap --> F3
    Swap --> F4
    AppendLog --> F5

    RuleBox["Quy tắc Bất biến Bộ đếm:\n- Tạo mới thủ công: +1 active, +1 totalProfilesCreated\n- Import batch N dòng hợp lệ: +N active, +N totalProfilesCreated\n- Sửa / Tải lại / Dòng import lỗi: KHÔNG đổi totalProfilesCreated\n- Xóa học viên: -1 active, GIỮ NGUYÊN totalProfilesCreated"]

    Counters -.-> RuleBox

    class MapCourse,MapStudent,MapEnroll,Counters mem
    class LoadCSV,LoadMeta,Sync,Temp,Swap,AppendLog op
    class F1,F2,F3,F4,F5 disk
    class RuleBox rule
```

---

## 6. Bảng Tra cứu Toàn bộ REST API (`LingoApiHandler`)

| Method | Endpoint | Chức năng | Query / Payload | HTTP Status |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/overview` | Thống kê tổng quan, biểu đồ Ngôn ngữ/Đối tượng, `CenterPolicy` & `levelsByLanguage` | — | `200` |
| `GET` | `/api/courses` | Danh sách khóa học có tìm kiếm, lọc, sắp xếp | `q`, `lang`, `level`, `sort` (`code`, `fee_asc`, `fee_desc`, `hours_desc`, `level_asc`, `date_asc`) | `200`, `400` |
| `POST` | `/api/courses` | Thêm mới khóa học kèm lịch học & học viên mở lớp (`initialStudentIds >= 1`) | JSON 11 trường + tùy chọn `initialStudentIds[]` | `201`, `400`, `409` |
| `PUT` | `/api/courses/{code}` | Cập nhật khóa học nguyên tử + ghi log `BEFORE`/`AFTER` | JSON 10 trường (trừ `courseCode`) | `200`, `400`, `404` |
| `DELETE` | `/api/courses/{code}` | Xóa khóa học + dọn sạch ghi danh liên quan + ghi log `DELETE` | — | `200`, `404` |
| `GET` | `/api/courses/{code}/students` | Lấy danh sách học viên đang theo học khóa `{code}` | — | `200`, `404` |
| `POST` | `/api/courses/{code}/students` | Ghi danh 1 hoặc nhiều học viên vào khóa (kiểm tra sĩ số & trùng lịch) | `{"studentId"}` hoặc `{"studentIds": [...]}` | `201`, `400`, `404`, `409` |
| `DELETE` | `/api/courses/{code}/students/{id}` | Gỡ học viên khỏi khóa học + ghi log `UNENROLL` | — | `200`, `404` |
| `GET` | `/api/students` | Danh sách học viên **phân trang phía server** + danh sách khóa đang học | `q`, `audience`, `sort`, `page`, `size` (`1..200`) | `200`, `400` |
| `GET` | `/api/students/{id}/courses` | Lấy toàn bộ các khóa học mà học viên `{id}` đang theo học | — | `200`, `404` |
| `POST` | `/api/students` | Thêm học viên thủ công (tự sinh mã `HVxxxx`) | JSON (`fullName`, `birthYear`, `phoneNumber`, `audience`, `note`) | `201`, `400` |
| `PUT` | `/api/students/{id}` | Cập nhật học viên nguyên tử + ghi log `BEFORE`/`AFTER` | JSON 5 trường | `200`, `400`, `404` |
| `DELETE` | `/api/students/{id}` | Xóa học viên + dọn ghi danh liên quan (giữ nguyên `totalProfilesCreated`) | — | `200`, `404` |
| `POST` | `/api/import/courses` | Import khóa học từ binary `.xlsx` / `.csv` (tối đa 20 MB) | `?filename=...` hoặc header `X-File-Name`, body `application/octet-stream` | `200`, `400` |
| `POST` | `/api/import/students` | Import học viên từ binary `.xlsx` / `.csv` (tối đa 20 MB) | `?filename=...` hoặc header `X-File-Name`, body `application/octet-stream` | `200`, `400` |
| `GET` | `/api/logs` | Đọc & lọc nhật ký từ `logs/audit.log` (mới nhất trước) | `limit` (`1..500`), `action`, `entity` | `200` |
| `DELETE` | `/api/logs` | Xóa toàn bộ nội dung `logs/audit.log` (giải phóng dung lượng) | — | `200` |
| `GET` | `/api/samples/{name}` | Tải 4 file mẫu theo allowlist (`courses_sample.*`, `students_sample.*`) | Allowlist tên file | `200`, `404` |

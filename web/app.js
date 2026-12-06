(() => {
  const TAB_TITLES = {
    dashboard: ["Tổng quan Trung tâm", "Theo dõi số lượng khóa học, học viên và dữ liệu lưu trữ an toàn"],
    courses: ["Quản lý Khóa học", "Thêm, sửa, xóa, tìm kiếm và kiểm tra tổng số giờ học & lịch học"],
    students: ["Quản lý Học viên", "Phân trang phía server cho quy mô 10.000+ học viên, tự sinh mã HVxxxx"],
    import: ["Import Excel (.xlsx) / CSV", "Tải file dữ liệu cũ lên hệ thống, tự động lọc bỏ dòng lỗi và báo cáo chi tiết"],
    logs: ["Nhật ký thay đổi (Audit Log)", "Theo dõi mọi thao tác Thêm, Sửa (BEFORE/AFTER), Xóa và Import trong logs/audit.log"]
  };

  const DEFAULT_LEVELS_BY_LANGUAGE = {
    ENGLISH: [
      { value: 1, code: "A1", label: "A1 (Sơ cấp 1)" },
      { value: 2, code: "A2", label: "A2 (Sơ cấp 2)" },
      { value: 3, code: "B1", label: "B1 (Trung cấp 1)" },
      { value: 4, code: "B2", label: "B2 (Trung cấp 2)" },
      { value: 5, code: "C1", label: "C1 (Cao cấp 1)" },
      { value: 6, code: "C2", label: "C2 (Thành thạo)" }
    ],
    JAPANESE: [
      { value: 1, code: "N5", label: "N5 (Sơ cấp)" },
      { value: 2, code: "N4", label: "N4 (Sơ trung cấp)" },
      { value: 3, code: "N3", label: "N3 (Trung cấp)" },
      { value: 4, code: "N2", label: "N2 (Trung cao cấp)" },
      { value: 5, code: "N1", label: "N1 (Cao cấp)" }
    ],
    KOREAN: [
      { value: 1, code: "TOPIK 1", label: "TOPIK 1 (Cấp 1)" },
      { value: 2, code: "TOPIK 2", label: "TOPIK 2 (Cấp 2)" },
      { value: 3, code: "TOPIK 3", label: "TOPIK 3 (Cấp 3)" },
      { value: 4, code: "TOPIK 4", label: "TOPIK 4 (Cấp 4)" },
      { value: 5, code: "TOPIK 5", label: "TOPIK 5 (Cấp 5)" },
      { value: 6, code: "TOPIK 6", label: "TOPIK 6 (Cấp 6)" }
    ]
  };

  const state = {
    activeTab: "dashboard",
    levelsByLanguage: DEFAULT_LEVELS_BY_LANGUAGE,
    courses: [],
    editingCourseCode: null,
    studentsPage: 1,
    studentsTotalPages: 1,
    studentsItems: [],
    editingStudentId: null,
    confirmAction: null
  };

  const $ = (sel) => document.querySelector(sel);
  const $$ = (sel) => Array.from(document.querySelectorAll(sel));

  function escapeHtml(text) {
    if (text === null || text === undefined) return "";
    return String(text)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function formatVnd(amount) {
    return Number(amount || 0).toLocaleString("vi-VN") + " đ";
  }

  function showToast(message, type = "success") {
    const container = $("#toast-container");
    const el = document.createElement("div");
    el.className = "toast " + type;
    el.textContent = message;
    container.appendChild(el);
    setTimeout(() => {
      el.remove();
    }, 3600);
  }

  async function apiJson(url, options = {}) {
    const res = await fetch(url, {
      ...options,
      headers: {
        "Content-Type": "application/json; charset=utf-8",
        ...(options.headers || {})
      }
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      throw new Error(data.error || ("Lỗi HTTP " + res.status));
    }
    return data;
  }

  // ---------------- Navigation ----------------
  function switchTab(tab) {
    state.activeTab = tab;
    $$(".nav-item").forEach((btn) => btn.classList.toggle("active", btn.dataset.tab === tab));
    $$(".tab-panel").forEach((panel) => panel.classList.toggle("active", panel.id === "tab-" + tab));
    const [title, sub] = TAB_TITLES[tab] || ["Lingo Admin", ""];
    $("#page-title").textContent = title;
    $("#page-subtitle").textContent = sub;
    refreshCurrentTab();
  }

  async function refreshCurrentTab() {
    try {
      await loadOverview();
      if (state.activeTab === "courses") await loadCourses();
      if (state.activeTab === "students") await loadStudents();
      if (state.activeTab === "logs") await loadLogs();
    } catch (err) {
      showToast(err.message, "error");
    }
  }

  // ---------------- Dashboard ----------------
  async function loadOverview() {
    const data = await apiJson("/api/overview");
    $("#side-courses-count").textContent = `${data.coursesCount} / ${data.maxTotalCourses}`;
    $("#side-students-active").textContent = data.activeStudentsCount.toLocaleString("vi-VN");
    $("#side-students-created").textContent = data.totalProfilesCreated.toLocaleString("vi-VN");

    $("#kpi-courses").textContent = `${data.coursesCount} / ${data.maxTotalCourses}`;
    $("#kpi-students-active").textContent = data.activeStudentsCount.toLocaleString("vi-VN");
    $("#kpi-students-created").textContent = data.totalProfilesCreated.toLocaleString("vi-VN");
    $("#kpi-total-hours").textContent = `${Number(data.totalTrainingHours).toLocaleString("vi-VN")} giờ`;

    renderBarChart("#chart-languages", data.byLanguage || {});
    renderBarChart("#chart-audiences", data.byAudience || {});

    const p = data.policy || {};
    const policies = [
      ["Độ dài mã khóa", `1 – ${p.maxCourseCodeLength} ký tự (duy nhất)`],
      ["Thời lượng / buổi", `${p.minMinutesPerSession} – ${p.maxMinutesPerSession} phút`],
      ["Học phí hợp lệ", `${Number(p.minTuitionFee || 0).toLocaleString("vi-VN")} – ${Number(p.maxTuitionFee || 0).toLocaleString("vi-VN")} đ`],
      ["Sĩ số từng khóa", `${p.minStudentsPerCourse} – ${p.maxStudentsPerCourse} học viên`],
      ["Tổng khóa toàn TT", `Tối đa ${p.maxTotalCourses} khóa`],
      ["Ghi chú học viên", `Tối đa ${p.maxNoteLength} ký tự`]
    ];
    $("#policy-summary").innerHTML = policies
      .map(([k, v]) => `<div class="policy-item"><span>${escapeHtml(k)}</span><strong>${escapeHtml(v)}</strong></div>`)
      .join("");

    if (data.levelsByLanguage && typeof data.levelsByLanguage === "object") {
      state.levelsByLanguage = data.levelsByLanguage;
      populateFilterLevelSelect($("#course-filter-lang").value, true);
    }
  }

  function getLevelsForLanguage(language) {
    return (state.levelsByLanguage && state.levelsByLanguage[language])
      || DEFAULT_LEVELS_BY_LANGUAGE[language]
      || DEFAULT_LEVELS_BY_LANGUAGE.ENGLISH;
  }

  function populateCourseLevelSelect(language, preferredLevel) {
    const select = $("#cf-level");
    const levels = getLevelsForLanguage(language);
    select.innerHTML = levels
      .map((lv) => `<option value="${escapeHtml(lv.value)}">Lv ${escapeHtml(lv.value)} — ${escapeHtml(lv.label)}</option>`)
      .join("");
    const target = Number(preferredLevel);
    const matched = levels.some((lv) => Number(lv.value) === target);
    select.value = matched ? String(target) : String(levels[0].value);
  }

  function populateFilterLevelSelect(language, preserveValue = false) {
    const select = $("#course-filter-level");
    const prev = preserveValue ? select.value : "";
    let optionsHtml = `<option value="">Tất cả trình độ</option>`;
    if (language) {
      const levels = getLevelsForLanguage(language);
      optionsHtml += levels
        .map((lv) => `<option value="${escapeHtml(lv.value)}">Lv ${escapeHtml(lv.value)} — ${escapeHtml(lv.label)}</option>`)
        .join("");
    } else {
      for (let i = 1; i <= 6; i++) {
        optionsHtml += `<option value="${i}">Level ${i}</option>`;
      }
    }
    select.innerHTML = optionsHtml;
    const exists = Array.from(select.options).some((opt) => opt.value === prev);
    select.value = exists ? prev : "";
  }

  function renderBarChart(selector, countsMap) {
    const entries = Object.entries(countsMap);
    const max = Math.max(1, ...entries.map(([, v]) => Number(v)));
    const total = entries.reduce((sum, [, v]) => sum + Number(v), 0);
    $(selector).innerHTML = entries
      .map(([label, val]) => {
        const count = Number(val);
        const pct = Math.round((count / max) * 100);
        const share = total > 0 ? Math.round((count / total) * 100) : 0;
        return `
          <div class="bar-row">
            <div class="bar-label-row">
              <span>${escapeHtml(label)}</span>
              <strong>${count.toLocaleString("vi-VN")} (${share}%)</strong>
            </div>
            <div class="bar-track"><div class="bar-fill" style="width:${pct}%"></div></div>
          </div>`;
      })
      .join("");
  }

  // ---------------- Courses ----------------
  async function loadCourses() {
    const params = new URLSearchParams();
    const q = $("#course-search").value.trim();
    const lang = $("#course-filter-lang").value;
    const level = $("#course-filter-level").value.trim();
    const sort = $("#course-sort").value;
    if (q) params.set("q", q);
    if (lang) params.set("lang", lang);
    if (level) params.set("level", level);
    if (sort) params.set("sort", sort);

    const data = await apiJson("/api/courses?" + params.toString());
    state.courses = data.items || [];
    $("#course-count-label").textContent = `Hiển thị ${data.total} / ${data.totalCoursesActive} khóa (Giới hạn ${data.maxTotalCourses})`;

    const tbody = $("#courses-tbody");
    if (state.courses.length === 0) {
      tbody.innerHTML = `<tr><td colspan="10" class="muted" style="text-align:center;padding:20px">Không có khóa học nào phù hợp.</td></tr>`;
      return;
    }

    tbody.innerHTML = state.courses
      .map((c) => `
        <tr>
          <td class="mono">${escapeHtml(c.courseCode)}</td>
          <td>${escapeHtml(c.courseName)}</td>
          <td><span class="pill pill-info">${escapeHtml(c.languageDisplay)}</span></td>
          <td>Lv ${escapeHtml(c.level)}${c.levelCode ? ` <span class="muted">(${escapeHtml(c.levelCode)})</span>` : ""}</td>
          <td>${escapeHtml(c.totalSessions)} × ${escapeHtml(c.minutesPerSession)}p</td>
          <td><strong>${escapeHtml(c.totalHours)} giờ</strong></td>
          <td>${escapeHtml(formatVnd(c.tuitionFee))}</td>
          <td>${escapeHtml(c.maxStudents)} HV</td>
          <td>${escapeHtml(c.scheduleSummary)}</td>
          <td class="col-actions">
            <div class="action-group">
              <button class="btn btn-sm btn-secondary" data-edit-course="${escapeHtml(c.courseCode)}">Sửa</button>
              <button class="btn btn-sm btn-danger" data-delete-course="${escapeHtml(c.courseCode)}">Xóa</button>
            </div>
          </td>
        </tr>`)
      .join("");
  }

  function openCourseModal(course = null) {
    state.editingCourseCode = course ? course.courseCode : null;
    $("#course-form-error").classList.add("hidden");
    $("#course-modal-title").textContent = course ? `Chỉnh sửa khóa học ${course.courseCode}` : "Thêm khóa học mới";

    const codeInput = $("#cf-code");
    codeInput.value = course ? course.courseCode : "";
    codeInput.disabled = Boolean(course);

    $("#cf-name").value = course ? course.courseName : "";
    const selectedLang = course ? course.language : "ENGLISH";
    $("#cf-language").value = selectedLang;
    populateCourseLevelSelect(selectedLang, course ? course.level : 1);
    $("#cf-sessions").value = course ? course.totalSessions : 24;
    $("#cf-minutes").value = course ? course.minutesPerSession : 90;
    $("#cf-tuition").value = course ? course.tuitionFee : 3500000;
    $("#cf-max-students").value = course ? course.maxStudents : 20;

    const daysText = course ? course.studyDays : "T2, T4, T6";
    $("#cf-days-text").value = daysText;
    syncDayChipsFromText(daysText);

    $("#cf-date").value = course ? course.startDate : "15/05/2026";
    $("#cf-date-picker").value = ddmmyyyyToIso($("#cf-date").value);
    $("#cf-time").value = course ? course.startTime : "18:30";

    updateCoursePreview();
    $("#course-modal").classList.remove("hidden");
  }

  function ddmmyyyyToIso(ddmmyyyy) {
    const m = /^(\d{1,2})\/(\d{1,2})\/(\d{4})$/.exec((ddmmyyyy || "").trim());
    if (!m) return "";
    const dd = m[1].padStart(2, "0");
    const mm = m[2].padStart(2, "0");
    return `${m[3]}-${mm}-${dd}`;
  }

  function isoToDdmmyyyy(iso) {
    const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec((iso || "").trim());
    if (!m) return "";
    return `${m[3]}/${m[2]}/${m[1]}`;
  }

  function syncDayChipsFromText(text) {
    const tokens = new Set(
      (text || "")
        .toUpperCase()
        .split(/[,;/\-\s]+/)
        .map((s) => s.trim())
        .filter(Boolean)
    );
    $$("#cf-days-chips .day-chip").forEach((chip) => {
      chip.classList.toggle("active", tokens.has(chip.dataset.day));
    });
  }

  function syncTextFromDayChips() {
    const selected = $$("#cf-days-chips .day-chip.active").map((c) => c.dataset.day);
    $("#cf-days-text").value = selected.join(", ");
  }

  function updateCoursePreview() {
    const sessions = Number($("#cf-sessions").value) || 0;
    const minutes = Number($("#cf-minutes").value) || 0;
    const hours = ((sessions * minutes) / 60).toFixed(2);

    let endText = "";
    const tm = /^(\d{1,2}):(\d{2})$/.exec($("#cf-time").value.trim());
    if (tm && minutes > 0) {
      const h = Number(tm[1]);
      const m = Number(tm[2]);
      if (h >= 0 && h < 24 && m >= 0 && m < 60) {
        const endTotal = (h * 60 + m + minutes) % (24 * 60);
        const eh = String(Math.floor(endTotal / 60)).padStart(2, "0");
        const em = String(endTotal % 60).padStart(2, "0");
        endText = ` | Giờ học dự kiến: ${String(h).padStart(2, "0")}:${String(m).padStart(2, "0")}–${eh}:${em}`;
      }
    }
    $("#cf-preview").textContent = `Tổng thời lượng khóa học: ${hours} giờ${endText}`;
  }

  async function submitCourseForm(e) {
    e.preventDefault();
    const errBox = $("#course-form-error");
    errBox.classList.add("hidden");

    const payload = {
      courseCode: $("#cf-code").value.trim(),
      courseName: $("#cf-name").value.trim(),
      language: $("#cf-language").value,
      level: $("#cf-level").value.trim(),
      totalSessions: $("#cf-sessions").value.trim(),
      minutesPerSession: $("#cf-minutes").value.trim(),
      tuitionFee: $("#cf-tuition").value.trim(),
      maxStudents: $("#cf-max-students").value.trim(),
      studyDays: $("#cf-days-text").value.trim(),
      startDate: $("#cf-date").value.trim(),
      startTime: $("#cf-time").value.trim()
    };

    try {
      if (state.editingCourseCode) {
        await apiJson("/api/courses/" + encodeURIComponent(state.editingCourseCode), {
          method: "PUT",
          body: JSON.stringify(payload)
        });
        showToast(`Đã cập nhật khóa học ${state.editingCourseCode} (đã ghi audit log).`);
      } else {
        const created = await apiJson("/api/courses", {
          method: "POST",
          body: JSON.stringify(payload)
        });
        showToast(`Đã thêm khóa học ${created.courseCode}.`);
      }
      $("#course-modal").classList.add("hidden");
      await loadOverview();
      if (state.activeTab === "courses") await loadCourses();
    } catch (err) {
      errBox.textContent = err.message;
      errBox.classList.remove("hidden");
    }
  }

  // ---------------- Students ----------------
  async function loadStudents() {
    const params = new URLSearchParams();
    const q = $("#student-search").value.trim();
    const audience = $("#student-filter-audience").value;
    const sort = $("#student-sort").value;
    const size = $("#student-page-size").value;

    if (q) params.set("q", q);
    if (audience) params.set("audience", audience);
    if (sort) params.set("sort", sort);
    params.set("page", String(state.studentsPage));
    params.set("size", size);

    const data = await apiJson("/api/students?" + params.toString());
    state.studentsPage = data.page;
    state.studentsTotalPages = data.totalPages;
    state.studentsItems = data.items || [];

    $("#student-filtered-count").textContent = Number(data.totalFiltered).toLocaleString("vi-VN");
    $("#student-active-count").textContent = Number(data.activeCount).toLocaleString("vi-VN");
    $("#student-created-count").textContent = Number(data.totalProfilesCreated).toLocaleString("vi-VN");
    $("#student-page-info").textContent = `Trang ${data.page} / ${data.totalPages}`;
    $("#btn-student-prev").disabled = data.page <= 1;
    $("#btn-student-next").disabled = data.page >= data.totalPages;

    const tbody = $("#students-tbody");
    if (state.studentsItems.length === 0) {
      tbody.innerHTML = `<tr><td colspan="7" class="muted" style="text-align:center;padding:20px">Không tìm thấy học viên nào.</td></tr>`;
      return;
    }

    tbody.innerHTML = state.studentsItems
      .map((s) => `
        <tr>
          <td class="mono">${escapeHtml(s.studentId)}</td>
          <td>${escapeHtml(s.fullName)}</td>
          <td>${escapeHtml(s.birthYear)}</td>
          <td class="mono">${escapeHtml(s.phoneNumber)}</td>
          <td><span class="pill pill-neutral">${escapeHtml(s.audienceDisplay)}</span></td>
          <td>${escapeHtml(s.note || "—")}</td>
          <td class="col-actions">
            <div class="action-group">
              <button class="btn btn-sm btn-secondary" data-edit-student="${escapeHtml(s.studentId)}">Sửa</button>
              <button class="btn btn-sm btn-danger" data-delete-student="${escapeHtml(s.studentId)}">Xóa</button>
            </div>
          </td>
        </tr>`)
      .join("");
  }

  function openStudentModal(student = null) {
    state.editingStudentId = student ? student.studentId : null;
    $("#student-form-error").classList.add("hidden");
    $("#student-modal-title").textContent = student ? `Chỉnh sửa học viên ${student.studentId}` : "Thêm học viên mới";

    $("#sf-id-banner").textContent = student
      ? `Mã học viên: ${student.studentId} (cập nhật sẽ ghi log BEFORE/AFTER)`
      : "Mã học viên sẽ được hệ thống tự sinh nối tiếp (HV0001..HV10000+).";

    $("#sf-name").value = student ? student.fullName : "";
    $("#sf-birthyear").value = student ? student.birthYear : 2002;
    $("#sf-phone").value = student ? student.phoneNumber : "";
    $("#sf-audience").value = student ? student.audience : "UNIVERSITY_STUDENT";
    $("#sf-note").value = student ? (student.note || "") : "";
    updateNoteCounter();

    $("#student-modal").classList.remove("hidden");
  }

  function updateNoteCounter() {
    const len = $("#sf-note").value.length;
    const counter = $("#sf-note-counter");
    counter.textContent = `(${len} / 200)`;
    counter.style.color = len > 200 ? "var(--danger)" : "";
  }

  async function submitStudentForm(e) {
    e.preventDefault();
    const errBox = $("#student-form-error");
    errBox.classList.add("hidden");

    const payload = {
      fullName: $("#sf-name").value.trim(),
      birthYear: $("#sf-birthyear").value.trim(),
      phoneNumber: $("#sf-phone").value.trim(),
      audience: $("#sf-audience").value,
      note: $("#sf-note").value
    };

    try {
      if (state.editingStudentId) {
        await apiJson("/api/students/" + encodeURIComponent(state.editingStudentId), {
          method: "PUT",
          body: JSON.stringify(payload)
        });
        showToast(`Đã cập nhật học viên ${state.editingStudentId} (đã ghi audit log).`);
      } else {
        const res = await apiJson("/api/students", {
          method: "POST",
          body: JSON.stringify(payload)
        });
        showToast(`Đã tạo học viên ${res.student.studentId}.`);
      }
      $("#student-modal").classList.add("hidden");
      await loadOverview();
      if (state.activeTab === "students") await loadStudents();
    } catch (err) {
      errBox.textContent = err.message;
      errBox.classList.remove("hidden");
    }
  }

  // ---------------- Confirm Delete ----------------
  function openConfirm(message, onConfirm) {
    $("#confirm-message").textContent = message;
    state.confirmAction = onConfirm;
    $("#confirm-modal").classList.remove("hidden");
  }

  // ---------------- Import ----------------
  async function handleFileUpload(file, type) {
    if (!file) return;
    const endpoint = type === "courses" ? "/api/import/courses" : "/api/import/students";
    try {
      const res = await fetch(endpoint + "?filename=" + encodeURIComponent(file.name), {
        method: "POST",
        headers: { "Content-Type": "application/octet-stream" },
        body: file
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(data.error || ("Lỗi import HTTP " + res.status));
      }
      renderImportReport(data);
      await loadOverview();
      showToast(`Import xong ${data.sourceFile}: ${data.successCount} thành công, ${data.errorCount} lỗi.`);
    } catch (err) {
      showToast(err.message, "error");
    }
  }

  function renderImportReport(report) {
    $("#import-report-card").classList.remove("hidden");
    $("#report-filename").textContent = report.sourceFile;
    $("#report-total").textContent = report.totalRows;
    $("#report-success").textContent = report.successCount;
    $("#report-errors").textContent = report.errorCount;

    const errors = report.errors || [];
    if (errors.length === 0) {
      $("#report-errors-wrap").classList.add("hidden");
      $("#report-clean-msg").classList.remove("hidden");
    } else {
      $("#report-clean-msg").classList.add("hidden");
      $("#report-errors-wrap").classList.remove("hidden");
      $("#report-errors-tbody").innerHTML = errors
        .map((err) => `
          <tr>
            <td class="mono">Dòng ${escapeHtml(err.rowNumber)}</td>
            <td style="color:var(--danger);font-weight:500">${escapeHtml(err.reason)}</td>
            <td class="muted">${escapeHtml(err.rawData)}</td>
          </tr>`)
        .join("");
    }
  }

  // ---------------- Audit Logs ----------------
  async function loadLogs() {
    const params = new URLSearchParams();
    const action = $("#log-filter-action").value;
    const entity = $("#log-filter-entity").value;
    const limit = $("#log-limit").value;
    if (action) params.set("action", action);
    if (entity) params.set("entity", entity);
    if (limit) params.set("limit", limit);

    const data = await apiJson("/api/logs?" + params.toString());
    const items = data.items || [];
    const tbody = $("#logs-tbody");
    if (items.length === 0) {
      tbody.innerHTML = `<tr><td colspan="5" class="muted" style="text-align:center;padding:20px">Chưa có bản ghi log nào khớp bộ lọc.</td></tr>`;
      return;
    }

    tbody.innerHTML = items
      .map((item) => {
        const pillClass = item.action === "ADD"
          ? "pill-success"
          : item.action === "UPDATE"
            ? "pill-warning"
            : item.action === "DELETE"
              ? "pill-danger"
              : "pill-info";
        return `
          <tr>
            <td class="mono">${escapeHtml(item.timestamp)}</td>
            <td><span class="pill ${pillClass}">${escapeHtml(item.action)}</span></td>
            <td>${escapeHtml(item.entity)}</td>
            <td class="mono">${escapeHtml(item.entityId)}</td>
            <td>${formatLogDetail(item.detail)}</td>
          </tr>`;
      })
      .join("");
  }

  function formatLogDetail(detail) {
    const escaped = escapeHtml(detail);
    return escaped
      .replace("BEFORE:", '<span class="log-before">BEFORE:</span>')
      .replace("AFTER:", '<span class="log-after">AFTER:</span>');
  }

  // ---------------- Wire Events ----------------
  function initEvents() {
    $$(".nav-item").forEach((btn) => {
      btn.addEventListener("click", () => switchTab(btn.dataset.tab));
    });

    $("#btn-refresh").addEventListener("click", refreshCurrentTab);
    $("#btn-quick-add-course").addEventListener("click", () => openCourseModal(null));
    $("#btn-quick-add-student").addEventListener("click", () => openStudentModal(null));
    $("#btn-add-course").addEventListener("click", () => openCourseModal(null));
    $("#btn-add-student").addEventListener("click", () => openStudentModal(null));

    // Close modals
    $$("[data-close-modal]").forEach((btn) => {
      btn.addEventListener("click", () => $("#" + btn.dataset.closeModal).classList.add("hidden"));
    });

    // Course filters & sort
    $("#course-search").addEventListener("input", () => loadCourses().catch((e) => showToast(e.message, "error")));
    $("#course-filter-lang").addEventListener("change", (e) => {
      populateFilterLevelSelect(e.target.value, true);
      loadCourses().catch((err) => showToast(err.message, "error"));
    });
    ["#course-filter-level", "#course-sort"].forEach((sel) => {
      $(sel).addEventListener("change", () => loadCourses().catch((e) => showToast(e.message, "error")));
    });

    // Course table row actions
    $("#courses-tbody").addEventListener("click", (e) => {
      const editBtn = e.target.closest("[data-edit-course]");
      if (editBtn) {
        const course = state.courses.find((c) => c.courseCode === editBtn.dataset.editCourse);
        if (course) openCourseModal(course);
        return;
      }
      const delBtn = e.target.closest("[data-delete-course]");
      if (delBtn) {
        const code = delBtn.dataset.deleteCourse;
        openConfirm(`Bạn chắc chắn muốn xóa khóa học "${code}"?`, async () => {
          await apiJson("/api/courses/" + encodeURIComponent(code), { method: "DELETE" });
          showToast(`Đã xóa khóa học ${code}.`);
          await loadOverview();
          await loadCourses();
        });
      }
    });

    // Course modal helpers
    $("#cf-language").addEventListener("change", (e) => {
      populateCourseLevelSelect(e.target.value, $("#cf-level").value);
    });
    $$("#cf-days-chips .day-chip").forEach((chip) => {
      chip.addEventListener("click", () => {
        chip.classList.toggle("active");
        syncTextFromDayChips();
      });
    });
    $("#cf-days-text").addEventListener("input", (e) => syncDayChipsFromText(e.target.value));
    $("#cf-date-picker").addEventListener("change", (e) => {
      const formatted = isoToDdmmyyyy(e.target.value);
      if (formatted) $("#cf-date").value = formatted;
    });
    ["#cf-sessions", "#cf-minutes", "#cf-time"].forEach((sel) => {
      $(sel).addEventListener("input", updateCoursePreview);
    });
    $("#course-form").addEventListener("submit", submitCourseForm);

    // Student filters, sort, pagination
    $("#student-search").addEventListener("input", () => {
      state.studentsPage = 1;
      loadStudents().catch((e) => showToast(e.message, "error"));
    });
    ["#student-filter-audience", "#student-sort", "#student-page-size"].forEach((sel) => {
      $(sel).addEventListener("change", () => {
        state.studentsPage = 1;
        loadStudents().catch((e) => showToast(e.message, "error"));
      });
    });
    $("#btn-student-prev").addEventListener("click", () => {
      if (state.studentsPage > 1) {
        state.studentsPage--;
        loadStudents().catch((e) => showToast(e.message, "error"));
      }
    });
    $("#btn-student-next").addEventListener("click", () => {
      if (state.studentsPage < state.studentsTotalPages) {
        state.studentsPage++;
        loadStudents().catch((e) => showToast(e.message, "error"));
      }
    });

    $("#students-tbody").addEventListener("click", (e) => {
      const editBtn = e.target.closest("[data-edit-student]");
      if (editBtn) {
        const student = state.studentsItems.find((s) => s.studentId === editBtn.dataset.editStudent);
        if (student) openStudentModal(student);
        return;
      }
      const delBtn = e.target.closest("[data-delete-student]");
      if (delBtn) {
        const id = delBtn.dataset.deleteStudent;
        openConfirm(`Xóa học viên "${id}"? (Lưu ý: Tổng hồ sơ đã tạo vẫn giữ nguyên)`, async () => {
          await apiJson("/api/students/" + encodeURIComponent(id), { method: "DELETE" });
          showToast(`Đã xóa học viên ${id}.`);
          await loadOverview();
          await loadStudents();
        });
      }
    });

    $("#sf-note").addEventListener("input", updateNoteCounter);
    $("#student-form").addEventListener("submit", submitStudentForm);

    // Confirm modal
    $("#confirm-ok-btn").addEventListener("click", async () => {
      const fn = state.confirmAction;
      $("#confirm-modal").classList.add("hidden");
      state.confirmAction = null;
      if (fn) {
        try {
          await fn();
        } catch (err) {
          showToast(err.message, "error");
        }
      }
    });

    // Import drag-and-drop & file pickers
    $$("[data-pick]").forEach((btn) => {
      btn.addEventListener("click", () => $("#" + btn.dataset.pick).click());
    });
    $("#file-import-courses").addEventListener("change", (e) => {
      handleFileUpload(e.target.files[0], "courses");
      e.target.value = "";
    });
    $("#file-import-students").addEventListener("change", (e) => {
      handleFileUpload(e.target.files[0], "students");
      e.target.value = "";
    });
    $$(".dropzone").forEach((zone) => {
      zone.addEventListener("dragover", (e) => {
        e.preventDefault();
        zone.classList.add("dragover");
      });
      zone.addEventListener("dragleave", () => zone.classList.remove("dragover"));
      zone.addEventListener("drop", (e) => {
        e.preventDefault();
        zone.classList.remove("dragover");
        const file = e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files[0];
        handleFileUpload(file, zone.dataset.importType);
      });
    });

    // Logs filters & clear all
    ["#log-filter-action", "#log-filter-entity", "#log-limit"].forEach((sel) => {
      $(sel).addEventListener("change", () => loadLogs().catch((e) => showToast(e.message, "error")));
    });
    $("#btn-reload-logs").addEventListener("click", () => loadLogs().catch((e) => showToast(e.message, "error")));
    $("#btn-clear-logs").addEventListener("click", () => {
      openConfirm(
        "Bạn chắc chắn muốn xóa toàn bộ nhật ký thay đổi (logs/audit.log) để giải phóng dung lượng? Thao tác này không thể hoàn tác.",
        async () => {
          const res = await apiJson("/api/logs", { method: "DELETE" });
          showToast(`Đã xóa toàn bộ ${Number(res.clearedCount || 0).toLocaleString("vi-VN")} dòng nhật ký.`);
          await loadLogs();
        }
      );
    });
  }

  document.addEventListener("DOMContentLoaded", () => {
    populateFilterLevelSelect("", false);
    populateCourseLevelSelect("ENGLISH", 1);
    initEvents();
    refreshCurrentTab();
  });
})();

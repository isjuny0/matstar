const CSRF_TOKEN_STORAGE_KEY = "matstar.admin.csrf-token";

const state = {
    csrfToken: sessionStorage.getItem(CSRF_TOKEN_STORAGE_KEY),
    selectedReportId: null,
    selectedReportStatus: "PENDING",
    reports: [],
    isProcessing: false,
    reportListRequestVersion: 0,
    reportDetailRequestVersion: 0
};

const loginScreen = document.querySelector("#login-screen");
const consoleScreen = document.querySelector("#console-screen");
const loginForm = document.querySelector("#login-form");
const loginError = document.querySelector("#login-error");
const consoleError = document.querySelector("#console-error");
const reportList = document.querySelector("#report-list");
const reportDetail = document.querySelector("#report-detail");
const reportCount = document.querySelector("#report-count");
const reportListTitle = document.querySelector("#report-list-title");
const reportStatusTabs = document.querySelectorAll(".report-status-tab");

document.addEventListener("DOMContentLoaded", () => {
    loginForm.addEventListener("submit", login);
    document.querySelector("#logout-button").addEventListener("click", logout);
    document.querySelector("#refresh-button").addEventListener("click", loadReports);
    reportStatusTabs.forEach((tab) => tab.addEventListener("click", selectReportStatus));

    if (state.csrfToken) {
        restoreSession();
    }
});

async function restoreSession() {
    try {
        const admin = await request("/api/admin/auth/me");
        showConsole(admin);
        await loadReports();
    } catch (error) {
        clearSession();
        showLogin();
    }
}

async function login(event) {
    event.preventDefault();
    hideError(loginError);

    const formData = new FormData(loginForm);
    try {
        const admin = await request("/api/admin/auth/login", {
            method: "POST",
            body: JSON.stringify({
                email: formData.get("email"),
                password: formData.get("password")
            })
        });
        state.csrfToken = admin.csrfToken;
        sessionStorage.setItem(CSRF_TOKEN_STORAGE_KEY, state.csrfToken);
        loginForm.reset();
        showConsole(admin);
        await loadReports();
    } catch (error) {
        showError(loginError, error.message);
    }
}

async function logout() {
    try {
        await request("/api/admin/auth/logout", {method: "POST"});
    } catch (error) {
        // Expired sessions should still return the operator to the login screen.
    }
    clearSession();
    showLogin();
}

async function loadReports() {
    const requestVersion = ++state.reportListRequestVersion;
    const requestedStatus = state.selectedReportStatus;
    hideError(consoleError);
    try {
        const reports = await request(`/api/admin/reports?status=${requestedStatus}&limit=50`);
        if (requestVersion !== state.reportListRequestVersion || requestedStatus !== state.selectedReportStatus) {
            return;
        }

        state.reports = reports;
        renderReportList();

        if (state.selectedReportId !== null && reports.some((report) => report.id === state.selectedReportId)) {
            await loadReportDetail(state.selectedReportId);
        } else {
            invalidateReportDetail();
        }
    } catch (error) {
        if (requestVersion === state.reportListRequestVersion && requestedStatus === state.selectedReportStatus) {
            showError(consoleError, error.message);
        }
    }
}

function renderReportList() {
    reportListTitle.textContent = reportStatusLabel(state.selectedReportStatus);
    reportCount.textContent = String(state.reports.length);
    reportList.replaceChildren();

    if (state.reports.length === 0) {
        const empty = document.createElement("p");
        empty.className = "list-empty";
        empty.textContent = `${reportStatusLabel(state.selectedReportStatus)} 신고가 없습니다.`;
        reportList.append(empty);
        return;
    }

    state.reports.forEach((report) => {
        const button = document.createElement("button");
        button.type = "button";
        button.className = `report-row${report.id === state.selectedReportId ? " is-selected" : ""}`;
        button.disabled = state.isProcessing;
        button.addEventListener("click", () => loadReportDetail(report.id));

        const meta = document.createElement("span");
        meta.className = "report-row-meta";
        meta.textContent = `${targetLabel(report.targetType)} · ${formatDate(report.createdAt)}`;

        const reason = document.createElement("strong");
        reason.textContent = report.reason;

        const reporter = document.createElement("span");
        reporter.className = "report-row-reporter";
        reporter.textContent = `신고자 ${report.reporterNickname}`;

        button.append(meta, reason, reporter);
        reportList.append(button);
    });
}

async function loadReportDetail(reportId) {
    if (state.isProcessing) {
        return;
    }
    const requestVersion = ++state.reportDetailRequestVersion;
    const requestedStatus = state.selectedReportStatus;
    hideError(consoleError);
    try {
        const report = await request(`/api/admin/reports/${reportId}`);
        if (
                requestVersion !== state.reportDetailRequestVersion
                || requestedStatus !== state.selectedReportStatus
                || report.status !== requestedStatus
        ) {
            return;
        }

        state.selectedReportId = report.id;
        renderReportList();
        renderReportDetail(report);
    } catch (error) {
        if (requestVersion === state.reportDetailRequestVersion && requestedStatus === state.selectedReportStatus) {
            showError(consoleError, error.message);
        }
    }
}

function renderReportDetail(report) {
    reportDetail.replaceChildren();

    const heading = document.createElement("div");
    heading.className = "detail-heading";
    heading.innerHTML = `<p class="eyebrow">${targetLabel(report.targetType)}</p><h2>신고 #${report.id}</h2>`;

    const summary = document.createElement("dl");
    summary.className = "detail-summary";
    appendDefinition(summary, "신고자", report.reporterNickname);
    appendDefinition(summary, "신고 사유", report.reason);
    appendDefinition(summary, "접수 시각", formatDate(report.createdAt));

    const detailElements = [heading, summary];
    if (report.status !== "PENDING") {
        const resolutionTitle = document.createElement("h3");
        resolutionTitle.textContent = "처리 정보";

        const resolution = document.createElement("dl");
        resolution.className = "detail-summary";
        appendDefinition(resolution, "처리 상태", reportStatusLabel(report.status));
        appendDefinition(resolution, "조치 운영자", report.resolvedByAdminId ? `운영자 #${report.resolvedByAdminId}` : "기록 없음");
        appendDefinition(resolution, "처리 시각", report.resolvedAt ? formatDate(report.resolvedAt) : "기록 없음");
        appendDefinition(resolution, "처리 메모", report.resolutionNote || "메모 없음");
        detailElements.push(resolutionTitle, resolution);
    }

    const snapshotTitle = document.createElement("h3");
    snapshotTitle.textContent = "대상 스냅샷";
    const snapshot = document.createElement("pre");
    snapshot.className = "snapshot";
    snapshot.textContent = formatSnapshot(report.targetSnapshot);

    detailElements.push(snapshotTitle, snapshot);
    if (report.status === "PENDING") {
        const noteLabel = document.createElement("label");
        noteLabel.className = "resolution-note";
        noteLabel.innerHTML = "<span>처리 메모</span>";
        const note = document.createElement("textarea");
        note.id = "resolution-note";
        note.maxLength = 500;
        note.placeholder = "조치 또는 기각 사유를 남깁니다. (선택)";
        note.disabled = state.isProcessing;
        noteLabel.append(note);

        const actions = document.createElement("div");
        actions.className = "report-actions";
        if (report.targetType === "USER") {
            actions.append(createActionButton("계정 정지 후 종료", "button-danger", () => suspendProfileAndResolve(report)));
        } else if (report.targetType === "RATING") {
            actions.append(createActionButton("평점 삭제 후 종료", "button-danger", () => deleteRatingAndResolve(report)));
        }
        actions.append(createActionButton("신고 기각", "button-secondary", () => dismissReport(report)));
        detailElements.push(noteLabel, actions);
    }

    reportDetail.append(...detailElements);
}

async function suspendProfileAndResolve(report) {
    if (!confirm("대상 계정을 정지하고 신고를 종료할까요?")) {
        return;
    }
    await performAction((resolutionNote) => resolveReport(report, "SUSPEND_PROFILE", resolutionNote));
}

async function deleteRatingAndResolve(report) {
    if (!confirm("대상 평점을 삭제하고 신고를 종료할까요?")) {
        return;
    }
    await performAction((resolutionNote) => resolveReport(report, "DELETE_RATING", resolutionNote));
}

async function dismissReport(report) {
    if (!confirm("이 신고를 기각할까요?")) {
        return;
    }
    await performAction((resolutionNote) => resolveReport(report, "DISMISS", resolutionNote));
}

async function performAction(action) {
    if (state.isProcessing) {
        return;
    }
    const resolutionNote = document.querySelector("#resolution-note")?.value.trim() || null;
    setProcessing(true);
    hideError(consoleError);
    try {
        await action(resolutionNote);
        invalidateReportDetail();
        await loadReports();
    } catch (error) {
        showError(consoleError, error.message);
    } finally {
        setProcessing(false);
    }
}

function resolveReport(report, action, resolutionNote) {
    return request(`/api/admin/reports/${report.id}/resolve`, {
        method: "PATCH",
        body: JSON.stringify({
            action,
            resolutionNote
        })
    });
}

function setProcessing(isProcessing) {
    state.isProcessing = isProcessing;
    document.querySelector("#refresh-button").disabled = isProcessing;
    document.querySelectorAll(".report-status-tab, .report-row, .report-actions .button").forEach((button) => {
        button.disabled = isProcessing;
    });
}

function selectReportStatus(event) {
    const status = event.currentTarget.dataset.reportStatus;
    if (state.isProcessing || status === state.selectedReportStatus) {
        return;
    }

    state.selectedReportStatus = status;
    invalidateReportDetail();
    reportStatusTabs.forEach((tab) => {
        const isSelected = tab.dataset.reportStatus === status;
        tab.classList.toggle("is-selected", isSelected);
        tab.setAttribute("aria-pressed", String(isSelected));
    });
    loadReports();
}

async function request(path, options = {}) {
    const headers = new Headers(options.headers);
    headers.set("Accept", "application/json");
    if (options.body) {
        headers.set("Content-Type", "application/json");
    }
    if (["POST", "PUT", "PATCH", "DELETE"].includes(options.method) && state.csrfToken) {
        headers.set("X-CSRF-Token", state.csrfToken);
    }

    const response = await fetch(path, {
        ...options,
        headers,
        credentials: "same-origin"
    });
    const payload = await response.json().catch(() => null);
    if (!response.ok) {
        if (response.status === 401) {
            clearSession();
            showLogin();
        }
        throw new Error(payload?.message || "요청을 처리할 수 없습니다.");
    }
    return payload?.content;
}

function showConsole(admin) {
    document.querySelector("#admin-email").textContent = admin.email;
    loginScreen.hidden = true;
    consoleScreen.hidden = false;
}

function showLogin() {
    consoleScreen.hidden = true;
    loginScreen.hidden = false;
    invalidateReportDetail();
}

function clearSession() {
    state.csrfToken = null;
    sessionStorage.removeItem(CSRF_TOKEN_STORAGE_KEY);
}

function showError(element, message) {
    element.textContent = message;
    element.hidden = false;
}

function hideError(element) {
    element.textContent = "";
    element.hidden = true;
}

function invalidateReportDetail() {
    state.selectedReportId = null;
    state.reportDetailRequestVersion += 1;
    renderEmptyDetail();
}

function renderEmptyDetail() {
    reportDetail.replaceChildren();
    const empty = document.createElement("div");
    empty.className = "empty-state";
    empty.innerHTML = "<strong>신고를 선택하세요</strong><p>신고 내용과 대상 스냅샷을 확인한 뒤 조치할 수 있습니다.</p>";
    reportDetail.append(empty);
}

function createActionButton(label, className, handler) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = `button ${className}`;
    button.textContent = label;
    button.disabled = state.isProcessing;
    button.addEventListener("click", handler);
    return button;
}

function appendDefinition(list, term, description) {
    const dt = document.createElement("dt");
    dt.textContent = term;
    const dd = document.createElement("dd");
    dd.textContent = description;
    list.append(dt, dd);
}

function formatSnapshot(snapshot) {
    try {
        return JSON.stringify(JSON.parse(snapshot), null, 2);
    } catch (error) {
        return snapshot || "저장된 스냅샷이 없습니다.";
    }
}

function formatDate(value) {
    return new Intl.DateTimeFormat("ko-KR", {
        dateStyle: "medium",
        timeStyle: "short"
    }).format(new Date(value));
}

function targetLabel(targetType) {
    return targetType === "USER" ? "사용자 신고" : "평점 신고";
}

function reportStatusLabel(status) {
    if (status === "RESOLVED") {
        return "처리 완료";
    }
    if (status === "DISMISSED") {
        return "기각";
    }
    return "처리 대기";
}

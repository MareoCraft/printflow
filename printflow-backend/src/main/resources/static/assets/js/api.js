const PrintFlowApi = {
  getToken() {
    return localStorage.getItem("pf_token");
  },
  getUser() {
    try {
      return JSON.parse(localStorage.getItem("pf_user") || "null");
    } catch {
      return null;
    }
  },
  saveAuth(auth) {
    localStorage.setItem("pf_token", auth.accessToken);
    localStorage.setItem("pf_user", JSON.stringify(auth));
  },
  logout() {
    localStorage.removeItem("pf_token");
    localStorage.removeItem("pf_user");
    window.location.href = "/public/login.html";
  },
  async request(path, options = {}) {
    const headers = Object.assign({}, options.headers || {});
    const token = this.getToken();
    if (token && !headers["Authorization"]) {
      headers["Authorization"] = "Bearer " + token;
    }
    if (options.body && !(options.body instanceof FormData) && !headers["Content-Type"]) {
      headers["Content-Type"] = "application/json";
    }
    const resp = await fetch(path, { ...options, headers });
    const contentType = resp.headers.get("content-type") || "";
    const payload = contentType.includes("application/json") ? await resp.json() : null;
    if (!resp.ok) {
      const msg = (payload && payload.message) ? payload.message : `Request failed (HTTP ${resp.status})`;
      throw new Error(msg);
    }
    return payload ? payload.data : null;
  },
  esc(str) {
    return String(str ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  },
  statusBadge(status) {
    const map = {
      COMPLETED: "success", PRINTED: "success", PAID: "success", IDLE: "success", ACTIVE: "success", ONLINE: "success",
      QUEUED: "primary", BUSY: "warning", PRINTING: "info",
      PENDING_APPROVAL: "warning", AWAITING_PAYMENT: "warning", PENDING: "warning",
      REJECTED: "danger", CANCELLED: "secondary", FAILED: "danger", ERROR: "danger", SUSPENDED: "danger",
      UNCERTAIN_REVIEW: "dark", OFFLINE: "secondary", UNKNOWN: "secondary", UPLOADED: "info"
    };
    const color = map[String(status || "").toUpperCase()] || "secondary";
    return `<span class="badge bg-${color} pf-badge-status">${this.esc(status)}</span>`;
  },
  toast(message, type = "success") {
    let container = document.getElementById("pf-toast-container");
    if (!container) {
      container = document.createElement("div");
      container.id = "pf-toast-container";
      container.className = "position-fixed bottom-0 end-0 p-3";
      container.style.zIndex = "1090";
      document.body.appendChild(container);
    }
    const el = document.createElement("div");
    el.className = `alert alert-${type} shadow-sm mb-2 py-2 px-3`;
    el.textContent = message;
    container.appendChild(el);
    setTimeout(() => el.remove(), 4000);
  }
};

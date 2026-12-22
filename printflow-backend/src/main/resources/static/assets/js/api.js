const PrintFlowApi = {
  _activeRequests: 0,
  _getLoader() {
    let bar = document.getElementById("pf-top-loader");
    if (!bar) {
      bar = document.createElement("div");
      bar.id = "pf-top-loader";
      document.body.appendChild(bar);
    }
    return bar;
  },
  _startLoad() {
    this._activeRequests++;
    const bar = this._getLoader();
    bar.classList.remove("done");
    bar.classList.add("active");
  },
  _endLoad() {
    this._activeRequests = Math.max(0, this._activeRequests - 1);
    if (this._activeRequests === 0) {
      const bar = this._getLoader();
      bar.classList.remove("active");
      bar.classList.add("done");
      setTimeout(() => bar.classList.remove("done"), 300);
    }
  },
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
    this._startLoad();
    try {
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
    } finally {
      this._endLoad();
    }
  },
  uploadWithProgress(path, formData, onProgress) {
    this._startLoad();
    return new Promise((resolve, reject) => {
      const xhr = new XMLHttpRequest();
      xhr.open("POST", path, true);
      const token = this.getToken();
      if (token) xhr.setRequestHeader("Authorization", "Bearer " + token);
      xhr.upload.onprogress = (e) => {
        if (e.lengthComputable && typeof onProgress === "function") {
          onProgress(Math.round((e.loaded / e.total) * 100));
        }
      };
      xhr.onload = () => {
        this._endLoad();
        let payload = null;
        try { payload = JSON.parse(xhr.responseText); } catch {}
        if (xhr.status >= 200 && xhr.status < 300) {
          resolve(payload ? payload.data : null);
        } else {
          reject(new Error((payload && payload.message) || `Upload failed (HTTP ${xhr.status})`));
        }
      };
      xhr.onerror = () => {
        this._endLoad();
        reject(new Error("Network error during upload"));
      };
      xhr.send(formData);
    });
  },
  async withButtonLoading(btn, label, fn) {
    if (!btn) return fn();
    const original = btn.innerHTML;
    btn.disabled = true;
    btn.innerHTML = `<span class="spinner-border spinner-border-sm me-2" role="status"></span>${this.esc(label)}`;
    try {
      return await fn();
    } finally {
      btn.disabled = false;
      btn.innerHTML = original;
    }
  },
  skeletonRows(cols, rows = 3) {
    return Array.from({ length: rows }).map(() =>
      `<tr>${Array.from({ length: cols }).map(() => `<td><div class="pf-skeleton"></div></td>`).join("")}</tr>`
    ).join("");
  },
  esc(str) {
    return String(str ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  },
  statusBadge(status) {
    const upper = String(status || "").toUpperCase();
    const map = {
      COMPLETED: "success", PRINTED: "success", PAID: "success", IDLE: "success", ACTIVE: "success", ONLINE: "success",
      QUEUED: "primary", BUSY: "warning", PRINTING: "info",
      PENDING_APPROVAL: "warning", AWAITING_PAYMENT: "warning", PENDING: "warning",
      REJECTED: "danger", CANCELLED: "secondary", FAILED: "danger", ERROR: "danger", SUSPENDED: "danger",
      UNCERTAIN_REVIEW: "dark", OFFLINE: "secondary", UNKNOWN: "secondary", UPLOADED: "info"
    };
    const color = map[upper] || "secondary";
    const pulse = (upper === "ONLINE" || upper === "PRINTING") ? `<span class="pf-live-dot" style="background:currentColor;"></span>` : "";
    return `<span class="badge bg-${color} pf-badge-status d-inline-flex align-items-center">${pulse}${this.esc(status)}</span>`;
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
    el.className = `alert alert-${type} shadow-sm mb-2 py-2 px-3 pf-toast-item`;
    el.textContent = message;
    container.appendChild(el);
    setTimeout(() => {
      el.classList.add("hide");
      setTimeout(() => el.remove(), 260);
    }, 3800);
  }
};

// Trigger smooth top loading bar when navigating internal links
document.addEventListener("click", (e) => {
  const link = e.target.closest("a[href]");
  if (!link || link.target === "_blank" || link.hasAttribute("download")) return;
  const href = link.getAttribute("href") || "";
  if (href.startsWith("/") && !href.startsWith("/api/")) {
    PrintFlowApi._startLoad();
  }
});

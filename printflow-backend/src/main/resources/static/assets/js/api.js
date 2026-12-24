const PrintFlowApi = {
  _activeRequests: 0,
  _overlayTimer: null,
  _getOverlay() {
    let ov = document.getElementById("pf-print-overlay");
    if (!ov) {
      ov = document.createElement("div");
      ov.id = "pf-print-overlay";
      ov.innerHTML = `
        <div class="pf-printer-anim" aria-hidden="true">
          <div class="pf-printer-top"></div>
          <div class="pf-printer-body">
            <div class="pf-printer-led"></div>
            <div class="pf-printer-slot"></div>
          </div>
          <div class="pf-printer-paper">
            <div class="pf-paper-line"></div>
            <div class="pf-paper-line"></div>
            <div class="pf-paper-line"></div>
            <div class="pf-paper-line"></div>
          </div>
        </div>
        <div class="pf-print-overlay-text" id="pf-print-overlay-text">Processing...</div>`;
      document.body.appendChild(ov);
    }
    return ov;
  },
  showPrintLoader(text = "Printing your request...") {
    const ov = this._getOverlay();
    const label = ov.querySelector("#pf-print-overlay-text");
    if (label) label.textContent = text;
    ov.classList.add("show");
  },
  hidePrintLoader() {
    clearTimeout(this._overlayTimer);
    this._overlayTimer = null;
    const ov = document.getElementById("pf-print-overlay");
    if (ov) ov.classList.remove("show");
  },
  _getLoader() {
    let bar = document.getElementById("pf-top-loader");
    if (!bar) {
      bar = document.createElement("div");
      bar.id = "pf-top-loader";
      document.body.appendChild(bar);
    }
    return bar;
  },
  _startLoad(label) {
    this._activeRequests++;
    const bar = this._getLoader();
    bar.classList.remove("done");
    bar.classList.add("active");
    // Show the full printer animation overlay if a request takes > 350ms (no flicker on instant calls!)
    if (!this._overlayTimer) {
      this._overlayTimer = setTimeout(() => {
        if (this._activeRequests > 0) this.showPrintLoader(label || "Loading PrintFlow...");
      }, 350);
    }
  },
  _endLoad() {
    this._activeRequests = Math.max(0, this._activeRequests - 1);
    if (this._activeRequests === 0) {
      const bar = this._getLoader();
      bar.classList.remove("active");
      bar.classList.add("done");
      this.hidePrintLoader();
      this._releaseBusyButtons();
      setTimeout(() => bar.classList.remove("done"), 300);
    }
  },
  _markButtonBusy(btn) {
    if (!btn || btn.disabled || btn.classList.contains("pf-btn-busy") || btn.hasAttribute("data-no-loader")) return;
    btn.classList.add("pf-btn-busy");
    btn.dataset.pfWasDisabled = "0";
    btn.disabled = true;
  },
  _releaseBusyButtons() {
    document.querySelectorAll(".pf-btn-busy").forEach((btn) => {
      btn.classList.remove("pf-btn-busy");
      if (btn.dataset.pfWasDisabled !== "1") btn.disabled = false;
      delete btn.dataset.pfWasDisabled;
    });
  },
  _handleUnauthorized(path) {
    const p = String(path || "");
    if (p.includes("/api/v1/auth/login") || p.includes("/api/v1/auth/platform/login") || p.startsWith("/api/v1/public/")) {
      return;
    }
    localStorage.removeItem("pf_token");
    localStorage.removeItem("pf_user");
    if (!window.location.pathname.startsWith("/public/login.html")) {
      window.location.href = "/public/login.html?reason=session_expired";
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
    const silent = Boolean(options.silent);
    const fetchOpts = { ...options };
    delete fetchOpts.silent;
    if (!silent) this._startLoad();
    try {
      const headers = Object.assign({}, fetchOpts.headers || {});
      const token = this.getToken();
      if (token && !headers["Authorization"]) {
        headers["Authorization"] = "Bearer " + token;
      }
      if (fetchOpts.body && !(fetchOpts.body instanceof FormData) && !headers["Content-Type"]) {
        headers["Content-Type"] = "application/json";
      }
      const resp = await fetch(path, { ...fetchOpts, headers });
      const contentType = resp.headers.get("content-type") || "";
      const payload = contentType.includes("application/json") ? await resp.json() : null;
      if (!resp.ok) {
        if (resp.status === 401) {
          this._handleUnauthorized(path);
        }
        const msg = (payload && payload.message) ? payload.message : `Request failed (HTTP ${resp.status})`;
        throw new Error(msg);
      }
      return payload ? payload.data : null;
    } finally {
      if (!silent) this._endLoad();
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
          if (xhr.status === 401) {
            this._handleUnauthorized(path);
          }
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

// Trigger smooth printer loading animation on internal page navigations
document.addEventListener("click", (e) => {
  if (e.metaKey || e.ctrlKey || e.shiftKey || e.altKey || e.button !== 0) return;
  const link = e.target.closest("a[href]");
  if (link && link.target !== "_blank" && !link.hasAttribute("download")) {
    const href = link.getAttribute("href") || "";
    if (href.startsWith("/") && !href.startsWith("/api/")) {
      PrintFlowApi.showPrintLoader("Opening page...");
      PrintFlowApi._getLoader().classList.add("active");
      return;
    }
  }
  // IMPORTANT: Never disable submit buttons during 'click' — disabling a submit button in its
  // click handler cancels the browser's form 'submit' event! Submit buttons are handled below.
  const btn = e.target.closest("button");
  if (!btn) return;
  const isSubmit = btn.type === "submit" || (btn.form && (!btn.hasAttribute("type") || btn.getAttribute("type").toLowerCase() === "submit"));
  if (isSubmit) return;
  if (btn.onclick && !btn.classList.contains("pf-nav-link") && !btn.classList.contains("navbar-toggler")) {
    PrintFlowApi._markButtonBusy(btn);
    setTimeout(() => {
      if (PrintFlowApi._activeRequests === 0) PrintFlowApi._releaseBusyButtons();
    }, 600);
  }
});

// Automatic busy state on every form submit (runs in bubble phase after form listeners start requests)
document.addEventListener("submit", (e) => {
  const submitBtn = e.submitter || e.target.querySelector("button[type='submit'], button:not([type])");
  if (submitBtn) {
    PrintFlowApi._markButtonBusy(submitBtn);
    setTimeout(() => {
      if (PrintFlowApi._activeRequests === 0) PrintFlowApi._releaseBusyButtons();
    }, 600);
  }
});

// Hide printer overlay when returning via browser Back/Forward cache
window.addEventListener("pageshow", () => {
  PrintFlowApi.hidePrintLoader();
  PrintFlowApi._releaseBusyButtons();
});

/* Faircopy 原型 — 共享交互脚本（无依赖，可直接 file:// 打开） */
(function () {
  "use strict";

  /* ---------- 图标雪碧图 ---------- */
  const ICONS = {
    "i-grid":
      '<rect x="3" y="3" width="7" height="7" rx="1.6"/><rect x="14" y="3" width="7" height="7" rx="1.6"/><rect x="14" y="14" width="7" height="7" rx="1.6"/><rect x="3" y="14" width="7" height="7" rx="1.6"/>',
    "i-users":
      '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>',
    "i-audit":
      '<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6"/><path d="M8 13h8"/><path d="M8 17h6"/>',
    "i-search": '<circle cx="11" cy="11" r="7"/><path d="m21 21-4.3-4.3"/>',
    "i-search-empty": '<circle cx="11" cy="11" r="7"/><path d="m21 21-4.3-4.3"/><path d="M8.5 11h5"/>',
    "i-plus": '<path d="M12 5v14"/><path d="M5 12h14"/>',
    "i-chevron-down": '<path d="m6 9 6 6 6-6"/>',
    "i-chevron-right": '<path d="m9 6 6 6-6 6"/>',
    "i-chevron-up": '<path d="m18 15-6-6-6 6"/>',
    "i-arrow-left": '<path d="M19 12H5"/><path d="m12 19-7-7 7-7"/>',
    "i-arrow-right": '<path d="M5 12h14"/><path d="m12 5 7 7-7 7"/>',
    "i-external":
      '<path d="M15 3h6v6"/><path d="M10 14 21 3"/><path d="M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"/>',
    "i-file":
      '<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6"/>',
    "i-folder":
      '<path d="M4 20h16a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13c0 1.1.9 2 2 2Z"/>',
    "i-braces":
      '<path d="M8 3H7a2 2 0 0 0-2 2v5a2 2 0 0 1-2 2 2 2 0 0 1 2 2v5c0 1.1.9 2 2 2h1"/><path d="M16 3h1a2 2 0 0 1 2 2v5c0 1.1.9 2 2 2a2 2 0 0 1-2 2v5a2 2 0 0 1-2 2h-1"/>',
    "i-lock":
      '<rect x="3" y="11" width="18" height="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/>',
    "i-globe":
      '<circle cx="12" cy="12" r="9"/><path d="M3 12h18"/><path d="M12 3a14.5 14.5 0 0 1 0 18 14.5 14.5 0 0 1 0-18z"/>',
    "i-check": '<path d="M20 6 9 17l-5-5"/>',
    "i-check-circle": '<circle cx="12" cy="12" r="9"/><path d="m8.5 12.5 2.5 2.5 4.5-5"/>',
    "i-info": '<circle cx="12" cy="12" r="9"/><path d="M12 16v-4"/><path d="M12 8h.01"/>',
    "i-alert":
      '<path d="m21.7 18-8-14a2 2 0 0 0-3.4 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.7-3Z"/><path d="M12 9v4"/><path d="M12 17h.01"/>',
    "i-clock": '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
    "i-upload":
      '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><path d="m17 8-5-5-5 5"/><path d="M12 3v12"/>',
    "i-download":
      '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><path d="m7 10 5 5 5-5"/><path d="M12 15V3"/>',
    "i-copy":
      '<rect x="9" y="9" width="12" height="12" rx="2"/><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/>',
    "i-eye":
      '<path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12Z"/><circle cx="12" cy="12" r="3"/>',
    "i-eye-off":
      '<path d="M9.9 4.24A9.1 9.1 0 0 1 12 4c6.5 0 10 8 10 8a18.5 18.5 0 0 1-2.16 3.19"/><path d="M6.61 6.61A13.5 13.5 0 0 0 2 12s3.5 8 10 8a9.7 9.7 0 0 0 5.39-1.61"/><path d="M14.12 14.12a3 3 0 1 1-4.24-4.24"/><path d="M2 2l20 20"/>',
    "i-logout":
      '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><path d="m16 17 5-5-5-5"/><path d="M21 12H9"/>',
    "i-menu": '<path d="M4 6h16"/><path d="M4 12h16"/><path d="M4 18h16"/>',
    "i-x": '<path d="M18 6 6 18"/><path d="m6 6 12 12"/>',
    "i-sliders":
      '<path d="M4 6h8"/><path d="M16 6h4"/><path d="M4 12h3"/><path d="M11 12h9"/><path d="M4 18h11"/><path d="M19 18h1"/><circle cx="14" cy="6" r="2"/><circle cx="9" cy="12" r="2"/><circle cx="17" cy="18" r="2"/>',
    "i-more":
      '<circle cx="5" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="19" cy="12" r="1.4" fill="currentColor" stroke="none"/>',
    "i-grip":
      '<circle cx="9" cy="6" r="1.2" fill="currentColor" stroke="none"/><circle cx="15" cy="6" r="1.2" fill="currentColor" stroke="none"/><circle cx="9" cy="12" r="1.2" fill="currentColor" stroke="none"/><circle cx="15" cy="12" r="1.2" fill="currentColor" stroke="none"/><circle cx="9" cy="18" r="1.2" fill="currentColor" stroke="none"/><circle cx="15" cy="18" r="1.2" fill="currentColor" stroke="none"/>',
    "i-link":
      '<path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"/><path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"/>',
    "i-image":
      '<rect x="3" y="3" width="18" height="18" rx="2"/><circle cx="9" cy="9" r="2"/><path d="m21 15-3.09-3.09a2 2 0 0 0-2.82 0L6 21"/>',
    "i-paperclip":
      '<path d="m21.44 11.05-9.19 9.19a6 6 0 0 1-8.49-8.49l9.19-9.19a4 4 0 0 1 5.66 5.66l-9.2 9.19a2 2 0 0 1-2.83-2.83l8.49-8.48"/>',
    "i-list":
      '<path d="M8 6h13"/><path d="M8 12h13"/><path d="M8 18h13"/><path d="M3 6h.01"/><path d="M3 12h.01"/><path d="M3 18h.01"/>',
    "i-hash":
      '<path d="M4 9h16"/><path d="M4 15h16"/><path d="M10 3 8 21"/><path d="M16 3l-2 18"/>',
    "i-code": '<path d="m16 18 6-6-6-6"/><path d="m8 6-6 6 6 6"/>',
    "i-mail":
      '<rect x="2" y="4" width="20" height="16" rx="2"/><path d="m22 7-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7"/>',
    "i-key":
      '<circle cx="7.5" cy="15.5" r="4.5"/><path d="m10.7 12.3 8.8-8.8"/><path d="m17 6 2.5 2.5"/><path d="m14.5 8.5 2.5 2.5"/>',
    "i-palette":
      '<circle cx="13.5" cy="6.5" r=".9" fill="currentColor" stroke="none"/><circle cx="17.5" cy="10.5" r=".9" fill="currentColor" stroke="none"/><circle cx="8.5" cy="7.5" r=".9" fill="currentColor" stroke="none"/><circle cx="6.5" cy="12.5" r=".9" fill="currentColor" stroke="none"/><path d="M12 2C6.5 2 2 6.5 2 12s4.5 10 10 10c.93 0 1.65-.75 1.65-1.69 0-.44-.18-.84-.44-1.13-.29-.29-.44-.65-.44-1.12a1.64 1.64 0 0 1 1.67-1.67h2c3.05 0 5.56-2.5 5.56-5.55C22 6.01 17.46 2 12 2z"/>',
    "i-terminal": '<path d="m4 17 6-6-6-6"/><path d="M12 19h8"/>',
    "i-shield":
      '<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="m9 12 2 2 4-4"/>',
    "i-book":
      '<path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20"/><path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z"/>',
    "i-zap": '<path d="M13 2 3 14h9l-1 8 10-12h-9l1-8z"/>',
    "i-trash":
      '<path d="M3 6h18"/><path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6"/><path d="M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"/><path d="M10 11v6"/><path d="M14 11v6"/>',
    "i-pencil":
      '<path d="M17 3a2.85 2.83 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5Z"/><path d="m15 5 4 4"/>',
    "i-calendar":
      '<rect x="3" y="4" width="18" height="18" rx="2"/><path d="M16 2v4"/><path d="M8 2v4"/><path d="M3 10h18"/>',
    "i-filter": '<path d="M22 3H2l8 9.46V19l4 2v-8.54L22 3z"/>',
    "i-refresh":
      '<path d="M3 12a9 9 0 0 1 15-6.7L21 8"/><path d="M21 3v5h-5"/><path d="M21 12a9 9 0 0 1-15 6.7L3 16"/><path d="M3 21v-5h5"/>',
    "i-history":
      '<path d="M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8"/><path d="M3 3v5h5"/><path d="M12 7v5l4 2"/>',
    "i-home":
      '<path d="m3 9 9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/><path d="M9 22V12h6v10"/>',
    "i-layers":
      '<path d="m12 2 10 5-10 5L2 7l10-5z"/><path d="m2 17 10 5 10-5"/><path d="m2 12 10 5 10-5"/>',
    "i-command":
      '<path d="M18 3a3 3 0 0 0-3 3v12a3 3 0 0 0 3 3 3 3 0 0 0 3-3 3 3 0 0 0-3-3H6a3 3 0 0 0-3 3 3 3 0 0 0 3 3 3 3 0 0 0 3-3V6a3 3 0 0 0-3-3 3 3 0 0 0-3 3 3 3 0 0 0 3 3h12a3 3 0 0 0 3-3 3 3 0 0 0-3-3z"/>',
    "i-tag":
      '<path d="M12 2H2v10l9.29 9.29a1 1 0 0 0 1.42 0l8.58-8.58a1 1 0 0 0 0-1.42z"/><circle cx="7" cy="7" r="1.5"/>',
  };

  const sprite = document.createElement("div");
  sprite.style.display = "none";
  sprite.setAttribute("aria-hidden", "true");
  sprite.innerHTML =
    '<svg xmlns="http://www.w3.org/2000/svg">' +
    Object.keys(ICONS)
      .map(
        (id) =>
          `<symbol id="${id}" viewBox="0 0 24 24">${ICONS[id]}</symbol>`,
      )
      .join("") +
    "</svg>";
  document.body.prepend(sprite);

  /* ---------- 工具 ---------- */
  const $ = (sel, root) => (root || document).querySelector(sel);
  const $$ = (sel, root) => Array.from((root || document).querySelectorAll(sel));

  function escapeHtml(text) {
    return String(text)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  }

  /* 主题参数：在页面间跳转时保留 ?theme=，不依赖本地存储也能工作 */
  function withTheme(href) {
    if (!href || !window.FC_THEME) return href;
    if (
      href.startsWith("#") ||
      href.startsWith("//") ||
      /^[a-zA-Z][a-zA-Z0-9+.-]*:/.test(href)
    ) {
      return href;
    }
    if (!/\.html(?:[?#]|$)/.test(href)) return href;
    const hashIndex = href.indexOf("#");
    const base = hashIndex >= 0 ? href.slice(0, hashIndex) : href;
    const hash = hashIndex >= 0 ? href.slice(hashIndex) : "";
    const qIndex = base.indexOf("?");
    const path = qIndex >= 0 ? base.slice(0, qIndex) : base;
    const params = new URLSearchParams(
      qIndex >= 0 ? base.slice(qIndex + 1) : "",
    );
    params.set("theme", window.FC_THEME);
    return path + "?" + params.toString() + hash;
  }
  window.fcWithTheme = withTheme;
  function syncThemeLinks() {
    $$("a[href]").forEach((a) => {
      if (a.closest(".theme-card")) return;
      const href = a.getAttribute("href");
      const next = withTheme(href);
      if (next !== href) a.setAttribute("href", next);
    });
  }
  if (window.FC_THEME) {
    syncThemeLinks();
    document.addEventListener("click", (event) => {
      const a =
        event.target.closest ? event.target.closest("a[href]") : null;
      if (
        !a ||
        a.closest(".theme-card") ||
        event.defaultPrevented ||
        event.button !== 0 ||
        event.metaKey ||
        event.ctrlKey ||
        event.shiftKey ||
        event.altKey
      ) {
        return;
      }
      const href = a.getAttribute("href");
      const next = withTheme(href);
      if (next !== href) a.setAttribute("href", next);
    });
    document.addEventListener("fcthemechange", syncThemeLinks);
  }

  function highlight(text, query) {
    const safe = escapeHtml(text);
    const q = query.trim();
    if (!q) return safe;
    const escaped = q.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
    return safe.replace(new RegExp(escaped, "gi"), (m) => `<mark>${m}</mark>`);
  }

  /* ---------- Toast ---------- */
  let toastRegion = $(".toast-region");
  function toast(message, options) {
    if (!toastRegion) {
      toastRegion = document.createElement("div");
      toastRegion.className = "toast-region";
      toastRegion.setAttribute("aria-live", "polite");
      document.body.appendChild(toastRegion);
    }
    const kind = options && options.warn ? "warn" : "ok";
    const el = document.createElement("div");
    el.className = "toast" + (kind === "warn" ? " warn" : "");
    el.setAttribute("role", "status");
    el.innerHTML = `<svg class="icon"><use href="#${
      kind === "warn" ? "i-info" : "i-check-circle"
    }"/></svg><span>${escapeHtml(message)}</span>`;
    toastRegion.appendChild(el);
    setTimeout(() => {
      el.classList.add("leaving");
      setTimeout(() => el.remove(), 200);
    }, 3400);
  }
  window.fcToast = toast;
  window.fcEscapeHtml = escapeHtml;

  /* ---------- 对话框 ---------- */
  document.addEventListener("click", (event) => {
    const opener = event.target.closest("[data-open-dialog]");
    if (opener) {
      event.preventDefault();
      const dialog = document.getElementById(
        opener.getAttribute("data-open-dialog"),
      );
      if (dialog && typeof dialog.showModal === "function") {
        dialog.showModal();
        const autofocus = $("[autofocus]", dialog);
        if (autofocus) setTimeout(() => autofocus.focus(), 30);
      }
      return;
    }
    const closer = event.target.closest("[data-close-dialog]");
    if (closer) {
      const dialog = closer.closest("dialog");
      if (dialog) dialog.close();
    }
  });

  $$("dialog").forEach((dialog) => {
    dialog.addEventListener("click", (event) => {
      if (event.target === dialog) dialog.close();
    });
  });

  /* ---------- 侧栏 / 门户导航 ---------- */
  $$("[data-sidebar-toggle]").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.body.classList.toggle("sidebar-open");
    });
  });
  $$(".sidebar-scrim, [data-sidebar-close]").forEach((el) => {
    el.addEventListener("click", () =>
      document.body.classList.remove("sidebar-open"),
    );
  });

  $$("[data-portal-nav-toggle]").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.body.classList.toggle("portal-nav-open");
    });
  });
  $$(".portal-sidebar-scrim, .portal-sidebar a").forEach((el) => {
    if (el.tagName === "A") {
      el.addEventListener("click", () =>
        document.body.classList.remove("portal-nav-open"),
      );
    } else {
      el.addEventListener("click", () =>
        document.body.classList.remove("portal-nav-open"),
      );
    }
  });

  /* ---------- 标签页 ---------- */
  $$("[data-tab-root]").forEach((root) => {
    const tabs = $$("[data-tab]", root);
    const panels = $$("[data-tab-panel]", root);

    function activate(name) {
      tabs.forEach((tab) => {
        const on = tab.getAttribute("data-tab") === name;
        tab.setAttribute("aria-selected", on ? "true" : "false");
        tab.tabIndex = on ? 0 : -1;
      });
      panels.forEach((panel) => {
        panel.hidden = panel.getAttribute("data-tab-panel") !== name;
      });
    }

    tabs.forEach((tab, index) => {
      tab.addEventListener("click", () => {
        activate(tab.getAttribute("data-tab"));
      });
      tab.addEventListener("keydown", (event) => {
        if (event.key !== "ArrowRight" && event.key !== "ArrowLeft") return;
        event.preventDefault();
        const next =
          (index +
            (event.key === "ArrowRight" ? 1 : -1) +
            tabs.length) %
          tabs.length;
        tabs[next].focus();
        activate(tabs[next].getAttribute("data-tab"));
      });
    });

    const hash = window.location.hash.replace("#", "");
    if (hash && tabs.some((t) => t.getAttribute("data-tab") === hash)) {
      activate(hash);
    } else if (tabs.length) {
      activate(tabs[0].getAttribute("data-tab"));
    }
  });

  /* ---------- 版本下拉 ---------- */
  $$("[data-version-toggle]").forEach((btn) => {
    const menu = document.getElementById(btn.getAttribute("aria-controls"));
    if (!menu) return;
    btn.addEventListener("click", (event) => {
      event.stopPropagation();
      const open = menu.classList.toggle("open");
      btn.setAttribute("aria-expanded", open ? "true" : "false");
    });
    document.addEventListener("click", (event) => {
      if (!menu.contains(event.target) && event.target !== btn) {
        menu.classList.remove("open");
        btn.setAttribute("aria-expanded", "false");
      }
    });
    document.addEventListener("keydown", (event) => {
      if (event.key === "Escape") {
        menu.classList.remove("open");
        btn.setAttribute("aria-expanded", "false");
      }
    });
  });

  /* ---------- 代码块：复制 & 语言切换 ---------- */
  $$(".copy-btn").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const block = btn.closest(".code-block");
      const visible =
        $(".code-panel:not([hidden]) pre", block) || $("pre", block);
      const text = visible ? visible.innerText : "";
      try {
        await navigator.clipboard.writeText(text);
      } catch (e) {
        const area = document.createElement("textarea");
        area.value = text;
        document.body.appendChild(area);
        area.select();
        try {
          document.execCommand("copy");
        } catch (err) {
          /* ignore */
        }
        area.remove();
      }
      const original = btn.innerHTML;
      btn.innerHTML = '<svg class="icon"><use href="#i-check"/></svg>已复制';
      setTimeout(() => {
        btn.innerHTML = original;
      }, 1600);
    });
  });

  $$("[data-code-tabs]").forEach((block) => {
    const tabs = $$(".code-tab", block);
    const panels = $$(".code-panel", block);
    tabs.forEach((tab) => {
      tab.addEventListener("click", () => {
        const name = tab.getAttribute("data-code-tab");
        tabs.forEach((t) =>
          t.setAttribute("aria-selected", t === tab ? "true" : "false"),
        );
        panels.forEach((p) => {
          p.hidden = p.getAttribute("data-code-panel") !== name;
        });
      });
    });
  });

  $$("[data-endpoint-toggle]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const card = btn.closest(".endpoint");
      const open = card.classList.toggle("open");
      btn.setAttribute("aria-expanded", open ? "true" : "false");
    });
  });

  $$(".portal-nav-group-head .portal-nav-toggle").forEach((btn) => {
    btn.addEventListener("click", () => {
      const group = btn.closest(".portal-nav-group");
      group.classList.toggle("open");
      const expanded = group.classList.contains("open");
      btn.setAttribute("aria-expanded", expanded ? "true" : "false");
    });
  });

  /* ---------- 门户搜索（⌘K） ---------- */
  const searchDialog = document.getElementById("search-dialog");
  if (searchDialog) {
    const dataEl = document.getElementById("portal-search-data");
    const items = dataEl ? JSON.parse(dataEl.textContent || "[]") : [];
    const input = $("[data-search-input]", searchDialog);
    const resultsEl = $("[data-search-results]", searchDialog);
    const countEl = $("[data-search-count]", searchDialog);
    let activeIndex = 0;
    let visible = [];

    function render() {
      const query = input.value.trim();
      const q = query.toLowerCase();
      visible = items.filter((item) => {
        if (!q) return true;
        return `${item.title} ${item.path || ""} ${item.method || ""} ${
          item.sub || ""
        } ${item.keywords || ""}`
          .toLowerCase()
          .includes(q);
      });
      activeIndex = 0;

      const pages = visible.filter((i) => i.type === "page");
      const ops = visible.filter((i) => i.type === "operation");
      let html = "";

      if (visible.length === 0) {
        resultsEl.innerHTML = `<div class="search-empty">没有找到与 “${escapeHtml(
          query,
        )}” 相关的页面或 API 操作。<br/>试试更短的关键词，例如「支付」「认证」「webhook」。</div>`;
      } else {
        if (pages.length) {
          html += `<div class="search-group-title">页面</div>`;
          html += pages
            .map((item, idx) => {
              const globalIdx = visible.indexOf(item);
              return itemHtml(item, globalIdx, query, false);
            })
            .join("");
        }
        if (ops.length) {
          html += `<div class="search-group-title">API 操作</div>`;
          html += ops
            .map((item) => {
              const globalIdx = visible.indexOf(item);
              return itemHtml(item, globalIdx, query, true);
            })
            .join("");
        }
        resultsEl.innerHTML = html;
      }
      if (countEl) {
        countEl.textContent =
          visible.length === 0
            ? "0 条结果"
            : `找到 ${visible.length} 条结果 · 仅在当前版本（v2.1）的已发布公开内容中搜索`;
      }
      highlightActive();
    }

    function itemHtml(item, globalIdx, query, isApi) {
      const titleHtml = isApi
        ? `<span class="method method-${(item.method || "get").toLowerCase()}">${escapeHtml(
            item.method || "",
          )}</span> <span class="mono">${highlight(item.path || "", query)}</span>`
        : highlight(item.title, query);
      return `<div class="search-item" data-index="${globalIdx}" role="option">
        <div class="search-item-icon ${isApi ? "api" : ""}">
          <svg class="icon"><use href="#${isApi ? "i-braces" : "i-file"}"/></svg>
        </div>
        <div class="search-item-main">
          <div class="search-item-title">${titleHtml}${
            !isApi && item.badge
              ? `<span class="badge badge-neutral">${escapeHtml(item.badge)}</span>`
              : ""
          }</div>
          <div class="search-item-sub">${highlight(
            isApi ? item.title + (item.sub ? " · " + item.sub : "") : item.sub || "",
            query,
          )}</div>
        </div>
        <span class="enter">↵</span>
      </div>`;
    }

    function highlightActive() {
      $$(".search-item", resultsEl).forEach((el, idx) => {
        el.classList.toggle("active", idx === activeIndex);
        if (idx === activeIndex) el.scrollIntoView({ block: "nearest" });
      });
    }

    function go(index) {
      const item = visible[index];
      if (!item) return;
      searchDialog.close();
      window.location.href = withTheme(item.href);
    }

    input.addEventListener("input", render);
    resultsEl.addEventListener("click", (event) => {
      const row = event.target.closest(".search-item");
      if (!row) return;
      go(Number(row.getAttribute("data-index")));
    });
    input.addEventListener("keydown", (event) => {
      if (event.key === "ArrowDown") {
        event.preventDefault();
        activeIndex = Math.min(activeIndex + 1, visible.length - 1);
        highlightActive();
      } else if (event.key === "ArrowUp") {
        event.preventDefault();
        activeIndex = Math.max(activeIndex - 1, 0);
        highlightActive();
      } else if (event.key === "Enter") {
        event.preventDefault();
        go(activeIndex);
      }
    });

    searchDialog.addEventListener("close", () => {
      input.value = "";
      render();
    });

    function openSearch() {
      if (!searchDialog.open) searchDialog.showModal();
      setTimeout(() => input.focus(), 30);
      render();
    }

    $$("[data-open-portal-search]").forEach((btn) => {
      btn.addEventListener("click", (event) => {
        event.preventDefault();
        openSearch();
      });
    });

    document.addEventListener("keydown", (event) => {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === "k") {
        event.preventDefault();
        openSearch();
      }
    });

    render();
  }

  /* ---------- 工作区快搜 ---------- */
  const quickDialog = document.getElementById("quick-search-dialog");
  if (quickDialog) {
    const input = $("[data-quick-input]", quickDialog);
    const links = $$("[data-quick-link]", quickDialog);
    let activeIndex = 0;

    function filter() {
      const q = input.value.trim().toLowerCase();
      const shown = [];
      links.forEach((link) => {
        const match =
          !q || link.textContent.toLowerCase().includes(q);
        link.style.display = match ? "" : "none";
        link.classList.remove("active");
        if (match) shown.push(link);
      });
      activeIndex = 0;
      if (shown[0]) shown[0].classList.add("active");
    }

    function shownLinks() {
      return links.filter((l) => l.style.display !== "none");
    }

    input.addEventListener("input", filter);
    input.addEventListener("keydown", (event) => {
      const shown = shownLinks();
      if (event.key === "ArrowDown" || event.key === "ArrowUp") {
        event.preventDefault();
        if (!shown.length) return;
        activeIndex =
          (activeIndex + (event.key === "ArrowDown" ? 1 : -1) + shown.length) %
          shown.length;
        links.forEach((l) => l.classList.remove("active"));
        shown[activeIndex].classList.add("active");
        shown[activeIndex].scrollIntoView({ block: "nearest" });
      } else if (event.key === "Enter") {
        event.preventDefault();
        if (shown[activeIndex]) {
          quickDialog.close();
          window.location.href = withTheme(shown[activeIndex].getAttribute("href"));
        }
      }
    });
    quickDialog.addEventListener("close", () => {
      input.value = "";
      filter();
    });
    $$("[data-open-quick-search]").forEach((btn) => {
      btn.addEventListener("click", (event) => {
        event.preventDefault();
        if (typeof quickDialog.showModal === "function") {
          quickDialog.showModal();
          setTimeout(() => input.focus(), 30);
          filter();
        }
      });
    });
    document.addEventListener("keydown", (event) => {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === "k") {
        event.preventDefault();
        if (!quickDialog.open && typeof quickDialog.showModal === "function") {
          quickDialog.showModal();
          setTimeout(() => input.focus(), 30);
          filter();
        }
      }
    });
  }

  /* ---------- 主题切换器 ---------- */
  const THEME_OPTIONS = [
    { id: "cobalt", name: "靛蓝", en: "Cobalt", desc: "冷调科技", p: "#f2f5fa", s: "#0d1a32", a: "#2350de" },
    { id: "spruce", name: "松间", en: "Spruce", desc: "自然编辑", p: "#f0f4ee", s: "#0e211a", a: "#1c6b4f" },
    { id: "iris", name: "鸢尾", en: "Iris", desc: "现代创意", p: "#f4f2f9", s: "#151026", a: "#5b3fd1" },
    { id: "graphite", name: "石墨", en: "Graphite", desc: "极简锋芒", p: "#f3f4f4", s: "#111111", a: "#18181b" },
  ];

  function buildThemeSwitch(compact) {
    const wrap = document.createElement("div");
    wrap.className = "theme-switch" + (compact ? " compact" : "");
    wrap.innerHTML = `
      <button class="theme-switch-btn" type="button" aria-haspopup="true" aria-expanded="false">
        <svg class="icon"><use href="#i-palette"/></svg>
        <span class="theme-switch-label"></span>
        <svg class="icon icon-sm theme-switch-caret"><use href="#i-chevron-down"/></svg>
      </button>
      <div class="theme-pop" role="menu" aria-label="配色方案" hidden>
        <div class="theme-pop-head"><span>配色方案</span><em>自动记忆</em></div>
        ${THEME_OPTIONS.map(
          (t) => `
          <button class="theme-opt" type="button" role="menuitemradio" aria-checked="false" data-set-theme="${t.id}">
            <span class="theme-chip" style="--sw-p:${t.p};--sw-s:${t.s};--sw-a:${t.a}"></span>
            <span class="theme-opt-text"><b>${t.name}</b><em>${t.en} · ${t.desc}</em></span>
            <svg class="icon theme-opt-check"><use href="#i-check"/></svg>
          </button>`,
        ).join("")}
        <div class="theme-pop-foot">
          <a href="themes.html">并排对比四套方案<svg class="icon icon-sm"><use href="#i-arrow-right"/></svg></a>
        </div>
      </div>`;
    return wrap;
  }

  const themeSwitches = [];
  function closeThemePops() {
    themeSwitches.forEach((sw) => {
      const pop = sw.querySelector(".theme-pop");
      const btn = sw.querySelector(".theme-switch-btn");
      if (pop) pop.hidden = true;
      if (btn) btn.setAttribute("aria-expanded", "false");
    });
  }

  function positionThemePop(sw) {
    const btn = sw.querySelector(".theme-switch-btn");
    const pop = sw.querySelector(".theme-pop");
    if (!btn || !pop || pop.hidden) return;
    const btnRect = btn.getBoundingClientRect();
    const swRect = sw.getBoundingClientRect();
    const margin = 12;
    const gap = 8;
    const w = pop.offsetWidth;
    const h = pop.offsetHeight;
    let left = btnRect.right - w;
    left = Math.max(margin, Math.min(left, window.innerWidth - w - margin));
    let top = btnRect.bottom + gap;
    if (top + h > window.innerHeight - margin) {
      top = Math.max(margin, btnRect.top - h - gap);
    }
    /* 使用相对 .theme-switch 的坐标：即使祖先带有 backdrop-filter，定位也保持一致 */
    pop.style.left = Math.round(left - swRect.left) + "px";
    pop.style.top = Math.round(top - swRect.top) + "px";
  }

  function syncThemeUI(theme) {
    const meta = THEME_OPTIONS.find((t) => t.id === theme) || THEME_OPTIONS[0];
    themeSwitches.forEach((sw) => {
      const label = sw.querySelector(".theme-switch-label");
      if (label) label.textContent = meta.name;
      const btn = sw.querySelector(".theme-switch-btn");
      if (btn) {
        btn.setAttribute("aria-label", `切换配色方案，当前：${meta.name} · ${meta.en}`);
        btn.title = `切换配色方案（当前：${meta.name}）`;
      }
      sw.querySelectorAll(".theme-opt").forEach((opt) => {
        opt.setAttribute(
          "aria-checked",
          opt.getAttribute("data-set-theme") === theme ? "true" : "false",
        );
      });
    });
    $$("[data-theme-current]").forEach((tag) => {
      const on = tag.getAttribute("data-theme-current") === theme;
      tag.hidden = !on;
      const card = tag.closest(".theme-card");
      if (card) card.classList.toggle("is-current", on);
    });
    const currentName = document.getElementById("current-theme-name");
    if (currentName) {
      currentName.textContent =
        (window.FC_THEME_FULL_NAMES || {})[theme] || meta.en;
    }
  }

  (function mountThemeSwitch() {
    const themesActions = document.querySelector(".themes-top-actions");
    const topbar = document.querySelector(".topbar");
    const editorActions = document.querySelector(".editor-actions");
    const portalActions = document.querySelector(".portal-header-actions");

    let compact = false;
    let switcher;
    if (themesActions) {
      const current = themesActions.querySelector(".themes-current");
      if (current) current.hidden = true;
      switcher = buildThemeSwitch(false);
      themesActions.prepend(switcher);
    } else if (topbar) {
      switcher = buildThemeSwitch(false);
      const portalLink = topbar.querySelector(".topbar-link");
      if (portalLink) portalLink.before(switcher);
      else topbar.appendChild(switcher);
    } else if (editorActions) {
      compact = true;
      switcher = buildThemeSwitch(true);
      editorActions.prepend(switcher);
    } else if (portalActions) {
      compact = true;
      switcher = buildThemeSwitch(true);
      portalActions.appendChild(switcher);
    } else {
      switcher = buildThemeSwitch(false);
      switcher.classList.add("theme-switch-fixed");
      document.body.appendChild(switcher);
    }
    if (compact) switcher.classList.add("compact");
    themeSwitches.push(switcher);

    const btn = switcher.querySelector(".theme-switch-btn");
    const pop = switcher.querySelector(".theme-pop");
    btn.addEventListener("click", (event) => {
      event.stopPropagation();
      const willOpen = pop.hidden;
      closeThemePops();
      if (willOpen) {
        pop.hidden = false;
        btn.setAttribute("aria-expanded", "true");
        positionThemePop(switcher);
      }
    });
    window.addEventListener("resize", closeThemePops);
    pop.addEventListener("click", (event) => {
      const opt = event.target.closest("[data-set-theme]");
      if (!opt) return;
      const id = opt.getAttribute("data-set-theme");
      if (typeof window.fcApplyTheme === "function") {
        window.fcApplyTheme(id);
      } else {
        document.documentElement.setAttribute("data-theme", id);
        window.FC_THEME = id;
        try {
          window.localStorage.setItem("fc-theme", id);
        } catch (e) {
          /* ignore */
        }
        syncThemeUI(id);
      }
      const meta = THEME_OPTIONS.find((t) => t.id === id);
      if (meta) toast(`已切换为「${meta.name} · ${meta.en}」配色`);
      closeThemePops();
    });

    document.addEventListener("click", (event) => {
      if (!event.target.closest(".theme-switch")) closeThemePops();
    });
    document.addEventListener("keydown", (event) => {
      if (event.key === "Escape" && !pop.hidden) {
        closeThemePops();
        btn.focus();
      }
    });
    document.addEventListener("fcthemechange", (event) => {
      if (event.detail && event.detail.theme) syncThemeUI(event.detail.theme);
    });

    syncThemeUI(window.FC_THEME || "cobalt");
  })();
})();
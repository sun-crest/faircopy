/* Faircopy 原型 — 主题加载与切换（URL ?theme= 优先，其次本地记忆，默认 cobalt） */
(function () {
  var allowed = ["cobalt", "spruce", "iris", "graphite"];
  var names = {
    cobalt: "靛蓝",
    spruce: "松间",
    iris: "鸢尾",
    graphite: "石墨",
  };
  var fullNames = {
    cobalt: "靛蓝 · Cobalt",
    spruce: "松间 · Spruce",
    iris: "鸢尾 · Iris",
    graphite: "石墨 · Graphite",
  };

  var param = null;
  try {
    param = new URLSearchParams(window.location.search).get("theme");
  } catch (e) {
    param = null;
  }
  var stored = null;
  try {
    stored = window.localStorage.getItem("fc-theme");
  } catch (e) {
    stored = null;
  }
  var theme =
    allowed.indexOf(param) >= 0
      ? param
      : allowed.indexOf(stored) >= 0
        ? stored
        : "cobalt";

  document.documentElement.setAttribute("data-theme", theme);
  if (param && allowed.indexOf(param) >= 0) {
    try {
      window.localStorage.setItem("fc-theme", param);
    } catch (e) {
      /* 忽略本地存储不可用 */
    }
  }

  window.FC_THEME = theme;
  window.FC_THEME_NAMES = names;
  window.FC_THEME_FULL_NAMES = fullNames;
  window.FC_THEMES = allowed;

  window.fcApplyTheme = function (next) {
    if (allowed.indexOf(next) < 0) return false;
    document.documentElement.setAttribute("data-theme", next);
    window.FC_THEME = next;
    try {
      window.localStorage.setItem("fc-theme", next);
    } catch (e) {
      /* 忽略本地存储不可用 */
    }
    try {
      var url = new URL(window.location.href);
      if (url.searchParams.has("theme")) {
        url.searchParams.set("theme", next);
        window.history.replaceState(null, "", url.toString());
      }
    } catch (e) {
      /* file:// 或受限环境可能不允许改写地址 */
    }
    document.dispatchEvent(
      new CustomEvent("fcthemechange", { detail: { theme: next } }),
    );
    return true;
  };

  /* 多个标签页之间同步主题选择 */
  window.addEventListener("storage", function (event) {
    if (
      event.key === "fc-theme" &&
      allowed.indexOf(event.newValue) >= 0 &&
      event.newValue !== window.FC_THEME
    ) {
      window.fcApplyTheme(event.newValue);
    }
  });
})();
export const THEMES = ["cobalt", "spruce", "iris", "graphite"] as const;

export type Theme = (typeof THEMES)[number];

export const DEFAULT_THEME: Theme = "cobalt";
export const THEME_STORAGE_KEY = "fc-theme";
export const THEME_CHANGE_EVENT = "fcthemechange";

export type ThemeMeta = {
  id: Theme;
  name: string;
  en: string;
  desc: string;
  paper: string;
  panel: string;
  accent: string;
};

export const THEME_META: Record<Theme, ThemeMeta> = {
  cobalt: {
    id: "cobalt",
    name: "靛蓝",
    en: "Cobalt",
    desc: "冷调科技",
    paper: "#f2f5fa",
    panel: "#0d1a32",
    accent: "#2350de",
  },
  spruce: {
    id: "spruce",
    name: "松间",
    en: "Spruce",
    desc: "自然编辑",
    paper: "#f0f4ee",
    panel: "#0e211a",
    accent: "#1c6b4f",
  },
  iris: {
    id: "iris",
    name: "鸢尾",
    en: "Iris",
    desc: "现代创意",
    paper: "#f4f2f9",
    panel: "#151026",
    accent: "#5b3fd1",
  },
  graphite: {
    id: "graphite",
    name: "石墨",
    en: "Graphite",
    desc: "极简锋芒",
    paper: "#f3f4f4",
    panel: "#111111",
    accent: "#18181b",
  },
};

export const THEME_LIST: ThemeMeta[] = THEMES.map((id) => THEME_META[id]);

export function isTheme(value: unknown): value is Theme {
  return (
    typeof value === "string" &&
    (THEMES as readonly string[]).includes(value)
  );
}

export function getUrlTheme(): Theme | null {
  if (typeof window === "undefined") return null;
  try {
    const param = new URLSearchParams(window.location.search).get("theme");
    return isTheme(param) ? param : null;
  } catch {
    return null;
  }
}

export function getStoredTheme(): Theme | null {
  if (typeof window === "undefined") return null;
  try {
    const stored = window.localStorage.getItem(THEME_STORAGE_KEY);
    return isTheme(stored) ? stored : null;
  } catch {
    return null;
  }
}

/**
 * 主题解析顺序：URL ?theme= 优先，其次 localStorage，最后默认 cobalt。
 * 与 app/layout.tsx 的首屏内联脚本保持一致。
 */
export function resolveTheme(): Theme {
  return getUrlTheme() ?? getStoredTheme() ?? DEFAULT_THEME;
}

export function getCurrentTheme(): Theme {
  if (typeof document === "undefined") return DEFAULT_THEME;
  const current = document.documentElement.getAttribute("data-theme");
  return isTheme(current) ? current : resolveTheme();
}

export type ApplyThemeOptions = {
  persist?: boolean;
  updateUrl?: boolean;
  notify?: boolean;
};

/**
 * 应用主题：更新 <html data-theme>、写入 localStorage、同步已有 ?theme= 参数，
 * 并派发 fcthemechange 事件供订阅者响应。
 */
export function applyTheme(
  theme: Theme,
  options: ApplyThemeOptions = {},
): void {
  if (typeof document === "undefined") return;
  const { persist = true, updateUrl = true, notify = true } = options;

  document.documentElement.setAttribute("data-theme", theme);

  if (persist) {
    try {
      window.localStorage.setItem(THEME_STORAGE_KEY, theme);
    } catch {
      /* 本地存储不可用时忽略 */
    }
  }

  if (updateUrl) {
    try {
      const url = new URL(window.location.href);
      if (url.searchParams.has("theme")) {
        url.searchParams.set("theme", theme);
        window.history.replaceState(null, "", url.toString());
      }
    } catch {
      /* 受限环境可能不允许改写地址 */
    }
  }

  if (notify) {
    window.dispatchEvent(
      new CustomEvent(THEME_CHANGE_EVENT, { detail: { theme } }),
    );
  }
}

/**
 * useSyncExternalStore 订阅函数：监听本页主题切换与同源其他标签页的 storage 事件。
 */
export function subscribeTheme(onStoreChange: () => void): () => void {
  if (typeof window === "undefined") return () => {};

  const handleThemeChange = () => onStoreChange();

  const handleStorage = (event: StorageEvent) => {
    if (event.key !== THEME_STORAGE_KEY || !isTheme(event.newValue)) return;
    if (document.documentElement.getAttribute("data-theme") === event.newValue) {
      return;
    }
    applyTheme(event.newValue, {
      persist: false,
      updateUrl: true,
      notify: true,
    });
  };

  window.addEventListener(THEME_CHANGE_EVENT, handleThemeChange);
  window.addEventListener("storage", handleStorage);

  return () => {
    window.removeEventListener(THEME_CHANGE_EVENT, handleThemeChange);
    window.removeEventListener("storage", handleStorage);
  };
}

/**
 * 首屏防闪烁脚本：在 <head> 中同步执行，先于页面绘制写入 <html data-theme>。
 * 规则与 resolveTheme 一致：?theme= 优先，其次 localStorage，默认 cobalt；
 * 合法的 URL 参数也会写入 localStorage。
 */
export const THEME_INIT_SCRIPT = `(function(){var themes=${JSON.stringify(
  THEMES,
)};var key=${JSON.stringify(THEME_STORAGE_KEY)};var param=null;try{param=new URLSearchParams(window.location.search).get("theme")}catch(e){}var stored=null;try{stored=window.localStorage.getItem(key)}catch(e){}var theme=themes.indexOf(param)>=0?param:themes.indexOf(stored)>=0?stored:${JSON.stringify(
  DEFAULT_THEME,
)};document.documentElement.setAttribute("data-theme",theme);if(param&&themes.indexOf(param)>=0){try{window.localStorage.setItem(key,param)}catch(e){}}})();`;
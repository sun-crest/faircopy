"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useSyncExternalStore,
  type ReactNode,
} from "react";
import {
  applyTheme,
  DEFAULT_THEME,
  getCurrentTheme,
  getUrlTheme,
  isTheme,
  resolveTheme,
  subscribeTheme,
  type Theme,
} from "@/lib/theme";

export type ThemeContextValue = {
  theme: Theme;
  setTheme: (theme: Theme) => void;
};

const ThemeContext = createContext<ThemeContextValue | null>(null);

function getServerTheme(): Theme {
  return DEFAULT_THEME;
}

export function ThemeProvider({ children }: { children: ReactNode }) {
  const theme = useSyncExternalStore(
    subscribeTheme,
    getCurrentTheme,
    getServerTheme,
  );

  useEffect(() => {
    const current = document.documentElement.getAttribute("data-theme");
    if (!isTheme(current)) {
      const resolved = resolveTheme();
      applyTheme(resolved, {
        persist: getUrlTheme() !== null,
        updateUrl: false,
        notify: false,
      });
    }
  }, []);

  const setTheme = useCallback((next: Theme) => {
    if (!isTheme(next)) return;
    applyTheme(next);
  }, []);

  const value = useMemo(() => ({ theme, setTheme }), [theme, setTheme]);

  return (
    <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>
  );
}

export function useTheme(): ThemeContextValue {
  const context = useContext(ThemeContext);
  if (!context) {
    throw new Error("useTheme 必须在 ThemeProvider 内使用");
  }
  return context;
}
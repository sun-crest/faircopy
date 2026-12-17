"use client";

import {
  useCallback,
  useEffect,
  useId,
  useLayoutEffect,
  useRef,
  useState,
  type CSSProperties,
  type KeyboardEvent,
} from "react";
import {
  DEFAULT_THEME,
  THEME_LIST,
  THEME_META,
  type Theme,
} from "@/lib/theme";
import { useTheme } from "../theme-provider";
import { Icon } from "./icon";
import { useToast } from "./toast";

export type ThemeSwitchProps = {
  compact?: boolean;
  className?: string;
};

type PendingFocus = "selected" | "first" | "last";

export function ThemeSwitch({ compact = false, className }: ThemeSwitchProps) {
  const { theme, setTheme } = useTheme();
  const { toast } = useToast();
  const popId = useId();
  const [open, setOpen] = useState(false);
  const [position, setPosition] = useState<{
    left: number;
    top: number;
  } | null>(null);
  const rootRef = useRef<HTMLDivElement>(null);
  const triggerRef = useRef<HTMLButtonElement>(null);
  const popRef = useRef<HTMLDivElement>(null);
  const optionRefs = useRef<Array<HTMLButtonElement | null>>([]);
  const pendingFocusRef = useRef<PendingFocus>("selected");
  const themeRef = useRef<Theme>(theme);
  themeRef.current = theme;

  const current = THEME_META[theme] ?? THEME_META[DEFAULT_THEME];

  const close = useCallback((returnFocus = false) => {
    setOpen(false);
    setPosition(null);
    if (returnFocus) {
      triggerRef.current?.focus();
    }
  }, []);

  const openMenu = useCallback((focus: PendingFocus = "selected") => {
    pendingFocusRef.current = focus;
    setOpen(true);
  }, []);

  // 弹层相对 .theme-switch 绝对定位，并按视口边界夹紧（不使用 position: fixed）。
  useLayoutEffect(() => {
    if (!open) return;
    const root = rootRef.current;
    const trigger = triggerRef.current;
    const pop = popRef.current;
    if (!root || !trigger || !pop) return;

    const triggerRect = trigger.getBoundingClientRect();
    const rootRect = root.getBoundingClientRect();
    const margin = 12;
    const gap = 8;
    const width = pop.offsetWidth;
    const height = pop.offsetHeight;

    let left = triggerRect.right - width;
    left = Math.max(margin, Math.min(left, window.innerWidth - width - margin));

    let top = triggerRect.bottom + gap;
    if (top + height > window.innerHeight - margin) {
      top = Math.max(margin, triggerRect.top - height - gap);
    }

    setPosition({
      left: Math.round(left - rootRect.left),
      top: Math.round(top - rootRect.top),
    });

    const selectedIndex = THEME_LIST.findIndex(
      (item) => item.id === themeRef.current,
    );
    const pending = pendingFocusRef.current;
    pendingFocusRef.current = "selected";
    const targetIndex =
      pending === "last"
        ? THEME_LIST.length - 1
        : pending === "first"
          ? 0
          : Math.max(0, selectedIndex);
    optionRefs.current[targetIndex]?.focus();
  }, [open]);

  useEffect(() => {
    if (!open) return;

    const handleDocumentMouseDown = (event: MouseEvent) => {
      if (!rootRef.current?.contains(event.target as Node)) {
        close(false);
      }
    };
    const handleDocumentKeyDown = (event: globalThis.KeyboardEvent) => {
      if (event.key === "Escape") {
        event.preventDefault();
        close(true);
      }
    };
    const handleResize = () => close(false);

    document.addEventListener("mousedown", handleDocumentMouseDown);
    document.addEventListener("keydown", handleDocumentKeyDown);
    window.addEventListener("resize", handleResize);
    return () => {
      document.removeEventListener("mousedown", handleDocumentMouseDown);
      document.removeEventListener("keydown", handleDocumentKeyDown);
      window.removeEventListener("resize", handleResize);
    };
  }, [open, close]);

  const handleTriggerKeyDown = (event: KeyboardEvent<HTMLButtonElement>) => {
    if (event.key === "ArrowDown") {
      event.preventDefault();
      if (open) {
        optionRefs.current[0]?.focus();
      } else {
        openMenu("selected");
      }
    } else if (event.key === "ArrowUp") {
      event.preventDefault();
      if (open) {
        optionRefs.current[THEME_LIST.length - 1]?.focus();
      } else {
        openMenu("last");
      }
    }
  };

  const handleMenuKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    const options = optionRefs.current.filter(
      (option): option is HTMLButtonElement => option !== null,
    );
    if (options.length === 0) return;
    const currentIndex = options.indexOf(
      document.activeElement as HTMLButtonElement,
    );

    if (event.key === "ArrowDown") {
      event.preventDefault();
      options[(currentIndex + 1) % options.length]?.focus();
    } else if (event.key === "ArrowUp") {
      event.preventDefault();
      options[(currentIndex - 1 + options.length) % options.length]?.focus();
    } else if (event.key === "Home") {
      event.preventDefault();
      options[0]?.focus();
    } else if (event.key === "End") {
      event.preventDefault();
      options[options.length - 1]?.focus();
    } else if (event.key === "Tab") {
      close(true);
    }
  };

  const choose = (next: Theme) => {
    const meta = THEME_META[next];
    setTheme(next);
    toast(`已切换为「${meta.name} · ${meta.en}」配色`);
    close(true);
  };

  return (
    <div
      ref={rootRef}
      className={[
        "theme-switch",
        compact ? "compact" : null,
        className,
      ]
        .filter(Boolean)
        .join(" ")}
    >
      <button
        ref={triggerRef}
        className="theme-switch-btn"
        type="button"
        aria-haspopup="menu"
        aria-expanded={open}
        aria-controls={popId}
        aria-label={`切换配色方案，当前：${current.name} · ${current.en}`}
        title={`切换配色方案（当前：${current.name}）`}
        onClick={() => {
          if (open) {
            close(true);
          } else {
            openMenu("selected");
          }
        }}
        onKeyDown={handleTriggerKeyDown}
      >
        <Icon name="i-palette" />
        <span className="theme-switch-label">{current.name}</span>
        <Icon
          name="i-chevron-down"
          size="sm"
          className="theme-switch-caret"
        />
      </button>

      <div
        ref={popRef}
        id={popId}
        className="theme-pop"
        role="menu"
        aria-label="配色方案"
        hidden={!open}
        style={position ?? undefined}
        onKeyDown={handleMenuKeyDown}
      >
        <div className="theme-pop-head">
          <span>配色方案</span>
          <em>自动记忆</em>
        </div>
        {THEME_LIST.map((item, index) => (
          <button
            key={item.id}
            ref={(element) => {
              optionRefs.current[index] = element;
            }}
            className="theme-opt"
            type="button"
            role="menuitemradio"
            aria-checked={theme === item.id}
            tabIndex={-1}
            onClick={() => choose(item.id)}
          >
            <span
              className="theme-chip"
              style={
                {
                  "--sw-p": item.paper,
                  "--sw-s": item.panel,
                  "--sw-a": item.accent,
                } as CSSProperties
              }
            />
            <span className="theme-opt-text">
              <b>{item.name}</b>
              <em>
                {item.en} · {item.desc}
              </em>
            </span>
            <Icon name="i-check" className="theme-opt-check" />
          </button>
        ))}
      </div>
    </div>
  );
}
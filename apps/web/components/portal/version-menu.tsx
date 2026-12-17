"use client";

import Link from "next/link";
import {
  useCallback,
  useEffect,
  useId,
  useLayoutEffect,
  useRef,
  useState,
  type KeyboardEvent,
} from "react";
import { Icon } from "@/components/ui/icon";

export type VersionMenuProps = {
  current: string;
  versions: string[];
};

type PendingFocus = "current" | "first" | "last";

export function VersionMenu({ current, versions }: VersionMenuProps) {
  const [open, setOpen] = useState(false);
  const [position, setPosition] = useState<{
    left: number;
    top: number;
  } | null>(null);
  const menuId = useId();
  const rootRef = useRef<HTMLDivElement>(null);
  const triggerRef = useRef<HTMLButtonElement>(null);
  const menuRef = useRef<HTMLDivElement>(null);
  const optionRefs = useRef<Array<HTMLAnchorElement | null>>([]);
  const pendingFocusRef = useRef<PendingFocus>("current");

  const close = useCallback((returnFocus = false) => {
    setOpen(false);
    setPosition(null);
    if (returnFocus) triggerRef.current?.focus();
  }, []);

  const openMenu = useCallback((focus: PendingFocus = "current") => {
    pendingFocusRef.current = focus;
    setOpen(true);
  }, []);

  useEffect(() => {
    close(false);
  }, [current, close]);

  // 弹层相对 .version-wrap 绝对定位，并按视口边界夹紧（不使用 position: fixed）。
  useLayoutEffect(() => {
    if (!open) return;
    const root = rootRef.current;
    const trigger = triggerRef.current;
    const menu = menuRef.current;
    if (!root || !trigger || !menu) return;

    const triggerRect = trigger.getBoundingClientRect();
    const rootRect = root.getBoundingClientRect();
    const margin = 12;
    const gap = 8;
    const width = menu.offsetWidth;
    const height = menu.offsetHeight;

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

    const pending = pendingFocusRef.current;
    pendingFocusRef.current = "current";
    const currentIndex = versions.indexOf(current);
    const targetIndex =
      pending === "first"
        ? 0
        : pending === "last"
          ? versions.length - 1
          : Math.max(0, currentIndex);
    optionRefs.current[targetIndex]?.focus();
  }, [open, versions, current]);

  useEffect(() => {
    if (!open) return;

    const handleMouseDown = (event: MouseEvent) => {
      if (!rootRef.current?.contains(event.target as Node)) {
        close(false);
      }
    };
    const handleKeyDown = (event: globalThis.KeyboardEvent) => {
      if (event.key === "Escape") {
        event.preventDefault();
        close(true);
      }
    };
    const handleResize = () => close(false);

    document.addEventListener("mousedown", handleMouseDown);
    document.addEventListener("keydown", handleKeyDown);
    window.addEventListener("resize", handleResize);
    return () => {
      document.removeEventListener("mousedown", handleMouseDown);
      document.removeEventListener("keydown", handleKeyDown);
      window.removeEventListener("resize", handleResize);
    };
  }, [open, close]);

  function focusOption(offset: 1 | -1) {
    const options = optionRefs.current.filter(
      (option): option is HTMLAnchorElement => option !== null,
    );
    if (options.length === 0) return;
    const active = document.activeElement as HTMLAnchorElement | null;
    const index = active ? options.indexOf(active) : -1;
    const next =
      index < 0
        ? offset > 0
          ? 0
          : options.length - 1
        : (index + offset + options.length) % options.length;
    options[next]?.focus();
  }

  function handleTriggerKeyDown(event: KeyboardEvent<HTMLButtonElement>) {
    if (event.key !== "ArrowDown" && event.key !== "ArrowUp") return;
    event.preventDefault();
    if (!open) {
      openMenu(event.key === "ArrowDown" ? "first" : "last");
    } else {
      focusOption(event.key === "ArrowDown" ? 1 : -1);
    }
  }

  function handleMenuKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    const options = optionRefs.current.filter(
      (option): option is HTMLAnchorElement => option !== null,
    );
    if (options.length === 0) return;
    if (event.key === "ArrowDown") {
      event.preventDefault();
      focusOption(1);
    } else if (event.key === "ArrowUp") {
      event.preventDefault();
      focusOption(-1);
    } else if (event.key === "Home") {
      event.preventDefault();
      options[0]?.focus();
    } else if (event.key === "End") {
      event.preventDefault();
      options[options.length - 1]?.focus();
    } else if (event.key === "Tab") {
      close(true);
    }
  }

  return (
    <div className="version-wrap" ref={rootRef}>
      <button
        ref={triggerRef}
        className="version-btn"
        type="button"
        aria-haspopup="menu"
        aria-expanded={open}
        aria-controls={menuId}
        onClick={() => {
          if (open) close(true);
          else openMenu("current");
        }}
        onKeyDown={handleTriggerKeyDown}
      >
        {current}
        <Icon name="i-chevron-down" size="sm" />
      </button>
      <div
        ref={menuRef}
        className={`version-menu${open ? " open" : ""}`}
        id={menuId}
        role="menu"
        aria-label="选择版本"
        style={
          position
            ? { left: position.left, top: position.top, right: "auto" }
            : undefined
        }
        onKeyDown={handleMenuKeyDown}
      >
        <div className="version-menu-label">选择版本</div>
        {versions.map((label, index) => {
          const active = label === current;
          return (
            <Link
              key={label}
              ref={(element) => {
                optionRefs.current[index] = element;
              }}
              className="version-option"
              href={`/v/${encodeURIComponent(label)}`}
              role="menuitem"
              aria-current={active ? "page" : undefined}
              tabIndex={open ? 0 : -1}
              onClick={() => close(false)}
            >
              <span className="v">{label}</span>
              {active ? (
                <>
                  <span
                    className="muted"
                    style={{ fontSize: 12, marginLeft: "auto" }}
                  >
                    当前
                  </span>
                  <Icon name="i-check" size="sm" className="check" />
                </>
              ) : null}
            </Link>
          );
        })}
        <div className="version-menu-note">
          只列出已发布版本。每个版本的文档与 API 参考互相独立。
        </div>
      </div>
    </div>
  );
}
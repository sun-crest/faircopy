"use client";

import Link from "next/link";
import { useEffect, useId, useRef, useState } from "react";
import { Icon } from "@/components/ui/icon";

export type VersionMenuProps = {
  current: string;
  versions: string[];
};

export function VersionMenu({ current, versions }: VersionMenuProps) {
  const [open, setOpen] = useState(false);
  const menuId = useId();
  const rootRef = useRef<HTMLDivElement>(null);
  const triggerRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    setOpen(false);
  }, [current]);

  useEffect(() => {
    if (!open) return;

    const handleMouseDown = (event: MouseEvent) => {
      if (!rootRef.current?.contains(event.target as Node)) {
        setOpen(false);
      }
    };
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") {
        event.preventDefault();
        setOpen(false);
        triggerRef.current?.focus();
      }
    };
    const handleResize = () => setOpen(false);

    document.addEventListener("mousedown", handleMouseDown);
    document.addEventListener("keydown", handleKeyDown);
    window.addEventListener("resize", handleResize);
    return () => {
      document.removeEventListener("mousedown", handleMouseDown);
      document.removeEventListener("keydown", handleKeyDown);
      window.removeEventListener("resize", handleResize);
    };
  }, [open]);

  return (
    <div className="version-wrap" ref={rootRef}>
      <button
        ref={triggerRef}
        className="version-btn"
        type="button"
        aria-haspopup="menu"
        aria-expanded={open}
        aria-controls={menuId}
        onClick={() => setOpen((value) => !value)}
        onKeyDown={(event) => {
          if (event.key === "ArrowDown" && !open) {
            event.preventDefault();
            setOpen(true);
          }
        }}
      >
        {current}
        <Icon name="i-chevron-down" size="sm" />
      </button>
      <div
        className={`version-menu${open ? " open" : ""}`}
        id={menuId}
        role="menu"
        aria-label="选择版本"
      >
        <div className="version-menu-label">选择版本</div>
        {versions.map((label) => {
          const active = label === current;
          return (
            <Link
              key={label}
              className="version-option"
              href={`/v/${encodeURIComponent(label)}`}
              role="menuitem"
              aria-current={active ? "page" : undefined}
              tabIndex={open ? 0 : -1}
              onClick={() => setOpen(false)}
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
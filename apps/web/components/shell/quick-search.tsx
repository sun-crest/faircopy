"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  useEffect,
  useRef,
  useState,
  type KeyboardEvent,
} from "react";
import { Icon, type IconName } from "@/components/ui/icon";
import { Modal } from "@/components/ui/modal";

export type QuickSearchItem = {
  id: string;
  title: string;
  subtitle: string;
  href: string;
  icon: IconName;
};

export type QuickSearchProps = {
  open: boolean;
  onClose: () => void;
  items: QuickSearchItem[];
};

export function QuickSearch({ open, onClose, items }: QuickSearchProps) {
  const router = useRouter();
  const [query, setQuery] = useState("");
  const [activeIndex, setActiveIndex] = useState(0);
  const inputRef = useRef<HTMLInputElement>(null);
  const itemRefs = useRef<Array<HTMLAnchorElement | null>>([]);

  const normalized = query.trim().toLowerCase();
  const filtered = normalized
    ? items.filter((item) =>
        `${item.title} ${item.subtitle}`.toLowerCase().includes(normalized),
      )
    : items;

  useEffect(() => {
    if (!open) {
      setQuery("");
      setActiveIndex(0);
    }
  }, [open]);

  useEffect(() => {
    if (activeIndex >= filtered.length) setActiveIndex(0);
  }, [activeIndex, filtered.length]);

  useEffect(() => {
    if (!open) return;
    itemRefs.current[activeIndex]?.scrollIntoView({ block: "nearest" });
  }, [activeIndex, open]);

  function handleKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === "ArrowDown" || event.key === "ArrowUp") {
      event.preventDefault();
      if (filtered.length === 0) return;
      setActiveIndex(
        (current) =>
          (current + (event.key === "ArrowDown" ? 1 : -1) + filtered.length) %
          filtered.length,
      );
    } else if (event.key === "Enter") {
      event.preventDefault();
      const item = filtered[activeIndex];
      if (!item) return;
      onClose();
      router.push(item.href);
    }
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      hideHeader
      showCloseButton={false}
      ariaLabel="快速搜索"
      bodyClassName="search-dialog-body"
      bodyStyle={{ gap: 0 }}
      initialFocusRef={inputRef}
    >
      <div className="search-input-row">
        <Icon name="i-search" />
        <input
          ref={inputRef}
          type="text"
          value={query}
          onChange={(event) => {
            setQuery(event.target.value);
            setActiveIndex(0);
          }}
          onKeyDown={handleKeyDown}
          placeholder="搜索项目、成员…"
          aria-label="快速搜索"
          autoComplete="off"
        />
        <span className="kbd">Esc</span>
      </div>
      {filtered.length > 0 ? (
        <div className="quick-links search-results">
          {filtered.map((item, index) => (
            <Link
              key={item.id}
              ref={(element) => {
                itemRefs.current[index] = element;
              }}
              href={item.href}
              className={`quick-link${index === activeIndex ? " active" : ""}`}
              onClick={onClose}
              onMouseEnter={() => setActiveIndex(index)}
            >
              <span className="ql-icon">
                <Icon name={item.icon} />
              </span>
              <span className="ql-main" style={{ display: "grid" }}>
                <span className="ql-title">{item.title}</span>
                <span className="ql-sub">{item.subtitle}</span>
              </span>
              <Icon name="i-chevron-right" size="sm" />
            </Link>
          ))}
        </div>
      ) : (
        <div className="search-empty">
          没有找到匹配的项目、成员或导航。
        </div>
      )}
      <div className="search-foot">
        <span className="hint">
          <span className="kbd">↑</span>
          <span className="kbd">↓</span> 选择
        </span>
        <span className="hint">
          <span className="kbd">↵</span> 打开
        </span>
        <span className="hint right">
          <span className="kbd">Esc</span> 关闭
        </span>
      </div>
    </Modal>
  );
}
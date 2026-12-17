"use client";

import {
  useId,
  useRef,
  useState,
  type KeyboardEvent,
  type ReactNode,
} from "react";

export type TabItem = {
  id: string;
  label: ReactNode;
  count?: ReactNode;
  panel: ReactNode;
};

export type TabsProps = {
  items: TabItem[];
  /** 受控当前标签；不传时使用 defaultValue / 第一项。 */
  value?: string;
  defaultValue?: string;
  onChange?: (id: string) => void;
  ariaLabel?: string;
  className?: string;
};

export function Tabs({
  items,
  value,
  defaultValue,
  onChange,
  ariaLabel,
  className,
}: TabsProps) {
  const baseId = useId();
  const [internalValue, setInternalValue] = useState(
    () => defaultValue ?? items[0]?.id ?? "",
  );
  const active = value ?? internalValue;
  const tabRefs = useRef<Record<string, HTMLButtonElement | null>>({});

  function select(id: string) {
    if (value === undefined) setInternalValue(id);
    onChange?.(id);
  }

  function handleKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    if (
      event.key !== "ArrowRight" &&
      event.key !== "ArrowLeft" &&
      event.key !== "Home" &&
      event.key !== "End"
    ) {
      return;
    }
    if (items.length === 0) return;
    event.preventDefault();

    const ids = items.map((item) => item.id);
    const currentIndex = Math.max(0, ids.indexOf(active));
    let nextIndex = currentIndex;
    if (event.key === "ArrowRight") {
      nextIndex = (currentIndex + 1) % ids.length;
    } else if (event.key === "ArrowLeft") {
      nextIndex = (currentIndex - 1 + ids.length) % ids.length;
    } else if (event.key === "Home") {
      nextIndex = 0;
    } else if (event.key === "End") {
      nextIndex = ids.length - 1;
    }

    const nextId = ids[nextIndex];
    if (!nextId) return;
    select(nextId);
    tabRefs.current[nextId]?.focus();
  }

  return (
    <>
      <div
        className={className ? `tabs ${className}` : "tabs"}
        role="tablist"
        aria-label={ariaLabel}
        onKeyDown={handleKeyDown}
      >
        {items.map((item) => {
          const selected = item.id === active;
          const tabId = `${baseId}-tab-${item.id}`;
          const panelId = `${baseId}-panel-${item.id}`;
          return (
            <button
              key={item.id}
              ref={(element) => {
                tabRefs.current[item.id] = element;
              }}
              id={tabId}
              className="tab"
              type="button"
              role="tab"
              aria-selected={selected}
              aria-controls={panelId}
              tabIndex={selected ? 0 : -1}
              onClick={() => select(item.id)}
            >
              {item.label}
              {item.count !== undefined && item.count !== null ? (
                <span className="tab-count">{item.count}</span>
              ) : null}
            </button>
          );
        })}
      </div>
      {items.map((item) => {
        const selected = item.id === active;
        const tabId = `${baseId}-tab-${item.id}`;
        const panelId = `${baseId}-panel-${item.id}`;
        return (
          <div
            key={item.id}
            id={panelId}
            className="tab-panel"
            role="tabpanel"
            aria-labelledby={tabId}
            hidden={!selected}
          >
            {item.panel}
          </div>
        );
      })}
    </>
  );
}
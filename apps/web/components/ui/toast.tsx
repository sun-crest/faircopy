"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from "react";
import { Icon } from "./icon";

export type ToastKind = "ok" | "warn";

export type ToastOptions = {
  kind?: ToastKind;
  /** 兼容原型 { warn: true } 写法。 */
  warn?: boolean;
  duration?: number;
};

export type ToastFn = (message: string, options?: ToastOptions) => void;

export type ToastContextValue = {
  toast: ToastFn;
};

type ToastItem = {
  id: number;
  message: string;
  kind: ToastKind;
  leaving?: boolean;
};

const ToastContext = createContext<ToastContextValue | null>(null);

const DEFAULT_DURATION = 3400;
const LEAVE_DURATION = 200;

export function ToastProvider({ children }: { children: ReactNode }) {
  const [items, setItems] = useState<ToastItem[]>([]);
  const nextId = useRef(0);
  const timers = useRef<Array<ReturnType<typeof setTimeout>>>([]);

  useEffect(() => {
    return () => {
      timers.current.forEach((timer) => clearTimeout(timer));
      timers.current = [];
    };
  }, []);

  const remove = useCallback((id: number) => {
    setItems((prev) => prev.filter((item) => item.id !== id));
  }, []);

  const toast = useCallback<ToastFn>(
    (message, options) => {
      const id = ++nextId.current;
      const kind: ToastKind =
        options?.kind ?? (options?.warn ? "warn" : "ok");
      const duration = options?.duration ?? DEFAULT_DURATION;

      setItems((prev) => [...prev, { id, message, kind }]);

      const hideTimer = setTimeout(() => {
        setItems((prev) =>
          prev.map((item) =>
            item.id === id ? { ...item, leaving: true } : item,
          ),
        );
        const removeTimer = setTimeout(() => {
          remove(id);
          timers.current = timers.current.filter(
            (timer) => timer !== hideTimer && timer !== removeTimer,
          );
        }, LEAVE_DURATION);
        timers.current.push(removeTimer);
      }, duration);

      timers.current.push(hideTimer);
    },
    [remove],
  );

  const value = useMemo(() => ({ toast }), [toast]);

  return (
    <ToastContext.Provider value={value}>
      {children}
      <div
        className="toast-region"
        aria-live="polite"
        aria-atomic="false"
      >
        {items.map((item) => (
          <div
            key={item.id}
            className={`toast${item.kind === "warn" ? " warn" : ""}${
              item.leaving ? " leaving" : ""
            }`}
            role="status"
          >
            <Icon name={item.kind === "warn" ? "i-info" : "i-check-circle"} />
            <span>{item.message}</span>
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  );
}

export function useToast(): ToastContextValue {
  const context = useContext(ToastContext);
  if (!context) {
    throw new Error("useToast 必须在 ToastProvider 内使用");
  }
  return context;
}
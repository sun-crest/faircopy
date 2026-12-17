"use client";

import {
  useCallback,
  useEffect,
  useId,
  useRef,
  type FormHTMLAttributes,
  type MouseEvent as ReactMouseEvent,
  type ReactNode,
  type RefObject,
  type SyntheticEvent,
  type CSSProperties,
} from "react";
import { Icon } from "./icon";

export type ModalFormProps = Omit<
  FormHTMLAttributes<HTMLFormElement>,
  "children" | "className"
>;

export type ModalProps = {
  open: boolean;
  onClose: () => void;
  title?: ReactNode;
  subtitle?: ReactNode;
  children?: ReactNode;
  footer?: ReactNode;
  wide?: boolean;
  /** 传给 <dialog> 的类名（例如 search-dialog）。 */
  className?: string;
  cardClassName?: string;
  bodyClassName?: string;
  bodyStyle?: CSSProperties;
  titleClassName?: string;
  hideHeader?: boolean;
  showCloseButton?: boolean;
  closeOnBackdrop?: boolean;
  ariaLabel?: string;
  initialFocusRef?: RefObject<HTMLElement | null>;
  /** 提供时用 <form> 包住 .dialog-card，便于表单弹窗直接提交。 */
  form?: ModalFormProps;
};

/**
 * 基于原生 <dialog> 的模态框：showModal()/close()、Esc、点击遮罩关闭、
 * 关闭后焦点返回触发元素；.dialog-body 内部滚动由全局样式负责。
 */
export function Modal({
  open,
  onClose,
  title,
  subtitle,
  children,
  footer,
  wide = false,
  className,
  cardClassName,
  bodyClassName,
  bodyStyle,
  titleClassName,
  hideHeader = false,
  showCloseButton = true,
  closeOnBackdrop = true,
  ariaLabel,
  initialFocusRef,
  form,
}: ModalProps) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const openerRef = useRef<HTMLElement | null>(null);
  const closingByPropRef = useRef(false);
  const openRef = useRef(open);
  openRef.current = open;
  const titleId = useId();

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;

    if (open) {
      if (dialog.open) return;
      const active = document.activeElement;
      openerRef.current =
        active instanceof HTMLElement && active !== document.body
          ? active
          : null;

      if (typeof dialog.showModal === "function") {
        dialog.showModal();
      } else {
        dialog.setAttribute("open", "");
      }

      const target =
        initialFocusRef?.current ??
        dialog.querySelector<HTMLElement>("[autofocus]");
      if (target) {
        requestAnimationFrame(() => {
          if (dialog.open) target.focus();
        });
      }
    } else if (dialog.open) {
      closingByPropRef.current = true;
      dialog.close();
      closingByPropRef.current = false;
    }
  }, [open, initialFocusRef]);

  // open 变为 false 后（或组件卸载时）把焦点还给打开前的元素。
  useEffect(() => {
    if (open) return;
    const opener = openerRef.current;
    openerRef.current = null;
    if (opener && opener.isConnected) {
      opener.focus();
    }
  }, [open]);

  useEffect(() => {
    const dialog = dialogRef.current;
    return () => {
      if (dialog?.open) {
        closingByPropRef.current = true;
        dialog.close();
        closingByPropRef.current = false;
      }
      const opener = openerRef.current;
      openerRef.current = null;
      if (opener && opener.isConnected) {
        opener.focus();
      }
    };
  }, []);

  const handleCancel = useCallback(
    (event: SyntheticEvent<HTMLDialogElement>) => {
      event.preventDefault();
      onClose();
    },
    [onClose],
  );

  const handleClose = useCallback(() => {
    if (closingByPropRef.current) return;
    if (openRef.current) onClose();
  }, [onClose]);

  const handleBackdropClick = useCallback(
    (event: ReactMouseEvent<HTMLDialogElement>) => {
      if (!closeOnBackdrop) return;
      if (event.target === event.currentTarget) onClose();
    },
    [closeOnBackdrop, onClose],
  );

  const hasTitle = title !== undefined && title !== null && title !== false;
  const hasSubtitle = subtitle !== undefined && subtitle !== null;
  const showHeader =
    !hideHeader && (hasTitle || hasSubtitle || showCloseButton);
  const labelledBy =
    showHeader && hasTitle ? titleId : undefined;
  const label =
    hideHeader || !hasTitle
      ? (ariaLabel ?? (typeof title === "string" ? title : undefined))
      : undefined;

  const cardClasses = ["dialog-card", wide ? "wide" : null, cardClassName]
    .filter(Boolean)
    .join(" ");
  const bodyClasses = ["dialog-body", bodyClassName]
    .filter(Boolean)
    .join(" ");

  const content = (
    <>
      {showHeader ? (
        <div className="dialog-head">
          <div>
            {hasTitle ? (
              <h2
                id={titleId}
                className={titleClassName}
              >
                {title}
              </h2>
            ) : null}
            {hasSubtitle ? <p className="sub">{subtitle}</p> : null}
          </div>
          {showCloseButton ? (
            <button
              className="dialog-close"
              type="button"
              aria-label="关闭"
              onClick={onClose}
            >
              <Icon name="i-x" />
            </button>
          ) : null}
        </div>
      ) : null}
      <div className={bodyClasses} style={bodyStyle}>
        {children}
      </div>
      {footer !== undefined && footer !== null ? (
        <div className="dialog-foot">{footer}</div>
      ) : null}
    </>
  );

  return (
    <dialog
      ref={dialogRef}
      className={className}
      aria-labelledby={labelledBy}
      aria-label={label}
      onCancel={handleCancel}
      onClose={handleClose}
      onClick={handleBackdropClick}
    >
      {form ? (
        <form className={cardClasses} {...form}>
          {content}
        </form>
      ) : (
        <div className={cardClasses}>{content}</div>
      )}
    </dialog>
  );
}
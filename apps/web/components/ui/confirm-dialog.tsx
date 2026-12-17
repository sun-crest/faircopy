"use client";

import { useRef, type ReactNode } from "react";
import { Button } from "./button";
import { Icon } from "./icon";
import { Modal } from "./modal";

export type ConfirmDialogProps = {
  open: boolean;
  title: string;
  description: ReactNode;
  confirmLabel: string;
  cancelLabel?: string;
  danger?: boolean;
  busy?: boolean;
  error?: string;
  onConfirm: () => void;
  onClose: () => void;
};

export function ConfirmDialog({
  open,
  title,
  description,
  confirmLabel,
  cancelLabel = "取消",
  danger = false,
  busy = false,
  error,
  onConfirm,
  onClose,
}: ConfirmDialogProps) {
  const cancelRef = useRef<HTMLButtonElement>(null);

  const handleClose = () => {
    if (!busy) onClose();
  };

  return (
    <Modal
      open={open}
      onClose={handleClose}
      title={title}
      initialFocusRef={cancelRef}
      closeOnBackdrop={!busy}
      showCloseButton={!busy}
      footer={
        <>
          <button
            ref={cancelRef}
            type="button"
            className="btn"
            disabled={busy}
            onClick={handleClose}
          >
            {cancelLabel}
          </button>
          <Button
            variant={danger ? "danger" : "primary"}
            disabled={busy}
            onClick={onConfirm}
          >
            {busy ? "处理中…" : confirmLabel}
          </Button>
        </>
      }
    >
      <p className="muted">{description}</p>
      {error ? (
        <p className="field-error" role="alert">
          <Icon name="i-alert" size="sm" />
          <span>{error}</span>
        </p>
      ) : null}
    </Modal>
  );
}
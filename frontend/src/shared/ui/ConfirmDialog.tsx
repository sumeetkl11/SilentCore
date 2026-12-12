import { useEffect, useId, useRef } from "react";

export interface ConfirmDialogProps {
  open: boolean;
  title: string;
  description: string;
  confirmLabel?: string;
  cancelLabel?: string;
  destructive?: boolean;
  busy?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

export function ConfirmDialog({
  open,
  title,
  description,
  confirmLabel = "Confirm",
  cancelLabel = "Cancel",
  destructive = false,
  busy = false,
  onConfirm,
  onCancel,
}: ConfirmDialogProps) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const cancelBtnRef = useRef<HTMLButtonElement>(null);
  const busyRef = useRef(busy);
  busyRef.current = busy;
  const titleId = useId();
  const descId = useId();

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;

    if (open && !dialog.open) {
      dialog.showModal();
      cancelBtnRef.current?.focus();
    } else if (!open && dialog.open) {
      dialog.close();
    }
  }, [open]);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog || "closedBy" in HTMLDialogElement.prototype) return;

    const isOutside = (e: PointerEvent) => {
      const rect = dialog.getBoundingClientRect();
      return (
        e.clientX < rect.left ||
        e.clientX > rect.right ||
        e.clientY < rect.top ||
        e.clientY > rect.bottom
      );
    };

    let pressedOutside = false;
    const onDown = (e: PointerEvent) => {
      pressedOutside = !busyRef.current && isOutside(e);
    };
    const onUp = (e: PointerEvent) => {
      if (!busyRef.current && pressedOutside && isOutside(e)) dialog.close();
    };

    dialog.addEventListener("pointerdown", onDown);
    dialog.addEventListener("pointerup", onUp);
    return () => {
      dialog.removeEventListener("pointerdown", onDown);
      dialog.removeEventListener("pointerup", onUp);
    };
  }, []);

  const handleClose = () => {
    const dialog = dialogRef.current;
    if (dialog) {
      dialog.returnValue = "";
    }
    if (open && !busyRef.current) {
      onCancel();
    }
  };

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={titleId}
      aria-describedby={descId}
      onCancel={(event) => {
        if (busy) {
          event.preventDefault();
        }
      }}
      onClose={handleClose}
      {...({ closedby: busy ? "none" : "any" } as Record<string, string>)}
      className="m-auto w-[min(440px,calc(100vw-32px))] rounded-2xl border border-[var(--pg-border-strong)] bg-[var(--pg-card)] p-6 text-[var(--pg-text)] shadow-xl"
    >
      <div className="space-y-2">
        <h1 id={titleId} className="text-lg font-medium text-[var(--pg-text)]">
          {title}
        </h1>
        <p id={descId} className="text-sm text-[var(--pg-text-secondary)]">
          {description}
        </p>
      </div>
      <div className="mt-6 flex items-center justify-end gap-3">
        <button
          ref={cancelBtnRef}
          type="button"
          autoFocus
          disabled={busy}
          onClick={onCancel}
          className="min-h-9 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-4 text-sm font-medium text-[var(--pg-text)] transition-colors duration-150 hover:border-[var(--pg-border-strong)] disabled:opacity-50"
        >
          {cancelLabel}
        </button>
        <button
          type="button"
          disabled={busy}
          onClick={onConfirm}
          className={`min-h-9 rounded-lg px-4 text-sm font-medium transition-colors duration-150 disabled:opacity-50 ${
            destructive
              ? "bg-[var(--pg-danger-fill)] text-white hover:opacity-90"
              : "bg-[var(--pg-accent)] text-[var(--pg-accent-ink)] hover:opacity-90"
          }`}
        >
          {confirmLabel}
        </button>
      </div>
    </dialog>
  );
}

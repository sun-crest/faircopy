import type { ReactNode } from "react";

export type FieldProps = {
  label?: ReactNode;
  htmlFor?: string;
  required?: boolean;
  hint?: ReactNode;
  error?: ReactNode;
  className?: string;
  children: ReactNode;
};

export function Field({
  label,
  htmlFor,
  required = false,
  hint,
  error,
  className,
  children,
}: FieldProps) {
  return (
    <div className={className ? `field ${className}` : "field"}>
      {label !== undefined && label !== null ? (
        <label className="field-label" htmlFor={htmlFor}>
          {label}
          {required ? (
            <span className="req" aria-hidden="true">
              *
            </span>
          ) : null}
        </label>
      ) : null}
      {children}
      {hint !== undefined && hint !== null ? (
        <span className="field-hint">{hint}</span>
      ) : null}
      {error !== undefined && error !== null && error !== "" ? (
        <span className="field-error" role="alert">
          {error}
        </span>
      ) : null}
    </div>
  );
}
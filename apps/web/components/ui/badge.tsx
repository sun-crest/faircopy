import type { HTMLAttributes } from "react";

export type BadgeVariant =
  | "neutral"
  | "published"
  | "draft"
  | "latest"
  | "public"
  | "internal"
  | "danger"
  | "role";

export type BadgeProps = HTMLAttributes<HTMLSpanElement> & {
  variant?: BadgeVariant;
  dot?: boolean;
};

export function badgeClassName(
  variant: BadgeVariant = "neutral",
  dot = false,
  className?: string,
): string {
  return [
    "badge",
    `badge-${variant}`,
    dot ? "badge-dot" : null,
    className,
  ]
    .filter(Boolean)
    .join(" ");
}

export function Badge({
  variant = "neutral",
  dot = false,
  className,
  ...props
}: BadgeProps) {
  return (
    <span
      className={badgeClassName(variant, dot, className)}
      {...props}
    />
  );
}
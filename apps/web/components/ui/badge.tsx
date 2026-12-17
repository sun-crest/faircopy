import type { HTMLAttributes } from "react";

export type BadgeVariant =
  | "neutral"
  | "published"
  | "draft"
  | "latest"
  | "public"
  | "internal"
  | "role";

export type BadgeProps = HTMLAttributes<HTMLSpanElement> & {
  variant?: BadgeVariant;
};

export function badgeClassName(
  variant: BadgeVariant = "neutral",
  className?: string,
): string {
  return ["badge", `badge-${variant}`, className].filter(Boolean).join(" ");
}

export function Badge({
  variant = "neutral",
  className,
  ...props
}: BadgeProps) {
  return <span className={badgeClassName(variant, className)} {...props} />;
}

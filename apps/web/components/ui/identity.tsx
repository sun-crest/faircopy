import type { CSSProperties } from "react";

const AVATAR_CLASSES = [
  "av-terra",
  "av-spruce",
  "av-blue",
  "av-plum",
  "av-amber",
] as const;

export function initialOf(name: string, fallback = "?"): string {
  return Array.from(name.trim())[0] ?? fallback;
}

function toneIndex(seed: string): number {
  let sum = 0;
  for (let index = 0; index < seed.length; index += 1) {
    sum = (sum + seed.charCodeAt(index)) % 997;
  }
  return sum % AVATAR_CLASSES.length;
}

export function toneColor(seed: string): string {
  return `var(--avatar-${toneIndex(seed) + 1})`;
}

export type AvatarProps = {
  name: string;
  seed?: string;
  size?: "sm" | "md" | "lg";
  className?: string;
};

export function Avatar({
  name,
  seed,
  size = "md",
  className,
}: AvatarProps) {
  const classes = [
    "avatar",
    size === "sm" ? "avatar-sm" : size === "lg" ? "avatar-lg" : null,
    AVATAR_CLASSES[toneIndex(seed ?? name)],
    className,
  ]
    .filter(Boolean)
    .join(" ");

  return (
    <span className={classes} aria-hidden="true">
      {initialOf(name)}
    </span>
  );
}

export type ProjectMarkProps = {
  name: string;
  seed?: string;
  size?: "md" | "lg";
  className?: string;
};

export function ProjectMark({
  name,
  seed,
  size = "md",
  className,
}: ProjectMarkProps) {
  const style = { "--mark": toneColor(seed ?? name) } as CSSProperties;
  const classes = [
    "project-mark",
    size === "lg" ? "project-mark-lg" : null,
    className,
  ]
    .filter(Boolean)
    .join(" ");

  return (
    <span className={classes} style={style} aria-hidden="true">
      {initialOf(name, "项")}
    </span>
  );
}
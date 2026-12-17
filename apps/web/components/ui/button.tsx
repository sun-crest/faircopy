"use client";

import type { ButtonHTMLAttributes } from "react";

const VARIANT_CLASS = {
  default: "",
  primary: "btn-primary",
  dark: "btn-dark",
  ghost: "btn-ghost",
  danger: "btn-danger",
  icon: "btn-icon",
} as const;

export type ButtonVariant = keyof typeof VARIANT_CLASS;
export type ButtonSize = "sm" | "md" | "lg";

export type ButtonClassOptions = {
  variant?: ButtonVariant;
  size?: ButtonSize;
  block?: boolean;
  className?: string;
};

/** 组合原型按钮类名，也供 <Link> 等非 button 元素复用。 */
export function buttonClassName({
  variant = "default",
  size = "md",
  block = false,
  className,
}: ButtonClassOptions = {}): string {
  return [
    "btn",
    VARIANT_CLASS[variant],
    size === "sm" ? "btn-sm" : size === "lg" ? "btn-lg" : null,
    block ? "btn-block" : null,
    className,
  ]
    .filter(Boolean)
    .join(" ");
}

export type ButtonProps = ButtonHTMLAttributes<HTMLButtonElement> &
  ButtonClassOptions;

export function Button({
  variant = "default",
  size = "md",
  block = false,
  className,
  type = "button",
  ...props
}: ButtonProps) {
  return (
    <button
      type={type}
      className={buttonClassName({ variant, size, block, className })}
      {...props}
    />
  );
}
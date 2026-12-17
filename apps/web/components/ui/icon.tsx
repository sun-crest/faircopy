import type { SVGProps } from "react";
import { ICONS, type IconName } from "./icon-data";

export type IconSize = "sm" | "md" | "lg";

export type IconProps = Omit<SVGProps<SVGSVGElement>, "name"> & {
  name: IconName;
  size?: IconSize;
  /** 提供可访问名称时图标作为有意义的图形暴露，否则视为装饰性图标。 */
  label?: string;
};

export function Icon({
  name,
  size = "md",
  label,
  className,
  ...props
}: IconProps) {
  const classes = [
    "icon",
    size === "sm" ? "icon-sm" : size === "lg" ? "icon-lg" : null,
    className,
  ]
    .filter(Boolean)
    .join(" ");

  const labelled = Boolean(label);

  return (
    <svg
      className={classes}
      aria-hidden={labelled ? undefined : true}
      role={labelled ? "img" : undefined}
      aria-label={label}
      focusable="false"
      {...props}
    >
      <use href={`#${name}`} />
    </svg>
  );
}

/**
 * 内联静态 SVG symbol sprite，由根布局渲染一次，不运行时注入 DOM。
 */
export function IconSprite() {
  return (
    <svg
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
      focusable="false"
      style={{
        position: "absolute",
        width: 0,
        height: 0,
        overflow: "hidden",
      }}
    >
      {Object.entries(ICONS).map(([id, content]) => (
        <symbol key={id} id={id} viewBox="0 0 24 24">
          {content}
        </symbol>
      ))}
    </svg>
  );
}

export type { IconName };
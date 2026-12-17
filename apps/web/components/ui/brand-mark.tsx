import type { SVGProps } from "react";

export type BrandMarkProps = Omit<SVGProps<SVGSVGElement>, "children">;

export function BrandMark({ className, ...props }: BrandMarkProps) {
  return (
    <svg
      className={className ? `brand-mark ${className}` : "brand-mark"}
      viewBox="0 0 32 32"
      aria-hidden="true"
      focusable="false"
      {...props}
    >
      <rect width="32" height="32" rx="9" className="bm-bg" />
      <path
        d="M10 8.5h8.2L22 12.2V23a1.5 1.5 0 0 1-1.5 1.5h-10A1.5 1.5 0 0 1 9 23V10a1.5 1.5 0 0 1 1-1.5Z"
        className="bm-paper"
      />
      <path d="M18 8.5v4h4" className="bm-fold" />
      <path
        d="M12.5 16h6M12.5 19h4"
        className="bm-line"
        strokeWidth="1.6"
        strokeLinecap="round"
        fill="none"
      />
    </svg>
  );
}
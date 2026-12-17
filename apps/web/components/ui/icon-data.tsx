import type { ReactNode } from "react";

/* 静态图标定义，来源：prototype/assets/prototype.js。不引入图标库。 */
export const ICONS = {
  "i-grid": (
    <>
      <rect x="3" y="3" width="7" height="7" rx="1.6"/>
      <rect x="14" y="3" width="7" height="7" rx="1.6"/>
      <rect x="14" y="14" width="7" height="7" rx="1.6"/>
      <rect x="3" y="14" width="7" height="7" rx="1.6"/>
    </>
  ),
  "i-users": (
    <>
      <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/>
      <circle cx="9" cy="7" r="4"/>
      <path d="M22 21v-2a4 4 0 0 0-3-3.87"/>
      <path d="M16 3.13a4 4 0 0 1 0 7.75"/>
    </>
  ),
  "i-audit": (
    <>
      <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/>
      <path d="M14 2v6h6"/>
      <path d="M8 13h8"/>
      <path d="M8 17h6"/>
    </>
  ),
  "i-search": (
    <>
      <circle cx="11" cy="11" r="7"/>
      <path d="m21 21-4.3-4.3"/>
    </>
  ),
  "i-search-empty": (
    <>
      <circle cx="11" cy="11" r="7"/>
      <path d="m21 21-4.3-4.3"/>
      <path d="M8.5 11h5"/>
    </>
  ),
  "i-plus": (
    <>
      <path d="M12 5v14"/>
      <path d="M5 12h14"/>
    </>
  ),
  "i-chevron-down": (
    <>
      <path d="m6 9 6 6 6-6"/>
    </>
  ),
  "i-chevron-right": (
    <>
      <path d="m9 6 6 6-6 6"/>
    </>
  ),
  "i-chevron-up": (
    <>
      <path d="m18 15-6-6-6 6"/>
    </>
  ),
  "i-arrow-left": (
    <>
      <path d="M19 12H5"/>
      <path d="m12 19-7-7 7-7"/>
    </>
  ),
  "i-arrow-right": (
    <>
      <path d="M5 12h14"/>
      <path d="m12 5 7 7-7 7"/>
    </>
  ),
  "i-external": (
    <>
      <path d="M15 3h6v6"/>
      <path d="M10 14 21 3"/>
      <path d="M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"/>
    </>
  ),
  "i-file": (
    <>
      <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/>
      <path d="M14 2v6h6"/>
    </>
  ),
  "i-folder": (
    <>
      <path d="M4 20h16a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13c0 1.1.9 2 2 2Z"/>
    </>
  ),
  "i-braces": (
    <>
      <path d="M8 3H7a2 2 0 0 0-2 2v5a2 2 0 0 1-2 2 2 2 0 0 1 2 2v5c0 1.1.9 2 2 2h1"/>
      <path d="M16 3h1a2 2 0 0 1 2 2v5c0 1.1.9 2 2 2a2 2 0 0 1-2 2v5a2 2 0 0 1-2 2h-1"/>
    </>
  ),
  "i-lock": (
    <>
      <rect x="3" y="11" width="18" height="11" rx="2"/>
      <path d="M7 11V7a5 5 0 0 1 10 0v4"/>
    </>
  ),
  "i-globe": (
    <>
      <circle cx="12" cy="12" r="9"/>
      <path d="M3 12h18"/>
      <path d="M12 3a14.5 14.5 0 0 1 0 18 14.5 14.5 0 0 1 0-18z"/>
    </>
  ),
  "i-check": (
    <>
      <path d="M20 6 9 17l-5-5"/>
    </>
  ),
  "i-check-circle": (
    <>
      <circle cx="12" cy="12" r="9"/>
      <path d="m8.5 12.5 2.5 2.5 4.5-5"/>
    </>
  ),
  "i-info": (
    <>
      <circle cx="12" cy="12" r="9"/>
      <path d="M12 16v-4"/>
      <path d="M12 8h.01"/>
    </>
  ),
  "i-alert": (
    <>
      <path d="m21.7 18-8-14a2 2 0 0 0-3.4 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.7-3Z"/>
      <path d="M12 9v4"/>
      <path d="M12 17h.01"/>
    </>
  ),
  "i-clock": (
    <>
      <circle cx="12" cy="12" r="9"/>
      <path d="M12 7v5l3 2"/>
    </>
  ),
  "i-upload": (
    <>
      <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/>
      <path d="m17 8-5-5-5 5"/>
      <path d="M12 3v12"/>
    </>
  ),
  "i-download": (
    <>
      <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/>
      <path d="m7 10 5 5 5-5"/>
      <path d="M12 15V3"/>
    </>
  ),
  "i-copy": (
    <>
      <rect x="9" y="9" width="12" height="12" rx="2"/>
      <path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/>
    </>
  ),
  "i-eye": (
    <>
      <path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12Z"/>
      <circle cx="12" cy="12" r="3"/>
    </>
  ),
  "i-eye-off": (
    <>
      <path d="M9.9 4.24A9.1 9.1 0 0 1 12 4c6.5 0 10 8 10 8a18.5 18.5 0 0 1-2.16 3.19"/>
      <path d="M6.61 6.61A13.5 13.5 0 0 0 2 12s3.5 8 10 8a9.7 9.7 0 0 0 5.39-1.61"/>
      <path d="M14.12 14.12a3 3 0 1 1-4.24-4.24"/>
      <path d="M2 2l20 20"/>
    </>
  ),
  "i-logout": (
    <>
      <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/>
      <path d="m16 17 5-5-5-5"/>
      <path d="M21 12H9"/>
    </>
  ),
  "i-menu": (
    <>
      <path d="M4 6h16"/>
      <path d="M4 12h16"/>
      <path d="M4 18h16"/>
    </>
  ),
  "i-x": (
    <>
      <path d="M18 6 6 18"/>
      <path d="m6 6 12 12"/>
    </>
  ),
  "i-sliders": (
    <>
      <path d="M4 6h8"/>
      <path d="M16 6h4"/>
      <path d="M4 12h3"/>
      <path d="M11 12h9"/>
      <path d="M4 18h11"/>
      <path d="M19 18h1"/>
      <circle cx="14" cy="6" r="2"/>
      <circle cx="9" cy="12" r="2"/>
      <circle cx="17" cy="18" r="2"/>
    </>
  ),
  "i-more": (
    <>
      <circle cx="5" cy="12" r="1.4" fill="currentColor" stroke="none"/>
      <circle cx="12" cy="12" r="1.4" fill="currentColor" stroke="none"/>
      <circle cx="19" cy="12" r="1.4" fill="currentColor" stroke="none"/>
    </>
  ),
  "i-grip": (
    <>
      <circle cx="9" cy="6" r="1.2" fill="currentColor" stroke="none"/>
      <circle cx="15" cy="6" r="1.2" fill="currentColor" stroke="none"/>
      <circle cx="9" cy="12" r="1.2" fill="currentColor" stroke="none"/>
      <circle cx="15" cy="12" r="1.2" fill="currentColor" stroke="none"/>
      <circle cx="9" cy="18" r="1.2" fill="currentColor" stroke="none"/>
      <circle cx="15" cy="18" r="1.2" fill="currentColor" stroke="none"/>
    </>
  ),
  "i-link": (
    <>
      <path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"/>
      <path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"/>
    </>
  ),
  "i-image": (
    <>
      <rect x="3" y="3" width="18" height="18" rx="2"/>
      <circle cx="9" cy="9" r="2"/>
      <path d="m21 15-3.09-3.09a2 2 0 0 0-2.82 0L6 21"/>
    </>
  ),
  "i-paperclip": (
    <>
      <path d="m21.44 11.05-9.19 9.19a6 6 0 0 1-8.49-8.49l9.19-9.19a4 4 0 0 1 5.66 5.66l-9.2 9.19a2 2 0 0 1-2.83-2.83l8.49-8.48"/>
    </>
  ),
  "i-list": (
    <>
      <path d="M8 6h13"/>
      <path d="M8 12h13"/>
      <path d="M8 18h13"/>
      <path d="M3 6h.01"/>
      <path d="M3 12h.01"/>
      <path d="M3 18h.01"/>
    </>
  ),
  "i-hash": (
    <>
      <path d="M4 9h16"/>
      <path d="M4 15h16"/>
      <path d="M10 3 8 21"/>
      <path d="M16 3l-2 18"/>
    </>
  ),
  "i-code": (
    <>
      <path d="m16 18 6-6-6-6"/>
      <path d="m8 6-6 6 6 6"/>
    </>
  ),
  "i-mail": (
    <>
      <rect x="2" y="4" width="20" height="16" rx="2"/>
      <path d="m22 7-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7"/>
    </>
  ),
  "i-key": (
    <>
      <circle cx="7.5" cy="15.5" r="4.5"/>
      <path d="m10.7 12.3 8.8-8.8"/>
      <path d="m17 6 2.5 2.5"/>
      <path d="m14.5 8.5 2.5 2.5"/>
    </>
  ),
  "i-palette": (
    <>
      <circle cx="13.5" cy="6.5" r=".9" fill="currentColor" stroke="none"/>
      <circle cx="17.5" cy="10.5" r=".9" fill="currentColor" stroke="none"/>
      <circle cx="8.5" cy="7.5" r=".9" fill="currentColor" stroke="none"/>
      <circle cx="6.5" cy="12.5" r=".9" fill="currentColor" stroke="none"/>
      <path d="M12 2C6.5 2 2 6.5 2 12s4.5 10 10 10c.93 0 1.65-.75 1.65-1.69 0-.44-.18-.84-.44-1.13-.29-.29-.44-.65-.44-1.12a1.64 1.64 0 0 1 1.67-1.67h2c3.05 0 5.56-2.5 5.56-5.55C22 6.01 17.46 2 12 2z"/>
    </>
  ),
  "i-terminal": (
    <>
      <path d="m4 17 6-6-6-6"/>
      <path d="M12 19h8"/>
    </>
  ),
  "i-shield": (
    <>
      <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/>
      <path d="m9 12 2 2 4-4"/>
    </>
  ),
  "i-book": (
    <>
      <path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20"/>
      <path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z"/>
    </>
  ),
  "i-zap": (
    <>
      <path d="M13 2 3 14h9l-1 8 10-12h-9l1-8z"/>
    </>
  ),
  "i-trash": (
    <>
      <path d="M3 6h18"/>
      <path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6"/>
      <path d="M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"/>
      <path d="M10 11v6"/>
      <path d="M14 11v6"/>
    </>
  ),
  "i-pencil": (
    <>
      <path d="M17 3a2.85 2.83 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5Z"/>
      <path d="m15 5 4 4"/>
    </>
  ),
  "i-calendar": (
    <>
      <rect x="3" y="4" width="18" height="18" rx="2"/>
      <path d="M16 2v4"/>
      <path d="M8 2v4"/>
      <path d="M3 10h18"/>
    </>
  ),
  "i-filter": (
    <>
      <path d="M22 3H2l8 9.46V19l4 2v-8.54L22 3z"/>
    </>
  ),
  "i-refresh": (
    <>
      <path d="M3 12a9 9 0 0 1 15-6.7L21 8"/>
      <path d="M21 3v5h-5"/>
      <path d="M21 12a9 9 0 0 1-15 6.7L3 16"/>
      <path d="M3 21v-5h5"/>
    </>
  ),
  "i-history": (
    <>
      <path d="M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8"/>
      <path d="M3 3v5h5"/>
      <path d="M12 7v5l4 2"/>
    </>
  ),
  "i-home": (
    <>
      <path d="m3 9 9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>
      <path d="M9 22V12h6v10"/>
    </>
  ),
  "i-layers": (
    <>
      <path d="m12 2 10 5-10 5L2 7l10-5z"/>
      <path d="m2 17 10 5 10-5"/>
      <path d="m2 12 10 5 10-5"/>
    </>
  ),
  "i-command": (
    <>
      <path d="M18 3a3 3 0 0 0-3 3v12a3 3 0 0 0 3 3 3 3 0 0 0 3-3 3 3 0 0 0-3-3H6a3 3 0 0 0-3 3 3 3 0 0 0 3 3 3 3 0 0 0 3-3V6a3 3 0 0 0-3-3 3 3 0 0 0-3 3 3 3 0 0 0 3 3h12a3 3 0 0 0 3-3 3 3 0 0 0-3-3z"/>
    </>
  ),
  "i-tag": (
    <>
      <path d="M12 2H2v10l9.29 9.29a1 1 0 0 0 1.42 0l8.58-8.58a1 1 0 0 0 0-1.42z"/>
      <circle cx="7" cy="7" r="1.5"/>
    </>
  ),
} satisfies Record<string, ReactNode>;

export type IconName = keyof typeof ICONS;

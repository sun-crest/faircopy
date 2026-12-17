import localFont from "next/font/local";

/*
 * 自托管拉丁字体（OFL），通过 next/font/local 生成带哈希的静态资源与 CSS 变量。
 * 中文字体与系统字体回退在 styles/tokens.css 的 --font-* 字体栈中保留；
 * 不产生运行时 Google Fonts 请求。
 */

export const instrumentSerif = localFont({
  src: [
    {
      path: "./fonts/instrument-serif-latin-400-normal.woff2",
      weight: "400",
      style: "normal",
    },
    {
      path: "./fonts/instrument-serif-latin-400-italic.woff2",
      weight: "400",
      style: "italic",
    },
  ],
  variable: "--font-instrument-serif",
  display: "swap",
  preload: true,
});

export const inter = localFont({
  src: [
    {
      path: "./fonts/inter-latin-variable.woff2",
      weight: "100 900",
      style: "normal",
    },
  ],
  variable: "--font-inter",
  display: "swap",
  preload: true,
});

export const jetbrainsMono = localFont({
  src: [
    {
      path: "./fonts/jetbrains-mono-latin-variable.woff2",
      weight: "100 800",
      style: "normal",
    },
  ],
  variable: "--font-jetbrains-mono",
  display: "swap",
  preload: true,
});
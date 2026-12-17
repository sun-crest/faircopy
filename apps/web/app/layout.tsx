import type { ReactNode } from "react";
import { ThemeProvider } from "@/components/theme-provider";
import { IconSprite } from "@/components/ui/icon";
import { ToastProvider } from "@/components/ui/toast";
import { THEME_INIT_SCRIPT } from "@/lib/theme";
import { instrumentSerif, inter, jetbrainsMono } from "./fonts";
import "../styles/tokens.css";
import "../styles/themes.css";
import "../styles/base.css";
import "../styles/layout.css";
import "../styles/components.css";
import "../styles/prose.css";

export const metadata = {
  title: "Faircopy",
};

const fontVariables = [
  inter.variable,
  instrumentSerif.variable,
  jetbrainsMono.variable,
].join(" ");

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html
      lang="zh-CN"
      data-theme="cobalt"
      className={fontVariables}
      suppressHydrationWarning
    >
      <head>
        <script
          id="fc-theme-init"
          dangerouslySetInnerHTML={{ __html: THEME_INIT_SCRIPT }}
        />
      </head>
      <body>
        <IconSprite />
        <ThemeProvider>
          <ToastProvider>{children}</ToastProvider>
        </ThemeProvider>
      </body>
    </html>
  );
}
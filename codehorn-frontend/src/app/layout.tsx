import type { Metadata } from "next";
import "../index.css";
import { THEME_BOOT_SCRIPT } from "../components/ThemeSwitcher";
import QueryClientProvider from "../components/QueryClientProvider";

export const metadata: Metadata = {
  title: "CodeHorn - Sandbox & Coding Platform",
  description:
    "A professional platform for coding challenges, sandboxing, and performance evaluations.",
};

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html lang="en" suppressHydrationWarning>
      <head>
        <script dangerouslySetInnerHTML={{ __html: THEME_BOOT_SCRIPT }} />
      </head>
      <body
        className="antialiased bg-zinc-950 text-zinc-100 font-sans"
        suppressHydrationWarning
      >
        <QueryClientProvider>{children}</QueryClientProvider>
      </body>
    </html>
  );
}

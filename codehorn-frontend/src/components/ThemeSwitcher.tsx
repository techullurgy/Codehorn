"use client";

import { useEditorStore } from "@/src/store/hooks/use-editor-store";
import { Moon, Sun } from "lucide-react";
import { useEffect, useState } from "react";

type Theme = "dark" | "light";
export const THEME_KEY = "codehorn-theme";

/** Runs before first paint (see the root layout) so there is no flash of the wrong theme. */
export const THEME_BOOT_SCRIPT = `try{var t=localStorage.getItem("${THEME_KEY}");if(t==="light")document.documentElement.classList.add("global-theme-light")}catch(e){}`;

export const ThemeSwitcher = () => {
  const [theme, setTheme] = useState<Theme>("dark");
  const setEditorTheme = useEditorStore((s) => s.setTheme);

  const apply = (next: Theme) => {
    setTheme(next);
    document.documentElement.classList.toggle("global-theme-light", next === "light");
    setEditorTheme(next === "light" ? "codehorn-light" : "codehorn-dark");
    try {
      localStorage.setItem(THEME_KEY, next);
    } catch {}
  };

  useEffect(() => {
    const stored = document.documentElement.classList.contains("global-theme-light") ? "light" : "dark";
    setTheme(stored);
    setEditorTheme(stored === "light" ? "codehorn-light" : "codehorn-dark");
  }, [setEditorTheme]);

  const item = (value: Theme, label: string, icon: React.ReactNode) => (
    <button
      onClick={() => apply(value)}
      aria-pressed={theme === value}
      className={`p-1.5 rounded-md transition-all ${
        theme === value
          ? "bg-brand text-brand-ink shadow-sm"
          : "text-zinc-500 hover:text-zinc-200"
      }`}
      title={label}
    >
      {icon}
    </button>
  );

  return (
    <div className="flex items-center bg-zinc-900 p-0.5 rounded-lg border border-zinc-800" id="theme-switcher">
      {item("dark", "Dark theme", <Moon className="w-3.5 h-3.5" />)}
      {item("light", "Light theme", <Sun className="w-3.5 h-3.5" />)}
    </div>
  );
};

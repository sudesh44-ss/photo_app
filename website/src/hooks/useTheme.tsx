"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useState,
  type ReactNode,
} from "react";

export type ThemeMode = "dark" | "light";
export type SiteSkin = "editorial" | "app";

interface ThemeContextValue {
  theme: ThemeMode;
  toggleTheme: () => void;
  setTheme: (next: ThemeMode) => void;
  skin: SiteSkin;
  toggleSkin: () => void;
  setSkin: (next: SiteSkin) => void;
}

const ThemeContext = createContext<ThemeContextValue>({
  theme: "light",
  toggleTheme: () => {},
  setTheme: () => {},
  skin: "editorial",
  toggleSkin: () => {},
  setSkin: () => {},
});

export function ThemeProvider({ children }: { children: ReactNode }) {
  const [theme, setThemeState] = useState<ThemeMode>("light");
  const [skin, setSkinState] = useState<SiteSkin>("editorial");

  useEffect(() => {
    try {
      const savedTheme = localStorage.getItem("glimpse_theme");
      if (savedTheme === "dark" || savedTheme === "light") {
        setThemeState(savedTheme);
      }
      const savedSkin = localStorage.getItem("glimpse_skin");
      if (savedSkin === "editorial" || savedSkin === "app") {
        setSkinState(savedSkin);
      }
    } catch {
      // Ignore storage errors
    }
  }, []);

  useEffect(() => {
    document.documentElement.setAttribute("data-theme", theme);
    document.documentElement.setAttribute("data-skin", skin);
    try {
      localStorage.setItem("glimpse_theme", theme);
      localStorage.setItem("glimpse_skin", skin);
    } catch {
      // Ignore storage errors
    }
    const metaTheme = document.querySelector('meta[name="theme-color"]');
    if (metaTheme) {
      const color =
        skin === "app"
          ? theme === "dark"
            ? "#000000"
            : "#f6f7f9"
          : theme === "dark"
          ? "#0f0e0c"
          : "#f1eadc";
      metaTheme.setAttribute("content", color);
    }
  }, [theme, skin]);

  const setTheme = useCallback((next: ThemeMode) => {
    setThemeState(next);
  }, []);

  const toggleTheme = useCallback(() => {
    setThemeState((prev) => (prev === "dark" ? "light" : "dark"));
  }, []);

  const setSkin = useCallback((next: SiteSkin) => {
    setSkinState(next);
  }, []);

  const toggleSkin = useCallback(() => {
    setSkinState((prev) => (prev === "editorial" ? "app" : "editorial"));
  }, []);

  return (
    <ThemeContext.Provider
      value={{ theme, toggleTheme, setTheme, skin, toggleSkin, setSkin }}
    >
      {children}
    </ThemeContext.Provider>
  );
}

export function useTheme(): ThemeContextValue {
  return useContext(ThemeContext);
}

"use client";

import {
  createContext,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from "react";
import {
  APP_LANGUAGES,
  SYSTEM_LANGUAGE_CODE,
  getUiStrings,
  type AppLanguage,
  type UiStrings,
} from "@/data/languages";

const STORAGE_KEY = "glimpse_lang";

interface LanguageContextValue {
  languageCode: string;
  activeLanguage: AppLanguage;
  setLanguageCode: (code: string) => void;
  strings: UiStrings;
}

const LanguageContext = createContext<LanguageContextValue | null>(null);

function resolveEffectiveCode(savedCode: string): string {
  if (savedCode !== SYSTEM_LANGUAGE_CODE) return savedCode;
  if (typeof navigator === "undefined") return "en";
  const browserTag = (navigator.language || "en").toLowerCase();
  const exact = APP_LANGUAGES.find(
    (l) => l.code !== SYSTEM_LANGUAGE_CODE && l.code.toLowerCase() === browserTag
  );
  if (exact) return exact.code;
  const base = browserTag.split("-")[0];
  const byBase = APP_LANGUAGES.find(
    (l) => l.code !== SYSTEM_LANGUAGE_CODE && l.code.toLowerCase() === base
  );
  return byBase?.code || "en";
}

export function LanguageProvider({ children }: { children: ReactNode }) {
  const [languageCode, setLanguageCodeState] = useState<string>(SYSTEM_LANGUAGE_CODE);

  useEffect(() => {
    try {
      const saved = localStorage.getItem(STORAGE_KEY);
      if (saved && APP_LANGUAGES.some((l) => l.code === saved)) {
        setLanguageCodeState(saved);
      }
    } catch {
      // Ignore storage failures
    }
  }, []);

  useEffect(() => {
    const effective = resolveEffectiveCode(languageCode);
    const meta = APP_LANGUAGES.find((l) => l.code === effective);
    const htmlLang = effective === "en-IN-hinglish" ? "en-IN" : effective;
    document.documentElement.lang = htmlLang;
    document.documentElement.dir = meta?.isRtl ? "rtl" : "ltr";
  }, [languageCode]);

  const setLanguageCode = (code: string) => {
    setLanguageCodeState(code);
    try {
      localStorage.setItem(STORAGE_KEY, code);
    } catch {
      // Ignore storage failures
    }
  };

  const value = useMemo<LanguageContextValue>(() => {
    const effective = resolveEffectiveCode(languageCode);
    const activeLanguage =
      APP_LANGUAGES.find((l) => l.code === languageCode) ?? APP_LANGUAGES[0];
    return {
      languageCode,
      activeLanguage,
      setLanguageCode,
      strings: getUiStrings(effective),
    };
  }, [languageCode]);

  return (
    <LanguageContext.Provider value={value}>{children}</LanguageContext.Provider>
  );
}

export function useLanguage(): LanguageContextValue {
  const ctx = useContext(LanguageContext);
  if (!ctx) {
    throw new Error("useLanguage must be used within LanguageProvider");
  }
  return ctx;
}

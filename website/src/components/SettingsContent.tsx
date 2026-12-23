"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import {
  SYSTEM_LANGUAGE_CODE,
  filterLanguages,
  type LanguageTab,
} from "@/data/languages";
import { useLanguage } from "@/hooks/useLanguage";
import legalStyles from "./LegalPage.module.css";
import styles from "./SettingsContent.module.css";

export function SettingsContent() {
  const { languageCode, activeLanguage, setLanguageCode, strings } = useLanguage();
  const [activeTab, setActiveTab] = useState<LanguageTab>("all");
  const [query, setQuery] = useState("");

  const filtered = useMemo(
    () => filterLanguages(activeTab, query),
    [activeTab, query]
  );

  const tabs: { id: LanguageTab; label: string }[] = [
    { id: "all", label: strings.tabAll },
    { id: "india", label: strings.tabIndia },
    { id: "global", label: strings.tabGlobal },
  ];

  return (
    <main className={legalStyles.page}>
      <div className={legalStyles.inner}>
        <Link href="/" className={legalStyles.backLink}>
          {strings.backToGlimpse}
        </Link>

        <div className={legalStyles.eyebrowRow}>
          <span className={legalStyles.badge}>Preferences</span>
          <span className={`${legalStyles.badge} ${legalStyles.badgeMint}`}>
            {activeLanguage.code === SYSTEM_LANGUAGE_CODE
              ? strings.systemDefault
              : activeLanguage.englishName}
          </span>
        </div>

        <h1 className={legalStyles.title}>{strings.settingsTitle}</h1>
        <p className={legalStyles.lead}>{strings.settingsLead}</p>

        <section className={legalStyles.card}>
          <h2 className={legalStyles.sectionTitle} style={{ fontSize: "1.45rem", marginBottom: "6px" }}>
            {strings.languageTitle}
          </h2>
          <p className={legalStyles.bodyText} style={{ marginBottom: "18px" }}>
            {strings.languageSubtitle}
          </p>

          <div className={styles.tabTrack} role="tablist" aria-label="Language region filter">
            {tabs.map((tab) => {
              const selected = activeTab === tab.id;
              return (
                <button
                  key={tab.id}
                  type="button"
                  role="tab"
                  aria-selected={selected}
                  className={`${styles.tabBtn} ${selected ? styles.tabBtnActive : ""}`}
                  onClick={() => setActiveTab(tab.id)}
                >
                  {tab.label}
                </button>
              );
            })}
          </div>

          <div className={styles.searchPill}>
            <svg
              className={styles.searchIcon}
              width="16"
              height="16"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="2"
              aria-hidden="true"
            >
              <circle cx="11" cy="11" r="7" />
              <path d="m20 20-3.5-3.5" />
            </svg>
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder={strings.searchLanguages}
              aria-label={strings.searchLanguages}
              className={styles.searchInput}
            />
            {query && (
              <button
                type="button"
                className={styles.clearBtn}
                onClick={() => setQuery("")}
                aria-label="Clear search"
              >
                <svg
                  width="13"
                  height="13"
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="2.2"
                  strokeLinecap="round"
                  aria-hidden="true"
                >
                  <path d="M18 6 6 18M6 6l12 12" />
                </svg>
              </button>
            )}
          </div>

          {filtered.length === 0 ? (
            <div className={legalStyles.previewPlaceholder} style={{ minHeight: "120px" }}>
              <span>
                {strings.noLanguagesMatch} &ldquo;{query}&rdquo;
              </span>
            </div>
          ) : (
            <div className={styles.langGrid} role="radiogroup" aria-label={strings.languageTitle}>
              {filtered.map((lang) => {
                const isSelected = lang.code === languageCode;
                const primary =
                  lang.code === SYSTEM_LANGUAGE_CODE
                    ? strings.systemDefault
                    : lang.nativeName;
                const secondary =
                  lang.code === SYSTEM_LANGUAGE_CODE
                    ? strings.followBrowser
                    : lang.englishName;
                return (
                  <button
                    key={lang.code}
                    type="button"
                    role="radio"
                    aria-checked={isSelected}
                    className={`${styles.langCard} ${isSelected ? styles.langCardActive : ""}`}
                    onClick={() => setLanguageCode(lang.code)}
                  >
                    <span>
                      <span className={styles.langNative}>{primary}</span>
                      <span className={styles.langEnglish}>{secondary}</span>
                    </span>
                    <span
                      className={`${styles.checkCircle} ${isSelected ? styles.checkCircleActive : ""}`}
                      aria-hidden="true"
                    >
                      <svg
                        width="12"
                        height="12"
                        viewBox="0 0 24 24"
                        fill="none"
                        stroke="currentColor"
                        strokeWidth="3"
                        strokeLinecap="round"
                        strokeLinejoin="round"
                      >
                        <path d="M20 6 9 17l-5-5" />
                      </svg>
                    </span>
                  </button>
                );
              })}
            </div>
          )}
        </section>
      </div>
    </main>
  );
}

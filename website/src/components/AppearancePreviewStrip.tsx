"use client";

import { useState } from "react";
import styles from "./AppearancePreviewStrip.module.css";

const FONT_CHOICES = [
  { name: "System Default", stack: "inherit" },
  { name: "Serif Classic", stack: "Georgia, Cambria, serif" },
  { name: "Tech Mono", stack: "ui-monospace, SFMono-Regular, monospace" },
] as const;

type LangGroup = "All" | "India" | "Global";

const LANG_SAMPLES: Record<LangGroup, string[]> = {
  All: ["System Default", "English", "Hinglish", "हिन्दी", "বাংলা", "मराठी", "தமிழ்", "Español", "日本語"],
  India: ["हिन्दी", "বাংলা", "मराठी", "తెలుగు", "தமிழ்", "ગુજરાતી", "اردو", "ಕನ್ನಡ", "മലയാളം", "ਪੰਜਾਬੀ"],
  Global: ["English", "简体中文", "Español", "Français", "Português", "Русский", "日本語", "Deutsch", "한국어"],
};

export function AppearancePreviewStrip() {
  const [fontIdx, setFontIdx] = useState(0);
  const [fontPercent, setFontPercent] = useState(100);
  const [langTab, setLangTab] = useState<LangGroup>("All");

  const activeFont = FONT_CHOICES[fontIdx];
  const scale = fontPercent / 100;

  return (
    <section id="appearance" className={styles.section}>
      <div className="container">
        <div className={styles.header}>
          <span className={styles.eyebrow}>Deep Customization</span>
          <h2 className={styles.title}>Fonts, Scale &amp; 22+ Languages</h2>
          <p className={styles.subtitle}>
            Personalize Glimpse right from Settings → Appearance with 29 downloadable Google Fonts, A− / A+ typography scaling, and instant India &amp; Global locale tabs.
          </p>
        </div>

        <div className={styles.grid}>
          {/* Interactive Font Style & Font Size Card */}
          <div className={styles.card}>
            <div className={styles.cardTop}>
              <strong style={{ fontSize: 15 }}>Font Style &amp; Size</strong>
              <div className={styles.pillRow}>
                {FONT_CHOICES.map((f, idx) => (
                  <button
                    key={f.name}
                    type="button"
                    className={`${styles.pillBtn} ${idx === fontIdx ? styles.pillBtnActive : ""}`}
                    onClick={() => setFontIdx(idx)}
                  >
                    {f.name.split(" ")[0]}
                  </button>
                ))}
              </div>
            </div>

            <div className={styles.previewBox} style={{ fontFamily: activeFont.stack }}>
              <div className={styles.previewTag}>LIVE PREVIEW • {fontPercent}%</div>
              <div style={{ fontSize: `${20 * scale}px`, fontWeight: 700, lineHeight: 1.25 }}>
                Bug Report
              </div>
              <div style={{ fontSize: `${12.5 * scale}px`, opacity: 0.72, marginTop: 4 }}>
                28 items • Saved locally on device
              </div>
              <div style={{ fontSize: `${13.5 * scale}px`, marginTop: 8, lineHeight: 1.45 }}>
                Your offline-first memories, organized privately with zero cloud uploads.
              </div>
            </div>

            <div className={styles.sliderRow}>
              <button
                type="button"
                className={styles.stepBtn}
                onClick={() => setFontPercent((p) => Math.max(85, p - 5))}
              >
                A−
              </button>
              <input
                type="range"
                min={85}
                max={130}
                step={5}
                value={fontPercent}
                onChange={(e) => setFontPercent(Number(e.target.value))}
                className={styles.slider}
                aria-label="Preview font scale"
              />
              <button
                type="button"
                className={styles.stepBtn}
                onClick={() => setFontPercent((p) => Math.min(130, p + 5))}
              >
                A+
              </button>
            </div>
          </div>

          {/* Segmented Pill Language Tabs Preview */}
          <div className={styles.card}>
            <div className={styles.cardTop}>
              <strong style={{ fontSize: 15 }}>Language Picker</strong>
              <span style={{ fontSize: 12, opacity: 0.65 }}>All • India • Global</span>
            </div>

            <div className={styles.pillRow} style={{ width: "100%", justifyContent: "space-between" }}>
              {(["All", "India", "Global"] as const).map((tab) => (
                <button
                  key={tab}
                  type="button"
                  style={{ flex: 1 }}
                  className={`${styles.pillBtn} ${langTab === tab ? styles.pillBtnActive : ""}`}
                  onClick={() => setLangTab(tab)}
                >
                  {tab}
                </button>
              ))}
            </div>

            <div className={styles.langGrid}>
              {LANG_SAMPLES[langTab].map((lang) => (
                <span key={lang} className={styles.langChip}>
                  {lang}
                </span>
              ))}
            </div>
          </div>
        </div>

        {/* Privacy Horizon Stats Strip */}
        <div className={styles.statsRow}>
          <div className={styles.statCard}>
            <div className={styles.statVal}>0 KB</div>
            <div className={styles.statLbl}>Cloud Upload</div>
          </div>
          <div className={styles.statCard}>
            <div className={styles.statVal}>100%</div>
            <div className={styles.statLbl}>Offline-First</div>
          </div>
          <div className={styles.statCard}>
            <div className={styles.statVal}>29+</div>
            <div className={styles.statLbl}>Google Fonts</div>
          </div>
          <div className={styles.statCard}>
            <div className={styles.statVal}>22+</div>
            <div className={styles.statLbl}>Languages</div>
          </div>
        </div>
      </div>

      <div className={styles.horizonGlow} aria-hidden="true" />
    </section>
  );
}

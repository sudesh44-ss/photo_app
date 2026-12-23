"use client";

import { useState } from "react";
import Link from "next/link";
import {
  FEATURE_CATEGORIES,
  GLIMPSE_FEATURES,
  type FeatureCategory,
} from "@/data/features";
import styles from "./LegalPage.module.css";

export function FeaturesContent() {
  const [activeCategory, setActiveCategory] = useState<"All" | FeatureCategory>("All");

  const visible =
    activeCategory === "All"
      ? GLIMPSE_FEATURES
      : GLIMPSE_FEATURES.filter((f) => f.category === activeCategory);

  return (
    <main className={styles.page}>
      <div className={styles.inner} style={{ maxWidth: "960px" }}>
        <Link href="/" className={styles.backLink}>
          ← Back to Glimpse
        </Link>

        <div className={styles.eyebrowRow}>
          <span className={`${styles.badge} ${styles.badgeMint}`}>Local-First</span>
          <span className={styles.badge}>{GLIMPSE_FEATURES.length} Features</span>
        </div>

        <h1 className={styles.title}>
          Every Feature, <em>Built Local-First.</em>
        </h1>
        <p className={styles.lead}>
          Explore everything inside Glimpse—from offline OCR and face clustering to 28 bundled fonts and 2-tier media safety.
        </p>

        {/* Category Filter Pills */}
        <div
          role="tablist"
          aria-label="Filter features by category"
          style={{
            display: "flex",
            flexWrap: "wrap",
            gap: "8px",
            marginBottom: "28px",
          }}
        >
          {FEATURE_CATEGORIES.map((cat) => {
            const active = cat === activeCategory;
            return (
              <button
                key={cat}
                type="button"
                role="tab"
                aria-selected={active}
                onClick={() => setActiveCategory(cat)}
                style={{
                  border: `1px solid ${active ? "var(--text-primary)" : "var(--hairline)"}`,
                  background: active ? "var(--text-primary)" : "var(--bg-elevated)",
                  color: active ? "var(--bg-canvas)" : "var(--text-secondary)",
                  borderRadius: "999px",
                  padding: "8px 16px",
                  fontSize: "0.8rem",
                  fontWeight: 600,
                  cursor: "pointer",
                  whiteSpace: "nowrap",
                  transition: "all 0.2s ease",
                }}
              >
                {cat}
              </button>
            );
          })}
        </div>

        <div
          style={{
            display: "grid",
            gridTemplateColumns: "repeat(auto-fit, minmax(300px, 1fr))",
            gap: "16px",
          }}
        >
          {visible.map((feature) => (
            <article key={feature.id} className={styles.card}>
              <div
                style={{
                  display: "flex",
                  alignItems: "center",
                  justifyContent: "space-between",
                  gap: "10px",
                  marginBottom: "10px",
                }}
              >
                <span
                  style={{
                    fontFamily: "var(--font-mono), monospace",
                    fontSize: "0.66rem",
                    fontWeight: 600,
                    letterSpacing: "0.1em",
                    textTransform: "uppercase",
                    color: "var(--accent-clay)",
                  }}
                >
                  {feature.category}
                </span>
                <span className={`${styles.badge} ${styles.badgeMint}`}>
                  {feature.badge}
                </span>
              </div>

              <h2 className={styles.sectionTitle} style={{ fontSize: "1.55rem" }}>
                {feature.title}
              </h2>
              <p className={styles.bodyText}>{feature.summary}</p>

              <ul className={styles.list}>
                {feature.highlights.map((item) => (
                  <li key={item}>{item}</li>
                ))}
              </ul>
            </article>
          ))}
        </div>
      </div>
    </main>
  );
}

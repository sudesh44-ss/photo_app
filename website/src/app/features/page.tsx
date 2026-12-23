import type { Metadata } from "next";
import Link from "next/link";
import { GLIMPSE_FEATURES } from "@/data/features";
import styles from "@/components/LegalPage.module.css";

export const metadata: Metadata = {
  title: "Features — Glimpse",
  description:
    "Explore every local-first AI, privacy, media, and customization feature inside Glimpse.",
};

export default function FeaturesIntroPage() {
  const firstFeature = GLIMPSE_FEATURES[0];

  return (
    <article>
      <div className={styles.eyebrowRow}>
        <span className={`${styles.badge} ${styles.badgeMint}`}>
          Local-First • {GLIMPSE_FEATURES.length} Features
        </span>
      </div>

      <h1 className={styles.title}>
        Every Feature, <em>Built Local-First.</em>
      </h1>
      <p className={styles.lead}>
        Glimpse combines offline OCR, on-device face clustering, safe storage cleanup, 2-tier media security, and 28 bundled fonts—running entirely on your Android device without silent uploads or trackers.
      </p>
      <p className={styles.bodyText} style={{ marginBottom: "32px" }}>
        Use the sidebar on the left (or the search icon above) to jump to any capability, or start reading from the first guide below.
      </p>

      <Link
        href={`/features/${firstFeature.id}`}
        style={{
          display: "inline-flex",
          alignItems: "center",
          gap: "8px",
          padding: "13px 26px",
          borderRadius: "999px",
          background: "var(--text-primary)",
          color: "var(--bg-canvas)",
          textDecoration: "none",
          fontWeight: 600,
          fontSize: "0.92rem",
        }}
      >
        Explore Glimpse Features →
      </Link>
    </article>
  );
}

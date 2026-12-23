"use client";

import Link from "next/link";
import { useLanguage } from "@/hooks/useLanguage";
import styles from "./LegalPage.module.css";

interface ExtensionCatalogItem {
  id: string;
  name: string;
  description: string;
  version: string;
  category: string;
  status: "available" | "planned";
}

/**
 * Easy-to-extend catalog mirroring Glimpse Android's `ExtensionRegistry`.
 * Currently empty (`0 Active`) until optional add-ons are published.
 */
const WEBSITE_EXTENSIONS_CATALOG: readonly ExtensionCatalogItem[] = [];

export function ExtensionsContent() {
  const { strings } = useLanguage();

  return (
    <main className={styles.page}>
      <div className={styles.inner}>
        <Link href="/" className={styles.backLink}>
          {strings.backToGlimpse}
        </Link>

        <div className={styles.eyebrowRow}>
          <span className={styles.badge}>Optional Add-Ons</span>
          <span className={`${styles.badge} ${styles.badgeMint}`}>
            {strings.extensionsStatusLabel}
          </span>
        </div>

        <h1 className={styles.title}>{strings.extensionsTitle}</h1>
        <p className={styles.lead}>{strings.extensionsLead}</p>

        <div className={styles.cardStack}>
          <section className={styles.card}>
            <h2 className={styles.sectionTitle} style={{ fontSize: "1.35rem", marginBottom: "10px" }}>
              How Glimpse Extensions work
            </h2>
            <p className={styles.bodyText}>
              Inside <strong>Settings → Extensions</strong> in the Glimpse Android app, optional plugins live inside their own isolated folder on your phone. You can install, enable, disable, update, or remove any extension independently — keeping the core app lightweight and private.
            </p>
            <ul className={styles.list}>
              <li>Zero bloat: core gallery stays fast even if you never install add-ons.</li>
              <li>Isolated storage: each extension lives under its own app-private directory.</li>
              <li>Full control: turn individual add-ons ON or OFF at any time.</li>
            </ul>
          </section>

          <section className={styles.card}>
            <h2 className={styles.sectionTitle} style={{ fontSize: "1.35rem", marginBottom: "10px" }}>
              Available Extensions
            </h2>
            {WEBSITE_EXTENSIONS_CATALOG.length === 0 ? (
              <div className={styles.previewPlaceholder} style={{ minHeight: "150px" }}>
                <svg
                  width="26"
                  height="26"
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="1.7"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                  aria-hidden="true"
                  style={{ opacity: 0.6 }}
                >
                  <path d="M12 3v3m0 12v3M3 12h3m12 0h3" />
                  <rect x="7" y="7" width="10" height="10" rx="2.5" />
                </svg>
                <span>No optional extensions published yet — the framework is ready inside Glimpse v5.0.</span>
              </div>
            ) : (
              <div style={{ display: "grid", gap: "12px" }}>
                {WEBSITE_EXTENSIONS_CATALOG.map((ext) => (
                  <div key={ext.id} className={styles.card} style={{ padding: "16px 18px" }}>
                    <strong>{ext.name}</strong> · <span>v{ext.version}</span>
                    <p className={styles.bodyText} style={{ marginTop: "6px" }}>{ext.description}</p>
                  </div>
                ))}
              </div>
            )}
          </section>
        </div>
      </div>
    </main>
  );
}

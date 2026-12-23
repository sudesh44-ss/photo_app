import type { Metadata } from "next";
import Link from "next/link";
import { GITHUB_REPO_URL } from "@/data/releases";
import styles from "@/components/LegalPage.module.css";

export const metadata: Metadata = {
  title: "Terms & Conditions — Glimpse",
  description:
    "Terms of use for the Glimpse Android AI Media Vault and website.",
};

export default function TermsPage() {
  return (
    <main className={styles.page}>
      <div className={styles.inner}>
        <Link href="/" className={styles.backLink}>
          ← Back to Glimpse
        </Link>

        <div className={styles.eyebrowRow}>
          <span className={`${styles.badge} ${styles.badgeMint}`}>Plain English</span>
          <span className={styles.badge}>Last updated: December 2026</span>
        </div>

        <h1 className={styles.title}>
          Terms &amp; <em>Conditions.</em>
        </h1>
        <p className={styles.lead}>
          By downloading or using Glimpse from <code>glimpse.sudeshcreation.shop</code> or GitHub Releases, you agree to these straightforward terms.
        </p>

        <div className={styles.cardStack}>
          <section className={styles.card}>
            <h2 className={styles.sectionTitle}>1. Acceptance &amp; License</h2>
            <p className={styles.bodyText}>
              Glimpse is provided under a free, personal-use license for Android devices. You may install official signed APKs published on <code>glimpse.sudeshcreation.shop</code> and our GitHub Releases page.
            </p>
          </section>

          <section className={styles.card}>
            <h2 className={styles.sectionTitle}>2. User Responsibility &amp; Backups</h2>
            <ul className={styles.list}>
              <li>You remain solely responsible for your photos, videos, documents, and keeping any Vault/backup passphrases safe.</li>
              <li>Before sideloading any APK, we recommend verifying its published <strong>SHA-256 checksum</strong> in the Download Hub or <code>/releases</code> archive.</li>
              <li>Use Recycle Bin recovery and encrypted backups regularly for irreplaceable media.</li>
            </ul>
          </section>

          <section className={styles.card}>
            <h2 className={styles.sectionTitle}>3. AI, OCR &amp; Suspicious Mode Disclaimer</h2>
            <p className={styles.bodyText}>
              On-device OCR search, face clustering, duplicate cleanup suggestions, and <strong>Suspicious Mode</strong> security alerts are automated aids. They can occasionally miss items or produce false positives—always review flagged files before permanently deleting them.
            </p>
          </section>

          <section className={styles.card}>
            <h2 className={styles.sectionTitle}>4. Opt-In Diagnostics</h2>
            <p className={styles.bodyText}>
              Any optional diagnostics or improvement data sharing is strictly opt-in (OFF by default) and governed by our{" "}
              <Link href="/privacy" className={styles.inlineLink}>
                Privacy Policy
              </Link>
              .
            </p>
          </section>

          <section className={styles.card}>
            <h2 className={styles.sectionTitle}>5. Updates &amp; &ldquo;As-Is&rdquo; Provision</h2>
            <p className={styles.bodyText}>
              Glimpse is provided &ldquo;as is&rdquo; without warranties of any kind. We may update the app and these terms from time to time; the latest effective date will always appear at the top of this page. For questions, visit{" "}
              <a href={`${GITHUB_REPO_URL}/issues`} target="_blank" rel="noopener noreferrer" className={styles.inlineLink}>
                GitHub Issues ↗
              </a>
              .
            </p>
          </section>
        </div>

        <div className={styles.footerNote}>
          <span>© 2026 Glimpse</span>
          <div style={{ display: "flex", gap: "18px" }}>
            <Link href="/privacy">Privacy Policy</Link>
            <Link href="/releases">Releases</Link>
            <Link href="/">Home</Link>
          </div>
        </div>
      </div>
    </main>
  );
}

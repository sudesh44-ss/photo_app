import type { Metadata } from "next";
import Link from "next/link";
import { GITHUB_REPO_URL } from "@/data/releases";
import styles from "@/components/LegalPage.module.css";

export const metadata: Metadata = {
  title: "Privacy Policy — Glimpse",
  description:
    "How Glimpse protects your photos, screenshots, OCR text, and optional diagnostics on Android.",
};

export default function PrivacyPage() {
  return (
    <main className={styles.page}>
      <div className={styles.inner}>
        <Link href="/" className={styles.backLink}>
          ← Back to Glimpse
        </Link>

        <div className={styles.eyebrowRow}>
          <span className={`${styles.badge} ${styles.badgeMint}`}>Local-First</span>
          <span className={styles.badge}>Last updated: December 2026</span>
        </div>

        <h1 className={styles.title}>
          Privacy <em>Policy.</em>
        </h1>
        <p className={styles.lead}>
          Glimpse is designed so your photos, screenshots, OCR text, and face clusters stay inside your Android device by default—with no silent uploads and no advertising trackers.
        </p>

        <div className={styles.cardStack}>
          <section className={styles.card}>
            <h2 className={styles.sectionTitle}>1. Local-First Architecture (Default)</h2>
            <p className={styles.bodyText}>
              All gallery indexing, offline OCR search, Face ML clustering, duplicate detection, and Space Manager analysis run locally on your device. Glimpse stores its index inside a local SQLite database and does not upload your library to external servers in normal operation.
            </p>
          </section>

          <section className={styles.card}>
            <h2 className={styles.sectionTitle}>2. Optional Data &amp; Diagnostics Sharing (Strictly Opt-In)</h2>
            <p className={styles.bodyText}>
              Glimpse includes an optional diagnostics / app-improvement toggle that is <strong>OFF by default</strong>.
            </p>
            <ul className={styles.list}>
              <li>
                When you explicitly turn this toggle <strong>ON</strong>, limited diagnostic data (such as crash logs, bug reports, or selected improvement metrics) may be shared to help improve app stability and features.
              </li>
              <li>
                <strong>Turning the toggle OFF stops any further sending immediately.</strong>
              </li>
              <li>
                Personal Vault media and locked hidden files are always excluded.
              </li>
            </ul>
          </section>

          <section className={styles.card}>
            <h2 className={styles.sectionTitle}>3. App Permissions</h2>
            <ul className={styles.list}>
              <li><strong>Storage / Media:</strong> To display, organize, and safely clean up photos, videos, and screenshots on your device.</li>
              <li><strong>Camera &amp; Microphone (Optional):</strong> Only used if you record private Voice Memos or scan QR codes for P2P sharing.</li>
              <li><strong>Biometrics:</strong> Used locally via Android BiometricPrompt for App Lock and Vault protection.</li>
              <li><strong>Notifications:</strong> Used for scan progress, updates, and the high-priority <code>security_alerts</code> channel when Suspicious Mode detects flagged files.</li>
            </ul>
          </section>

          <section className={styles.card}>
            <h2 className={styles.sectionTitle}>4. Backups &amp; Third-Party Cloud (Optional)</h2>
            <p className={styles.bodyText}>
              Encrypted <code>.glimpsebackup</code> / <code>.glimpsevault</code> archives stay under your direct control. Optional integrations such as Google Photos or Backblaze B2 only run when you explicitly connect and authorize your own account.
            </p>
          </section>

          <section className={styles.card}>
            <h2 className={styles.sectionTitle}>5. Security &amp; Retention</h2>
            <p className={styles.bodyText}>
              Glimpse enforces <code>android:allowBackup=&quot;false&quot;</code>, <code>FLAG_SECURE</code> protection on sensitive screens, and optional App Lock / Vault gates. Local index data is removed automatically when you clear app storage or uninstall Glimpse.
            </p>
          </section>

          <section className={styles.card}>
            <h2 className={styles.sectionTitle}>6. Contact</h2>
            <p className={styles.bodyText}>
              For privacy questions or feedback, visit{" "}
              <a href={`${GITHUB_REPO_URL}/issues`} target="_blank" rel="noopener noreferrer" className={styles.inlineLink}>
                GitHub Issues ↗
              </a>{" "}
              or return to <code>glimpse.sudeshcreation.shop</code>.
            </p>
          </section>
        </div>

        <div className={styles.footerNote}>
          <span>© 2026 Glimpse</span>
          <div style={{ display: "flex", gap: "18px" }}>
            <Link href="/terms">Terms &amp; Conditions</Link>
            <Link href="/releases">Releases</Link>
            <Link href="/">Home</Link>
          </div>
        </div>
      </div>
    </main>
  );
}

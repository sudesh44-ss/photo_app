import { GITHUB_REPO_URL, RELEASE_VERSION } from "@/data/releases";
import { GlimpseLogo } from "./GlimpseLogo";
import styles from "./PrivacyFooter.module.css";

export function PrivacyFooter() {
  return (
    <footer className={styles.footer}>
      <div className="container">
        <div className={`glassCard ${styles.manifestoCard}`}>
          <h2 className={styles.manifestoTitle}>Privacy Manifesto</h2>
          <p className={styles.manifestoPledge}>
            Your personal photos, receipts, faces, and locations never belong to
            an ad network. Glimpse runs ML Kit face clustering, SQLite OCR, and
            vault encryption exclusively on your Android hardware — with open
            Backblaze B2 &amp; Google Takeout portability.
          </p>
          <div className={styles.guaranteePillars}>
            <span className={styles.pillar}>Zero telemetry</span>
            <span className={styles.pillar}>On-device ML</span>
            <span className={styles.pillar}>Open-architecture storage</span>
          </div>
        </div>

        <div className={styles.bottomBar}>
          <div className={styles.brandRow}>
            <GlimpseLogo size={26} />
            <span>Glimpse — AI Media Vault ({RELEASE_VERSION})</span>
          </div>

          <div className={styles.footerLinks}>
            <a href="#features">Features</a>
            <a href="#interactive-demo">Interactive Demo</a>
            <a href="#privacy">Privacy</a>
            <a href="#download">APK Hub</a>
            <a href={GITHUB_REPO_URL} target="_blank" rel="noopener noreferrer">
              GitHub
            </a>
          </div>

          <span>© 2026 Glimpse by Sudesh • MIT License</span>
        </div>
      </div>
    </footer>
  );
}

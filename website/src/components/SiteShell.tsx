"use client";

import { useEffect, useState, type ReactNode } from "react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { GITHUB_REPO_URL } from "@/data/releases";
import { useDeviceDetector } from "@/hooks/useDeviceDetector";
import { useGitHubReleases } from "@/hooks/useGitHubReleases";
import { LanguageProvider, useLanguage } from "@/hooks/useLanguage";
import { ThemeProvider, useTheme } from "@/hooks/useTheme";
import { DownloadHubModal } from "./DownloadHubModal";
import { GlimpseLogo } from "./GlimpseLogo";
import styles from "./ColonyLanding.module.css";

function SiteShellInner({ children }: { children: ReactNode }) {
  const pathname = usePathname() || "/";
  const { theme, toggleTheme, skin, setSkin } = useTheme();
  const { strings } = useLanguage();
  const { latestVersion } = useGitHubReleases();
  const device = useDeviceDetector();
  const [menuOpen, setMenuOpen] = useState(false);
  const [downloadModalOpen, setDownloadModalOpen] = useState(false);
  const [shareModalOpen, setShareModalOpen] = useState(false);

  useEffect(() => {
    setMenuOpen(false);
  }, [pathname]);

  useEffect(() => {
    if (!menuOpen) return;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") setMenuOpen(false);
    };
    window.addEventListener("keydown", onKeyDown);
    return () => {
      document.body.style.overflow = prevOverflow;
      window.removeEventListener("keydown", onKeyDown);
    };
  }, [menuOpen]);

  return (
    <div style={{ minHeight: "100dvh", display: "flex", flexDirection: "column" }}>
      <header className={styles.header}>
        <div className={styles.headerInner}>
          <Link href="/" className={styles.brand}>
            <GlimpseLogo size={28} />
            <span>Glimpse</span>
          </Link>

          <div className={styles.headerActions}>
            <button
              type="button"
              className={styles.ctaMini}
              onClick={() => setDownloadModalOpen(true)}
            >
              <span className={styles.ctaLong}>Download APK</span>
              <span className={styles.ctaShort}>APK</span>
            </button>
            <button
              type="button"
              className={styles.iconBtn}
              onClick={toggleTheme}
              aria-label={
                theme === "dark"
                  ? "Switch to Light mode"
                  : "Switch to Dark mode"
              }
            >
              {theme === "dark" ? (
                <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" aria-hidden="true">
                  <circle cx="12" cy="12" r="4" />
                  <path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41" />
                </svg>
              ) : (
                <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" aria-hidden="true">
                  <path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z" />
                </svg>
              )}
            </button>
            <button
              type="button"
              className={`${styles.iconBtn} ${styles.menuBtn}`}
              onClick={() => setMenuOpen(true)}
              aria-label="Open menu"
            >
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                <path d="M4 7h16M4 12h16M4 17h16" />
              </svg>
            </button>
          </div>
        </div>
      </header>

      <div
        className={`${styles.drawerBackdrop} ${menuOpen ? styles.drawerBackdropOpen : ""}`}
        onClick={() => setMenuOpen(false)}
        aria-hidden={!menuOpen}
      />
      <aside
        className={`${styles.drawerPanel} ${menuOpen ? styles.drawerPanelOpen : ""}`}
        role="dialog"
        aria-modal={menuOpen}
        aria-hidden={!menuOpen}
        aria-label="Navigation menu"
      >
        <div>
          <div className={styles.drawerHeader}>
            <span className={styles.brand}>
              <GlimpseLogo size={28} />
              <span>Glimpse</span>
            </span>
            <button
              type="button"
              className={styles.iconBtn}
              onClick={() => setMenuOpen(false)}
              aria-label="Close menu"
            >
              ✕
            </button>
          </div>
          <nav className={styles.drawerLinks} aria-label="Drawer navigation">
            <Link href="/#how-it-works" className={styles.drawerLink} onClick={() => setMenuOpen(false)}>
              {strings.navHowItWorks}
            </Link>
            <Link
              href="/features"
              className={`${styles.drawerLink} ${pathname.startsWith("/features") ? styles.drawerLinkActive : ""}`}
              onClick={() => setMenuOpen(false)}
            >
              {strings.navFeatures}
            </Link>
            <Link href="/#privacy" className={styles.drawerLink} onClick={() => setMenuOpen(false)}>
              {strings.navPrivacy}
            </Link>
            <Link href="/#download" className={styles.drawerLink} onClick={() => setMenuOpen(false)}>
              {strings.navDownload}
            </Link>
            <Link
              href="/releases"
              className={`${styles.drawerLink} ${pathname.startsWith("/releases") ? styles.drawerLinkActive : ""}`}
              onClick={() => setMenuOpen(false)}
            >
              {strings.navReleases}
            </Link>
            <Link
              href="/extensions"
              className={`${styles.drawerLink} ${pathname.startsWith("/extensions") ? styles.drawerLinkActive : ""}`}
              onClick={() => setMenuOpen(false)}
            >
              {strings.navExtensions}
            </Link>
            <Link
              href="/settings"
              className={`${styles.drawerLink} ${pathname.startsWith("/settings") ? styles.drawerLinkActive : ""}`}
              onClick={() => setMenuOpen(false)}
            >
              {strings.navSettings}
            </Link>
          </nav>
        </div>
        <div className={styles.drawerFooter}>
          <div
            style={{
              display: "grid",
              gridTemplateColumns: "1fr 1fr",
              gap: "6px",
              padding: "4px",
              borderRadius: "999px",
              border: "1px solid var(--hairline)",
              background: "var(--bg-elevated)",
            }}
          >
            <button
              type="button"
              onClick={() => setSkin("editorial")}
              style={{
                border: 0,
                borderRadius: "999px",
                padding: "9px 10px",
                fontSize: "0.76rem",
                fontWeight: 600,
                cursor: "pointer",
                background: skin === "editorial" ? "var(--text-primary)" : "transparent",
                color: skin === "editorial" ? "var(--bg-canvas)" : "var(--text-secondary)",
                whiteSpace: "nowrap",
              }}
            >
              Editorial Style
            </button>
            <button
              type="button"
              onClick={() => setSkin("app")}
              style={{
                border: 0,
                borderRadius: "999px",
                padding: "9px 10px",
                fontSize: "0.76rem",
                fontWeight: 600,
                cursor: "pointer",
                background: skin === "app" ? "var(--text-primary)" : "transparent",
                color: skin === "app" ? "var(--bg-canvas)" : "var(--text-secondary)",
                whiteSpace: "nowrap",
              }}
            >
              App Liquid Glass
            </button>
          </div>
          <button
            type="button"
            className={styles.btnPrimary}
            style={{ justifyContent: "center", width: "100%" }}
            onClick={() => {
              setMenuOpen(false);
              setDownloadModalOpen(true);
            }}
          >
            {strings.downloadApk} ({latestVersion})
          </button>
        </div>
      </aside>

      <div style={{ flex: 1 }}>{children}</div>

      <footer className={styles.footer} style={{ borderTop: "1px solid var(--hairline)", position: "relative", zIndex: 1 }}>
        <div className={styles.footerInner}>
          <span>© 2026 Glimpse — Local-First Android AI Media Vault</span>
          <div className={styles.footerLinks}>
            <Link href="/privacy">Privacy</Link>
            <Link href="/terms">Terms</Link>
            <Link href="/license">License</Link>
            <Link href="/releases">Releases</Link>
            <Link href="/connect">Connect</Link>
            <a href={GITHUB_REPO_URL} target="_blank" rel="noopener noreferrer">GitHub</a>
            <button
              type="button"
              className={styles.footerLinkBtn}
              onClick={() => setShareModalOpen(true)}
            >
              Test Share Link
            </button>
          </div>
        </div>
      </footer>

      <DownloadHubModal
        open={downloadModalOpen}
        onClose={() => setDownloadModalOpen(false)}
        device={device}
      />

      {shareModalOpen && (
        <div className={styles.modalBackdrop} onClick={() => setShareModalOpen(false)}>
          <div className={styles.modalCard} onClick={(e) => e.stopPropagation()}>
            <span className={styles.eyebrow}>Ephemeral Moment Link</span>
            <h3 className={styles.serifHeading} style={{ fontSize: "1.9rem", marginBottom: "10px" }}>
              Test Share Link
            </h3>
            <p style={{ fontSize: "0.9rem", color: "var(--text-secondary)", marginBottom: "18px" }}>
              In Glimpse, share links use direct peer-to-peer handshakes or local QR sessions with automatic expiry—never permanent cloud storage.
            </p>
            <code
              style={{
                display: "block",
                padding: "12px 14px",
                borderRadius: "12px",
                background: "var(--code-bg)",
                fontFamily: "var(--font-mono), monospace",
                fontSize: "0.8rem",
                marginBottom: "18px",
                wordBreak: "break-all",
              }}
            >
              glimpse://nearby?id=demo-session&amp;ttl=300
            </code>
            <div style={{ display: "flex", justifyContent: "flex-end", gap: "10px" }}>
              <button
                type="button"
                className={styles.btnGhost}
                style={{ padding: "9px 18px", fontSize: "0.82rem" }}
                onClick={() => setShareModalOpen(false)}
              >
                Close
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

export function SiteShell({ children }: { children: ReactNode }) {
  return (
    <ThemeProvider>
      <LanguageProvider>
        <SiteShellInner>{children}</SiteShellInner>
      </LanguageProvider>
    </ThemeProvider>
  );
}

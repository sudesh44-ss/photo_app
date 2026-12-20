"use client";

import { useState } from "react";
import { useTheme } from "@/hooks/useTheme";
import { GlimpseLogo } from "./GlimpseLogo";
import styles from "./Navbar.module.css";

interface NavbarProps {
  onOpenDownloadHub: () => void;
}

const NAV_ITEMS = [
  { href: "#features", label: "Features" },
  { href: "#privacy", label: "Privacy & Cloud" },
  { href: "#interactive-demo", label: "Interactive Demo" },
  { href: "#download", label: "Download" },
] as const;

export function Navbar({ onOpenDownloadHub }: NavbarProps) {
  const { theme, toggleTheme } = useTheme();
  const [menuOpen, setMenuOpen] = useState(false);

  return (
    <header className={styles.headerWrap}>
      <nav className={styles.navbar} aria-label="Primary navigation">
        <a href="#top" className={styles.brand}>
          <GlimpseLogo size={34} />
          <span className={styles.brandText}>
            <span className={styles.brandName}>Glimpse</span>
            <span className={styles.brandTag}>AI Media Vault</span>
          </span>
        </a>

        <div className={styles.navLinks}>
          {NAV_ITEMS.map((item) => (
            <a key={item.href} href={item.href} className={styles.navLink}>
              {item.label}
            </a>
          ))}
        </div>

        <div className={styles.actions}>
          <button
            type="button"
            className={styles.themeToggle}
            onClick={toggleTheme}
            aria-label={
              theme === "dark"
                ? "Switch preview to Frosted Light mode"
                : "Switch preview to AMOLED Dark mode"
            }
          >
            {theme === "dark" ? (
              <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                <circle cx="12" cy="12" r="4" />
                <path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41" />
              </svg>
            ) : (
              <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                <path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z" />
              </svg>
            )}
            <span className={styles.themeLabel}>
              {theme === "dark" ? "AMOLED Dark" : "Frosted Light"}
            </span>
          </button>

          <button
            type="button"
            className={styles.downloadCta}
            onClick={onOpenDownloadHub}
          >
            <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.3" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <path d="M12 3v12m0 0-4-4m4 4 4-4" />
              <path d="M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2" />
            </svg>
            <span>Download APK</span>
          </button>

          <button
            type="button"
            className={styles.menuBtn}
            onClick={() => setMenuOpen((prev) => !prev)}
            aria-expanded={menuOpen}
            aria-label="Toggle navigation menu"
          >
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
              {menuOpen ? (
                <path d="M18 6 6 18M6 6l12 12" />
              ) : (
                <path d="M4 7h16M4 12h16M4 17h16" />
              )}
            </svg>
          </button>
        </div>
      </nav>

      {menuOpen && (
        <div className={styles.mobileDrawer}>
          {NAV_ITEMS.map((item) => (
            <a
              key={item.href}
              href={item.href}
              className={styles.mobileLink}
              onClick={() => setMenuOpen(false)}
            >
              {item.label}
            </a>
          ))}
        </div>
      )}
    </header>
  );
}

"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import styles from "./LegalPage.module.css";

interface LinkItem {
  title: string;
  subtitle: string;
  href: string;
  badge: string;
  iconSrc?: string;
  qrSrc?: string;
  qrHandle?: string;
  comingSoon?: boolean;
}

const CONNECT_LINKS: readonly LinkItem[] = [
  {
    title: "GitHub Repository",
    subtitle: "github.com/sudesh44-ss/photo_app • Source & releases",
    href: "https://github.com/sudesh44-ss/photo_app",
    badge: "GH",
    iconSrc: "/Icons/github.png",
  },
  {
    title: "Portfolio Website",
    subtitle: "sudeshcreation.shop",
    href: "https://sudeshcreation.shop/",
    badge: "PF",
    iconSrc: "/Icons/website.png",
  },
  {
    title: "GitHub Profile",
    subtitle: "github.com/sudesh44-ss",
    href: "https://github.com/sudesh44-ss",
    badge: "GH",
    iconSrc: "/Icons/github.png",
  },
];

const SOCIAL_LINKS: readonly LinkItem[] = [
  {
    title: "Instagram",
    subtitle: "@sudesh_surywanshi_ • Tap icon for QR",
    href: "https://www.instagram.com/sudesh_surywanshi_",
    badge: "IG",
    iconSrc: "/Icons/icons8-insta-100.png",
    qrSrc: "/qr/instagram.png",
    qrHandle: "@sudesh_surywanshi_",
  },
  {
    title: "X (Twitter)",
    subtitle: "@sudeshsurywansh • News & announcements",
    href: "https://x.com/sudeshsurywansh",
    badge: "X",
    iconSrc: "/Icons/icons8-x-100.png",
  },
  {
    title: "YouTube",
    subtitle: "@sudeshsurywanshi • Tutorials & walkthroughs",
    href: "https://www.youtube.com/@sudeshsurywanshi",
    badge: "YT",
    iconSrc: "/Icons/icons8-youtube-100.png",
  },
  {
    title: "YouTube (Sudesh Creation)",
    subtitle: "@sudeshcreation • Product updates & showcases",
    href: "https://youtube.com/@sudeshcreation",
    badge: "SC",
    iconSrc: "/Icons/icons8-youtube-100.png",
  },
  {
    title: "LinkedIn",
    subtitle: "in/sudeshsurywanshi • Professional network",
    href: "https://www.linkedin.com/in/sudeshsurywanshi/",
    badge: "IN",
    iconSrc: "/Icons/icons8-linkedin-100.png",
  },
  {
    title: "Pinterest",
    subtitle: "@officialsudeshsurywanshi • Visual inspiration",
    href: "https://in.pinterest.com/officialsudeshsurywanshi/",
    badge: "PT",
    iconSrc: "/Icons/icons8-pinterest-100.png",
  },
];

const COMMUNITY_LINKS: readonly LinkItem[] = [
  {
    title: "Telegram Community",
    subtitle: "@sudeshsurywanshi • Tap icon for QR",
    href: "https://t.me/sudeshsurywanshi",
    badge: "TG",
    iconSrc: "/Icons/icons8-telegram-app-100.png",
    qrSrc: "/qr/telegram.jpg",
    qrHandle: "@sudeshsurywanshi",
  },
  {
    title: "Discord Server",
    subtitle: "Join discussion channels & support",
    href: "https://discord.com/users/887549328057593857",
    badge: "DC",
    iconSrc: "/Icons/icons8-discord-100.png",
  },
];

const EMAIL = "cybersudesh@gmail.com";

export function ConnectContent() {
  const [copied, setCopied] = useState(false);
  const [qrModal, setQrModal] = useState<LinkItem | null>(null);

  useEffect(() => {
    if (!qrModal) return;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") setQrModal(null);
    };
    window.addEventListener("keydown", onKeyDown);
    return () => {
      document.body.style.overflow = prevOverflow;
      window.removeEventListener("keydown", onKeyDown);
    };
  }, [qrModal]);

  const handleCopyEmail = async () => {
    try {
      await navigator.clipboard.writeText(EMAIL);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 2000);
    } catch {
      // Ignore clipboard failures
    }
  };

  const renderBadgeVisual = (item: LinkItem) => {
    const isWebsite = item.iconSrc?.endsWith("website.png");
    return item.iconSrc ? (
      // eslint-disable-next-line @next/next/no-img-element
      <img
        src={item.iconSrc}
        alt=""
        style={{
          width: isWebsite ? "45px" : "22px",
          height: isWebsite ? "45px" : "22px",
          objectFit: "contain",
          display: "block",
          flexShrink: 0,
        }}
      />
    ) : (
      item.badge
    );
  };

  const renderRow = (item: LinkItem) => {
    const content = (
      <>
        <div style={{ display: "flex", alignItems: "center", gap: "12px", minWidth: 0 }}>
          {item.qrSrc ? (
            <button
              type="button"
              title="View QR Code"
              aria-label={`Show ${item.title} QR code`}
              onClick={(e) => {
                e.preventDefault();
                e.stopPropagation();
                setQrModal(item);
              }}
              style={{
                width: "40px",
                height: "40px",
                borderRadius: "999px",
                display: "inline-flex",
                alignItems: "center",
                justifyContent: "center",
                fontSize: "0.72rem",
                fontWeight: 700,
                fontFamily: "var(--font-mono), monospace",
                background: "#ffffff",
                border: "1.5px solid var(--accent-clay)",
                color: "var(--accent-clay)",
                flexShrink: 0,
                cursor: "pointer",
              }}
            >
              {renderBadgeVisual(item)}
            </button>
          ) : (
            <span
              style={{
                width: "40px",
                height: "40px",
                borderRadius: "999px",
                display: "inline-flex",
                alignItems: "center",
                justifyContent: "center",
                fontSize: "0.72rem",
                fontWeight: 700,
                fontFamily: "var(--font-mono), monospace",
                background: item.iconSrc ? "#ffffff" : "var(--pill-bg)",
                border: "1px solid var(--hairline)",
                color: "var(--accent-clay)",
                flexShrink: 0,
                overflow: "hidden",
              }}
            >
              {renderBadgeVisual(item)}
            </span>
          )}
          <div style={{ minWidth: 0 }}>
            <div style={{ fontWeight: 600, fontSize: "0.94rem" }}>{item.title}</div>
            <div
              style={{
                fontSize: "0.8rem",
                color: "var(--text-secondary)",
                overflow: "hidden",
                textOverflow: "ellipsis",
                whiteSpace: "nowrap",
              }}
            >
              {item.subtitle}
            </div>
          </div>
        </div>
        {item.comingSoon ? (
          <span
            style={{
              fontFamily: "var(--font-mono), monospace",
              fontSize: "0.66rem",
              fontWeight: 600,
              padding: "3px 9px",
              borderRadius: "999px",
              border: "1px solid var(--hairline)",
              color: "var(--text-muted)",
              flexShrink: 0,
            }}
          >
            Soon
          </span>
        ) : (
          <span aria-hidden="true" style={{ color: "var(--text-muted)", flexShrink: 0 }}>
            ↗
          </span>
        )}
      </>
    );

    const rowStyle = {
      display: "flex",
      alignItems: "center",
      justifyContent: "space-between",
      gap: "14px",
      padding: "14px 18px",
      borderRadius: "16px",
      border: "1px solid var(--hairline)",
      background: "var(--bg-elevated)",
      color: "var(--text-primary)",
      textDecoration: "none",
      opacity: item.comingSoon ? 0.78 : 1,
    } as const;

    if (item.comingSoon) {
      return (
        <div key={item.title} style={rowStyle} aria-disabled="true">
          {content}
        </div>
      );
    }

    return (
      <a
        key={item.title}
        href={item.href}
        target="_blank"
        rel="noopener noreferrer"
        style={rowStyle}
      >
        {content}
      </a>
    );
  };

  return (
    <main className={styles.page}>
      <div className={styles.inner}>
        <Link href="/" className={styles.backLink}>
          ← Back to Glimpse
        </Link>

        <div className={styles.eyebrowRow}>
          <span className={`${styles.badge} ${styles.badgeMint}`}>Direct Support</span>
          <span className={styles.badge}>Official Channels</span>
        </div>

        <h1 className={styles.title}>
          Connect &amp; <em>Community.</em>
        </h1>
        <p className={styles.lead}>
          Official links, social channels, and direct support for Glimpse. Tap the Instagram or Telegram icon for an instant QR code.
        </p>

        <div className={styles.cardStack}>
          <section>
            <h2 className={styles.sectionTitle} style={{ fontSize: "1.35rem", marginBottom: "10px" }}>
              Connect &amp; Website
            </h2>
            <div style={{ display: "flex", flexDirection: "column", gap: "10px" }}>
              {CONNECT_LINKS.map(renderRow)}

              <div
                style={{
                  display: "flex",
                  flexWrap: "wrap",
                  alignItems: "center",
                  justifyContent: "space-between",
                  gap: "12px",
                  padding: "14px 18px",
                  borderRadius: "16px",
                  border: "1px solid var(--hairline)",
                  background: "var(--bg-elevated)",
                }}
              >
                <a
                  href={`mailto:${EMAIL}`}
                  style={{
                    display: "flex",
                    alignItems: "center",
                    gap: "12px",
                    textDecoration: "none",
                    color: "var(--text-primary)",
                    minWidth: 0,
                  }}
                >
                  <span
                    style={{
                      width: "40px",
                      height: "40px",
                      borderRadius: "999px",
                      display: "inline-flex",
                      alignItems: "center",
                      justifyContent: "center",
                      background: "#ffffff",
                      border: "1px solid var(--hairline)",
                      flexShrink: 0,
                    }}
                  >
                    {/* eslint-disable-next-line @next/next/no-img-element */}
                    <img
                      src="/Icons/gmail.png"
                      alt=""
                      style={{ width: "22px", height: "22px", objectFit: "contain", display: "block" }}
                    />
                  </span>
                  <div style={{ minWidth: 0 }}>
                    <div style={{ fontWeight: 600, fontSize: "0.94rem" }}>Email</div>
                    <div style={{ fontSize: "0.8rem", color: "var(--text-secondary)" }}>
                      {EMAIL} • Support, feedback &amp; inquiries
                    </div>
                  </div>
                </a>
                <button
                  type="button"
                  onClick={handleCopyEmail}
                  style={{
                    border: "1px solid var(--hairline-strong)",
                    background: "var(--pill-bg)",
                    color: "var(--text-primary)",
                    borderRadius: "999px",
                    padding: "6px 14px",
                    fontSize: "0.76rem",
                    fontWeight: 600,
                    cursor: "pointer",
                  }}
                >
                  {copied ? "✓ Copied" : "Copy"}
                </button>
              </div>
            </div>
          </section>

          <section style={{ marginTop: "8px" }}>
            <h2 className={styles.sectionTitle} style={{ fontSize: "1.35rem", marginBottom: "10px" }}>
              Social Media
            </h2>
            <div style={{ display: "flex", flexDirection: "column", gap: "10px" }}>
              {SOCIAL_LINKS.map(renderRow)}
            </div>
          </section>

          <section style={{ marginTop: "8px" }}>
            <h2 className={styles.sectionTitle} style={{ fontSize: "1.35rem", marginBottom: "10px" }}>
              Community
            </h2>
            <div style={{ display: "flex", flexDirection: "column", gap: "10px" }}>
              {COMMUNITY_LINKS.map(renderRow)}
            </div>
          </section>
        </div>
      </div>

      {qrModal && qrModal.qrSrc && (
        <div
          onClick={() => setQrModal(null)}
          role="dialog"
          aria-modal="true"
          aria-label={`${qrModal.title} QR code`}
          style={{
            position: "fixed",
            inset: 0,
            zIndex: 90,
            background: "var(--modal-backdrop)",
            backdropFilter: "blur(10px)",
            display: "flex",
            alignItems: "center",
            justifyContent: "center",
            padding: "20px",
          }}
        >
          <div
            onClick={(e) => e.stopPropagation()}
            style={{
              width: "100%",
              maxWidth: "360px",
              borderRadius: "24px",
              border: "1px solid var(--hairline-strong)",
              background: "var(--modal-surface)",
              padding: "22px",
              textAlign: "center",
              boxShadow: "var(--glass-shadow)",
            }}
          >
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: "8px" }}>
              <span style={{ fontWeight: 700, fontSize: "1.05rem", color: "var(--text-primary)" }}>
                {qrModal.title}
              </span>
              <button
                type="button"
                aria-label="Close QR modal"
                onClick={() => setQrModal(null)}
                style={{
                  width: "32px",
                  height: "32px",
                  borderRadius: "999px",
                  border: "1px solid var(--hairline)",
                  background: "var(--pill-bg)",
                  color: "var(--text-primary)",
                  cursor: "pointer",
                }}
              >
                ✕
              </button>
            </div>
            <p style={{ fontSize: "0.82rem", color: "var(--text-secondary)", marginBottom: "14px" }}>
              {qrModal.qrHandle}
            </p>
            <div
              style={{
                background: "#ffffff",
                padding: "16px",
                borderRadius: "24px",
                display: "flex",
                justifyContent: "center",
              }}
            >
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img
                src={qrModal.qrSrc}
                alt={`${qrModal.title} QR code`}
                style={{
                  width: "100%",
                  maxWidth: "240px",
                  height: "auto",
                  borderRadius: "16px",
                  display: "block",
                }}
              />
            </div>
            <p style={{ fontSize: "0.78rem", color: "var(--text-muted)", marginTop: "12px" }}>
              Scan to follow / join
            </p>
          </div>
        </div>
      )}
    </main>
  );
}

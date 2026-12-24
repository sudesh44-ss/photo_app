"use client";

import { useEffect, useState } from "react";
import QRCode from "qrcode";
import {
  DEFAULT_SHARE_TTL_SECONDS,
  createShareLink,
  type EphemeralShareLink,
} from "@/lib/shareLink";
import styles from "./ColonyLanding.module.css";

interface TestShareLinkModalProps {
  open: boolean;
  onClose: () => void;
}

function formatCountdown(seconds: number): string {
  const s = Math.max(0, seconds);
  const mins = Math.floor(s / 60);
  const rem = s % 60;
  return `${mins}:${rem.toString().padStart(2, "0")}`;
}

export function TestShareLinkModal({ open, onClose }: TestShareLinkModalProps) {
  const [shareLink, setShareLink] = useState<EphemeralShareLink | null>(null);
  const [remainingSec, setRemainingSec] = useState(DEFAULT_SHARE_TTL_SECONDS);
  const [copied, setCopied] = useState(false);
  const [qrDataUrl, setQrDataUrl] = useState<string>("");

  useEffect(() => {
    if (!open) return;
    const fresh = createShareLink(DEFAULT_SHARE_TTL_SECONDS);
    setShareLink(fresh);
    setRemainingSec(DEFAULT_SHARE_TTL_SECONDS);
    setCopied(false);

    const timer = window.setInterval(() => {
      setRemainingSec(Math.max(0, Math.floor(fresh.expiresAtEpochSec - Date.now() / 1000)));
    }, 1000);

    return () => window.clearInterval(timer);
  }, [open]);

  const shareUrl = shareLink?.url ?? "";

  useEffect(() => {
    if (!open || !shareUrl) return;
    let cancelled = false;
    QRCode.toDataURL(shareUrl, {
      width: 176,
      margin: 1,
      color: { dark: "#111318", light: "#FFFFFF" },
    })
      .then((url) => {
        if (!cancelled) setQrDataUrl(url);
      })
      .catch(() => {
        if (!cancelled) setQrDataUrl("");
      });
    return () => {
      cancelled = true;
    };
  }, [open, shareUrl]);

  if (!open || !shareLink) return null;

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(shareUrl);
    } catch {
      const textarea = document.createElement("textarea");
      textarea.value = shareUrl;
      textarea.style.position = "fixed";
      textarea.style.opacity = "0";
      document.body.appendChild(textarea);
      textarea.select();
      document.execCommand("copy");
      document.body.removeChild(textarea);
    }
    setCopied(true);
    window.setTimeout(() => setCopied(false), 2000);
  };

  return (
    <div className={styles.modalBackdrop} onClick={onClose}>
      <div className={styles.modalCard} onClick={(e) => e.stopPropagation()}>
        <div
          style={{
            display: "flex",
            alignItems: "center",
            justifyContent: "space-between",
            gap: "8px",
            marginBottom: "6px",
          }}
        >
          <span className={styles.eyebrow}>Ephemeral App Link</span>
          <span
            style={{
              fontFamily: "var(--font-mono), monospace",
              fontSize: "0.74rem",
              fontWeight: 600,
              padding: "3px 10px",
              borderRadius: "999px",
              background: "var(--pill-bg)",
              border: "1px solid var(--hairline)",
              color: remainingSec <= 30 ? "#ef4444" : "var(--text-secondary)",
            }}
          >
            Expires in {formatCountdown(remainingSec)}
          </span>
        </div>

        <h3 className={styles.serifHeading} style={{ fontSize: "1.9rem", marginBottom: "8px" }}>
          Test Share Link
        </h3>
        <p style={{ fontSize: "0.9rem", color: "var(--text-secondary)", marginBottom: "14px" }}>
          Every link uses a unique 128-bit session ID and a 256-bit secret key kept strictly in the URL fragment (#k=) so only the recipient can open it.
        </p>

        {qrDataUrl && (
          <div style={{ display: "flex", justifyContent: "center", marginBottom: "14px" }}>
            <div
              style={{
                padding: "10px",
                borderRadius: "14px",
                background: "#FFFFFF",
                border: "1px solid var(--hairline)",
                display: "inline-flex",
              }}
            >
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img
                src={qrDataUrl}
                alt={`QR code for ${shareUrl}`}
                width={156}
                height={156}
                style={{ display: "block", borderRadius: "6px" }}
              />
            </div>
          </div>
        )}

        <code
          style={{
            display: "block",
            padding: "12px 14px",
            borderRadius: "12px",
            background: "var(--code-bg)",
            border: "1px solid var(--hairline)",
            fontFamily: "var(--font-mono), monospace",
            fontSize: "0.74rem",
            marginBottom: "14px",
            wordBreak: "break-all",
          }}
        >
          {shareUrl}
        </code>

        <p style={{ fontSize: "0.76rem", color: "var(--text-secondary)", marginBottom: "16px" }}>
          Opens directly in Glimpse on Android, or falls back to the download page if not installed.
        </p>

        <div
          style={{
            display: "flex",
            flexWrap: "wrap",
            justifyContent: "flex-end",
            gap: "8px",
          }}
        >
          <button
            type="button"
            className={styles.btnGhost}
            style={{ padding: "9px 16px", fontSize: "0.82rem" }}
            onClick={handleCopy}
          >
            {copied ? "Copied ✓" : "Copy Link"}
          </button>
          <a
            href={shareUrl}
            style={{
              display: "inline-flex",
              alignItems: "center",
              justifyContent: "center",
              padding: "9px 18px",
              borderRadius: "999px",
              background: "var(--text-primary)",
              color: "var(--bg-canvas)",
              fontSize: "0.82rem",
              fontWeight: 600,
              textDecoration: "none",
            }}
          >
            Open in Glimpse
          </a>
          <button
            type="button"
            className={styles.btnGhost}
            style={{ padding: "9px 16px", fontSize: "0.82rem" }}
            onClick={onClose}
          >
            Close
          </button>
        </div>
      </div>
    </div>
  );
}

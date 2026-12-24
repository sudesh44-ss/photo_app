"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { parseCurrentWindowShareLink, type ParsedShareLinkState } from "@/lib/shareLink";
import styles from "./LegalPage.module.css";

function formatCountdown(seconds: number): string {
  const s = Math.max(0, seconds);
  const mins = Math.floor(s / 60);
  const rem = s % 60;
  return `${mins}:${rem.toString().padStart(2, "0")}`;
}

export function ShareFallbackContent() {
  const [linkState, setLinkState] = useState<ParsedShareLinkState>({
    status: "invalid",
    reason: "Checking private share link...",
  });
  const [remainingSec, setRemainingSec] = useState(0);

  useEffect(() => {
    const parsed = parseCurrentWindowShareLink();
    setLinkState(parsed);
    if (parsed.status === "valid") {
      setRemainingSec(parsed.remainingSeconds);
    }
  }, []);

  useEffect(() => {
    if (linkState.status !== "valid") return;
    const timer = window.setInterval(() => {
      const next = Math.floor(linkState.expiresAtEpochSec - Date.now() / 1000);
      if (next <= 0) {
        setRemainingSec(0);
        setLinkState({ status: "expired", sessionId: linkState.sessionId });
      } else {
        setRemainingSec(next);
      }
    }, 1000);
    return () => window.clearInterval(timer);
  }, [linkState]);

  const isValid = linkState.status === "valid";

  return (
    <main className={styles.page}>
      <div className={styles.inner}>
        <Link href="/" className={styles.backLink}>
          ← Back to Glimpse
        </Link>

        <div className={styles.eyebrowRow}>
          <span className={styles.badge}>Private Ephemeral Share</span>
          <span className={`${styles.badge} ${isValid ? styles.badgeMint : ""}`}>
            {isValid ? `Active • ${formatCountdown(remainingSec)}` : linkState.status === "expired" ? "Expired" : "Incomplete Link"}
          </span>
        </div>

        <h1 className={styles.title}>
          {isValid ? (
            <>
              Open this private share link in <em>Glimpse</em>
            </>
          ) : (
            <>
              This private link has <em>expired</em> or is incomplete
            </>
          )}
        </h1>

        <p className={styles.lead}>
          {isValid
            ? "Your secret session key stays inside your browser URL fragment (#k=) and is never sent to our servers. Open this link in Glimpse to unlock the temporary transfer."
            : "Private Glimpse share links expire automatically and require the full #k= secret key fragment from the sender."}
        </p>

        <div className={styles.cardStack}>
          <section className={styles.card}>
            {isValid ? (
              <>
                <p className={styles.bodyText} style={{ marginBottom: "18px" }}>
                  Session ID:{" "}
                  <strong style={{ fontFamily: "var(--font-mono), monospace", fontSize: "0.86rem" }}>
                    {linkState.sessionId.slice(0, 12)}…
                  </strong>{" "}
                  • Expires in <strong>{formatCountdown(remainingSec)}</strong>
                </p>
                <div style={{ display: "flex", flexWrap: "wrap", gap: "12px" }}>
                  <a
                    href={linkState.deepLinkUrl}
                    style={{
                      display: "inline-flex",
                      alignItems: "center",
                      justifyContent: "center",
                      padding: "11px 22px",
                      borderRadius: "999px",
                      background: "var(--text-primary)",
                      color: "var(--bg-canvas)",
                      fontSize: "0.9rem",
                      fontWeight: 600,
                      textDecoration: "none",
                    }}
                  >
                    Open in Glimpse
                  </a>
                  <Link
                    href="/#download"
                    style={{
                      display: "inline-flex",
                      alignItems: "center",
                      justifyContent: "center",
                      padding: "11px 22px",
                      borderRadius: "999px",
                      border: "1px solid var(--hairline)",
                      background: "var(--pill-bg)",
                      color: "var(--text-primary)",
                      fontSize: "0.9rem",
                      fontWeight: 600,
                      textDecoration: "none",
                    }}
                  >
                    Download Glimpse APK
                  </Link>
                </div>
              </>
            ) : (
              <div style={{ display: "flex", flexWrap: "wrap", alignItems: "center", justifyContent: "space-between", gap: "14px" }}>
                <p className={styles.bodyText} style={{ margin: 0 }}>
                  {linkState.status === "expired"
                    ? "Ask the sender to generate a fresh ephemeral link from Glimpse."
                    : linkState.reason}
                </p>
                <Link
                  href="/#download"
                  style={{
                    display: "inline-flex",
                    alignItems: "center",
                    justifyContent: "center",
                    padding: "11px 22px",
                    borderRadius: "999px",
                    background: "var(--text-primary)",
                    color: "var(--bg-canvas)",
                    fontSize: "0.9rem",
                    fontWeight: 600,
                    textDecoration: "none",
                  }}
                >
                  Download Glimpse APK
                </Link>
              </div>
            )}
          </section>
        </div>
      </div>
    </main>
  );
}

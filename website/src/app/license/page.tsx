import type { Metadata } from "next";
import Link from "next/link";
import { GITHUB_REPO_URL } from "@/data/releases";
import styles from "@/components/LegalPage.module.css";

export const metadata: Metadata = {
  title: "License — Glimpse",
  description:
    "MIT License for Glimpse — Copyright (c) 2026 Sudesh.",
};

export default function LicensePage() {
  return (
    <main className={styles.page}>
      <div className={styles.inner}>
        <Link href="/" className={styles.backLink}>
          ← Back to Glimpse
        </Link>

        <div className={styles.eyebrowRow}>
          <span className={`${styles.badge} ${styles.badgeMint}`}>Open Source</span>
          <span className={styles.badge}>MIT License</span>
        </div>

        <h1 className={styles.title}>
          MIT <em>License.</em>
        </h1>
        <p className={styles.lead}>
          Glimpse is licensed under the MIT License. Below is the exact license text from the repository.
        </p>

        <div className={styles.cardStack}>
          <section className={styles.card}>
            <pre
              style={{
                whiteSpace: "pre-wrap",
                wordBreak: "break-word",
                fontFamily: "var(--font-mono), monospace",
                fontSize: "0.84rem",
                lineHeight: 1.75,
                color: "var(--text-secondary)",
                margin: 0,
              }}
            >{`MIT License

Copyright (c) 2026 Sudesh

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.`}</pre>
          </section>

          <section className={styles.card}>
            <h2 className={styles.sectionTitle}>Source &amp; Attribution</h2>
            <p className={styles.bodyText}>
              You can inspect the repository and original <code>LICENSE</code> file on{" "}
              <a
                href={`${GITHUB_REPO_URL}/blob/main/LICENSE`}
                target="_blank"
                rel="noopener noreferrer"
                className={styles.inlineLink}
              >
                GitHub ↗
              </a>
              .
            </p>
          </section>
        </div>
      </div>
    </main>
  );
}

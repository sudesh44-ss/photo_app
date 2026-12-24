"use client";

import Link from "next/link";
import { useMemo, useState } from "react";
import ReactMarkdown from "react-markdown";
import remarkGfm from "remark-gfm";
import rehypeRaw from "rehype-raw";
import { GITHUB_REPO_URL } from "@/data/releases";
import type { ReleaseCategory } from "@/data/releasesArchive";
import { useGitHubReleases } from "@/hooks/useGitHubReleases";
import {
  ReleaseImageCarousel,
  type CarouselImage,
} from "./ReleaseImageCarousel";
import styles from "./ReleasesArchive.module.css";

function extractImagesAndStrip(markdown: string): {
  images: CarouselImage[];
  cleanedMarkdown: string;
} {
  const images: CarouselImage[] = [];
  const seen = new Set<string>();
  const addImg = (src: string, alt: string) => {
    const trimmed = src.trim();
    if (!trimmed || seen.has(trimmed)) return;
    seen.add(trimmed);
    images.push({ src: trimmed, alt: alt.trim() });
  };

  let cleaned = markdown.replace(/!\[([^\]]*)\]\(([^)\s]+)(?:\s+"[^"]*")?\)/g, (_, alt, url) => {
    addImg(url, alt);
    return "";
  });
  cleaned = cleaned.replace(/<img\s+[^>]*src=["']([^"']+)["'][^>]*>/gi, (tag, url) => {
    const altMatch = tag.match(/alt=["']([^"']*)["']/i);
    addImg(url, altMatch ? altMatch[1] : "");
    return "";
  });
  return { images, cleanedMarkdown: cleaned.replace(/\n{3,}/g, "\n\n").trim() };
}

type FilterOption = "All" | ReleaseCategory;
const FILTERS: readonly FilterOption[] = [
  "All",
  "Major",
  "Minor / Fixes",
  "Beta",
];

export function ReleasesArchive() {
  const { releases: allReleases } = useGitHubReleases();
  const [filter, setFilter] = useState<FilterOption>("All");
  const [query, setQuery] = useState("");
  const [selectedVer, setSelectedVer] = useState(allReleases[0]?.version ?? "");
  const [copiedSha, setCopiedSha] = useState<string | null>(null);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return allReleases.filter((r) => {
      if (filter !== "All" && r.category !== filter) return false;
      if (!q) return true;
      const inLogs = r.changelog.some((g) =>
        g.items.some((item) => item.toLowerCase().includes(q))
      );
      return (
        r.version.toLowerCase().includes(q) ||
        r.title.toLowerCase().includes(q) ||
        r.date.toLowerCase().includes(q) ||
        r.summary.toLowerCase().includes(q) ||
        inLogs
      );
    });
  }, [allReleases, filter, query]);

  const active =
    filtered.find((r) => r.version === selectedVer) ?? filtered[0] ?? null;

  const copySha = async (sha: string) => {
    try {
      await navigator.clipboard.writeText(sha);
      setCopiedSha(sha);
      window.setTimeout(() => setCopiedSha(null), 2000);
    } catch {
      // Ignore clipboard failures in restricted contexts
    }
  };

  return (
    <div className={styles.page}>
      <div className="container">
        <Link href="/" className={styles.backLink}>
          ← Back to Glimpse
        </Link>

        <div className={styles.header}>
          <div>
            <h1 className={styles.title}>
              Past APKs &amp; <em>Releases.</em>
            </h1>
            <p className={styles.subtitle}>
              Signed release builds, categorized changelogs, and SHA-256 checksums.
            </p>
          </div>
          <a
            href={`${GITHUB_REPO_URL}/releases`}
            target="_blank"
            rel="noopener noreferrer"
            className={styles.githubBtn}
          >
            GitHub Releases ↗
          </a>
        </div>

        <div className={styles.controls}>
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search versions, features, or dates..."
            className={styles.searchInput}
          />
          <div className={styles.pillBar} role="tablist" aria-label="Filter releases">
            {FILTERS.map((opt) => (
              <button
                key={opt}
                type="button"
                role="tab"
                aria-selected={filter === opt}
                className={`${styles.pill} ${filter === opt ? styles.pillActive : ""}`}
                onClick={() => setFilter(opt)}
              >
                {opt}
              </button>
            ))}
          </div>
        </div>

        {filtered.length === 0 ? (
          <div className={styles.detailCard}>
            No releases match &ldquo;{query}&rdquo;.
          </div>
        ) : (
          <div className={styles.layout}>
            <div className={styles.listCol}>
              {filtered.map((rel) => {
                const isSelected = active?.version === rel.version;
                return (
                  <button
                    key={rel.version}
                    type="button"
                    className={`${styles.rowBtn} ${isSelected ? styles.rowBtnActive : ""}`}
                    onClick={() => setSelectedVer(rel.version)}
                  >
                    <div className={styles.rowTop}>
                      <div style={{ display: "flex", gap: 6, alignItems: "center" }}>
                        <span className={styles.verBadge}>{rel.version}</span>
                        {rel.isLatest && (
                          <span className={styles.latestBadge}>Latest</span>
                        )}
                      </div>
                      <span style={{ fontSize: 11, opacity: 0.65 }}>{rel.date}</span>
                    </div>
                    <div style={{ fontSize: 13.5, fontWeight: 600, marginBottom: 3 }}>
                      {rel.title}
                    </div>
                    <div style={{ fontSize: 12, opacity: 0.72, lineHeight: 1.4 }}>
                      {rel.summary}
                    </div>
                  </button>
                );
              })}
            </div>

            {active && (
              <article className={styles.detailCard}>
                <div className={styles.detailMeta}>
                  <span className={styles.verBadge}>{active.version}</span>
                  {active.isLatest && (
                    <span className={styles.latestBadge}>Latest</span>
                  )}
                  <span style={{ fontSize: 12.5, opacity: 0.7 }}>{active.date}</span>
                  {active.sha256Preview && (
                    <button
                      type="button"
                      className={styles.shaPill}
                      onClick={() => copySha(active.sha256Preview)}
                    >
                      {copiedSha === active.sha256Preview
                        ? "✓ SHA-256 Copied"
                        : `SHA-256: ${active.sha256Preview.slice(0, 10)}…`}
                    </button>
                  )}
                </div>

                <h2 style={{ fontSize: 22, fontWeight: 800, margin: "4px 0 8px" }}>
                  {active.title}
                </h2>
                {!active.rawBody && (
                  <p style={{ fontSize: 14, opacity: 0.78, margin: 0, lineHeight: 1.55 }}>
                    {active.summary}
                  </p>
                )}

                {active.apkLinks.length > 0 ? (
                  <div className={styles.apkGrid}>
                    {active.apkLinks.map((apk) => (
                      <a
                        key={apk.label}
                        href={apk.url}
                        target="_blank"
                        rel="noopener noreferrer"
                        className={styles.apkBtn}
                      >
                        <span>{apk.label}</span>
                        <span style={{ opacity: 0.8 }}>{apk.size} ↓</span>
                      </a>
                    ))}
                  </div>
                ) : (
                  <div
                    style={{
                      margin: "16px 0 18px",
                      padding: "14px 16px",
                      borderRadius: 14,
                      border: "1px dashed var(--hairline-strong)",
                      background: "var(--pill-bg)",
                      fontSize: 13.5,
                      lineHeight: 1.5,
                      color: "var(--text-secondary)",
                    }}
                  >
                    <strong style={{ color: "var(--text-primary)" }}>APKs releasing soon</strong>
                    {" — Signed builds for this release are being finalized and will be available for download shortly."}
                  </div>
                )}

                {active.rawBody ? (
                  (() => {
                    const { images, cleanedMarkdown } = extractImagesAndStrip(active.rawBody);
                    return (
                      <>
                        {images.length > 0 && <ReleaseImageCarousel images={images} />}
                        <div className={styles.markdownBody}>
                          <ReactMarkdown
                            remarkPlugins={[remarkGfm]}
                            rehypePlugins={[rehypeRaw]}
                            components={{
                              a: ({ href, children }) => (
                                <a href={href} target="_blank" rel="noopener noreferrer">
                                  {children}
                                </a>
                              ),
                            }}
                          >
                            {cleanedMarkdown}
                          </ReactMarkdown>
                        </div>
                      </>
                    );
                  })()
                ) : (
                  active.changelog
                    .filter((g) => g.items.length > 0)
                    .map((group) => (
                      <div key={group.type}>
                        <h3 className={styles.groupTitle}>{group.type}</h3>
                        <ul className={styles.logList}>
                          {group.items.map((item) => (
                            <li key={item}>{item}</li>
                          ))}
                        </ul>
                      </div>
                    ))
                )}

                <div style={{ marginTop: 20 }}>
                  <a
                    href={active.githubUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    className={styles.githubBtn}
                  >
                    View {active.version} on GitHub ↗
                  </a>
                </div>
              </article>
            )}
          </div>
        )}
      </div>
    </div>
  );
}

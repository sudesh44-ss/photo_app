"use client";

import Link from "next/link";
import { useMemo, useState } from "react";
import { GITHUB_REPO_URL } from "@/data/releases";
import {
  ARCHIVED_RELEASES,
  type ReleaseCategory,
} from "@/data/releasesArchive";
import styles from "./ReleasesArchive.module.css";

type FilterOption = "All" | ReleaseCategory;
const FILTERS: readonly FilterOption[] = [
  "All",
  "Major",
  "Minor / Fixes",
  "Beta",
];

export function ReleasesArchive() {
  const [filter, setFilter] = useState<FilterOption>("All");
  const [query, setQuery] = useState("");
  const [selectedVer, setSelectedVer] = useState(ARCHIVED_RELEASES[0].version);
  const [activeChangelogTab, setActiveChangelogTab] = useState<
    "Added" | "Improved" | "Fixed"
  >("Added");
  const [copiedSha, setCopiedSha] = useState<string | null>(null);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return ARCHIVED_RELEASES.filter((r) => {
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
  }, [filter, query]);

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
                    onClick={() => {
                      setSelectedVer(rel.version);
                      const firstType = rel.changelog.find((g) => g.items.length > 0)?.type ?? "Added";
                      setActiveChangelogTab(firstType);
                    }}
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
                  <button
                    type="button"
                    className={styles.shaPill}
                    onClick={() => copySha(active.sha256Preview)}
                  >
                    {copiedSha === active.sha256Preview
                      ? "✓ SHA-256 Copied"
                      : `SHA-256: ${active.sha256Preview.slice(0, 10)}…`}
                  </button>
                </div>

                <h2 style={{ fontSize: 22, fontWeight: 800, margin: "4px 0 8px" }}>
                  {active.title}
                </h2>
                <p style={{ fontSize: 14, opacity: 0.78, margin: 0, lineHeight: 1.55 }}>
                  {active.summary}
                </p>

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

                {(() => {
                  const nonEmptyGroups = active.changelog.filter((g) => g.items.length > 0);
                  const currentGroup =
                    nonEmptyGroups.find((g) => g.type === activeChangelogTab) ??
                    nonEmptyGroups[0];
                  if (!currentGroup) return null;
                  return (
                    <div className={styles.changelogTabsWrap}>
                      <div
                        className={styles.changelogTabBar}
                        role="tablist"
                        aria-label="Changelog categories"
                      >
                        {(["Added", "Improved", "Fixed"] as const).map((tabType) => {
                          const group = nonEmptyGroups.find((g) => g.type === tabType);
                          if (!group) return null;
                          const isActive = currentGroup.type === tabType;
                          return (
                            <button
                              key={tabType}
                              type="button"
                              role="tab"
                              aria-selected={isActive}
                              className={`${styles.changelogTab} ${
                                isActive ? styles.changelogTabActive : ""
                              }`}
                              onClick={() => setActiveChangelogTab(tabType)}
                            >
                              <span>{tabType}</span>
                              <span className={styles.changelogCount}>{group.items.length}</span>
                            </button>
                          );
                        })}
                      </div>
                      <ul className={styles.logList}>
                        {currentGroup.items.map((item) => (
                          <li key={item}>{item}</li>
                        ))}
                      </ul>
                    </div>
                  );
                })()}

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

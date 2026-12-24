"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import { useLanguage } from "@/hooks/useLanguage";
import styles from "./LegalPage.module.css";
import extStyles from "./ExtensionsContent.module.css";

interface ExtensionCatalogItem {
  id: string;
  name: string;
  description: string;
  version: string;
  filename: string;
  badgeNote: string;
  downloadHref: string;
  previewImage: string;
  previewAlt: string;
  steps: readonly string[];
}

const WEBSITE_EXTENSIONS_CATALOG: readonly ExtensionCatalogItem[] = [
  {
    id: "com.glimpse.video.title.tvmaze",
    name: "Clean Video Title (TVMaze)",
    version: "1.0.0",
    filename: "video_title_tvmaze.videoexclusive",
    badgeNote: "614 Bytes",
    downloadHref: "/extensions/video_title_tvmaze.videoexclusive",
    previewImage: "/plugin_images/title.png",
    previewAlt: "Clean Video Title (TVMaze) preview inside Glimpse video player",
    description:
      "Cleans messy local filenames (like S01E01, 1080p, HEVC tags) using regex and fetches official show titles from TVMaze, caching them locally so repeat playback stays fast and offline.",
    steps: [
      "Download .videoexclusive",
      "Import in Settings → Extensions",
      "Enable & Play",
    ],
  },
  {
    id: "com.glimpse.video.episodes.local",
    name: "Local Seasons & Episodes",
    version: "1.0.0",
    filename: "video_episodes_local.videoexclusive",
    badgeNote: "100% Offline",
    downloadHref: "/extensions/video_episodes_local.videoexclusive",
    previewImage: "/plugin_images/episode.png",
    previewAlt: "Local Seasons & Episodes side drawer preview inside Glimpse video player",
    description:
      "Groups only the videos stored on your phone into Season tabs and Episode lists with local thumbnails. Empty seasons and missing episodes are automatically hidden — no internet required.",
    steps: [
      "Download .videoexclusive",
      "Import in Settings → Extensions",
      "Open Episodes Drawer",
    ],
  },
];

export function ExtensionsContent() {
  const { strings } = useLanguage();
  const [query, setQuery] = useState("");

  const filteredExtensions = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return WEBSITE_EXTENSIONS_CATALOG;
    return WEBSITE_EXTENSIONS_CATALOG.filter((ext) => {
      const haystack = [
        ext.name,
        ext.id,
        ext.filename,
        ext.version,
        ext.badgeNote,
        ext.description,
        ...ext.steps,
      ]
        .join(" ")
        .toLowerCase();
      return haystack.includes(q);
    });
  }, [query]);

  return (
    <main className={styles.page}>
      <div className={styles.inner}>
        <Link href="/" className={styles.backLink}>
          {strings.backToGlimpse}
        </Link>

        <div className={styles.eyebrowRow}>
          <span className={styles.badge}>Optional Add-Ons</span>
          <span className={`${styles.badge} ${styles.badgeMint}`}>
            {WEBSITE_EXTENSIONS_CATALOG.length} ACTIVE • FRAMEWORK READY
          </span>
        </div>

        <h1 className={styles.title}>{strings.extensionsTitle}</h1>
        <p className={styles.lead}>{strings.extensionsLead}</p>

        <div className={styles.cardStack}>
          <section className={styles.card}>
            <h2 className={styles.sectionTitle} style={{ fontSize: "1.35rem", marginBottom: "10px" }}>
              How Glimpse Extensions work
            </h2>
            <p className={styles.bodyText}>
              Inside <strong>Settings → Extensions</strong> in the Glimpse Android app, optional plugins live inside their own isolated folder on your phone. You can install, enable, disable, update, or remove any extension independently — keeping the core app lightweight and private.
            </p>
            <ul className={styles.list}>
              <li>Zero bloat: core gallery stays fast even if you never install add-ons.</li>
              <li>Isolated storage: each extension lives under its own app-private directory.</li>
              <li>Full control: turn individual add-ons ON or OFF at any time.</li>
            </ul>
          </section>

          <section className={styles.card}>
            <div className={extStyles.sectionHeader}>
              <h2 className={extStyles.sectionHeading}>Available Extensions</h2>
              <div className={extStyles.searchWrap}>
                <span className={extStyles.searchIcon} aria-hidden="true">
                  <svg
                    width="15"
                    height="15"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2.1"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                  >
                    <circle cx="11" cy="11" r="8" />
                    <line x1="21" y1="21" x2="16.65" y2="16.65" />
                  </svg>
                </span>
                <input
                  type="search"
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                  placeholder="Search extensions (e.g., TVMaze, episodes, offline)..."
                  aria-label="Search extensions"
                  className={extStyles.searchInput}
                />
                {query.length > 0 && (
                  <button
                    type="button"
                    className={extStyles.clearBtn}
                    onClick={() => setQuery("")}
                    aria-label="Clear search"
                  >
                    ×
                  </button>
                )}
              </div>
            </div>

            {filteredExtensions.length === 0 ? (
              <div className={extStyles.emptyState}>
                <span>
                  No extensions found for &ldquo;{query.trim()}&rdquo;
                </span>
                <button
                  type="button"
                  className={extStyles.emptyClearBtn}
                  onClick={() => setQuery("")}
                >
                  Clear search
                </button>
              </div>
            ) : (
              <div className={extStyles.grid}>
                {filteredExtensions.map((ext) => (
                  <article key={ext.id} className={extStyles.extCard}>
                    <div className={extStyles.previewFrame}>
                      <img
                        src={ext.previewImage}
                        alt={ext.previewAlt}
                        className={extStyles.previewImage}
                      />
                    </div>

                    <div className={extStyles.headerRow}>
                      <h3 className={extStyles.cardTitle}>{ext.name}</h3>
                      <div className={extStyles.badges}>
                        <span className={extStyles.pill}>v{ext.version}</span>
                        <span className={extStyles.pill}>{ext.filename}</span>
                        <span
                          className={`${extStyles.pill} ${
                            ext.badgeNote.includes("Offline") ? extStyles.pillAccent : ""
                          }`}
                        >
                          {ext.badgeNote}
                        </span>
                      </div>
                    </div>

                    <p className={extStyles.description}>{ext.description}</p>

                    <ol className={extStyles.stepsList}>
                      {ext.steps.map((step) => (
                        <li key={step}>{step}</li>
                      ))}
                    </ol>

                    <a
                      href={ext.downloadHref}
                      download={ext.filename}
                      className={extStyles.downloadBtn}
                    >
                      <svg
                        width="15"
                        height="15"
                        viewBox="0 0 24 24"
                        fill="none"
                        stroke="currentColor"
                        strokeWidth="2.2"
                        strokeLinecap="round"
                        strokeLinejoin="round"
                        aria-hidden="true"
                      >
                        <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
                        <polyline points="7 10 12 15 17 10" />
                        <line x1="12" y1="15" x2="12" y2="3" />
                      </svg>
                      <span>Download .videoexclusive</span>
                    </a>
                  </article>
                ))}
              </div>
            )}
          </section>
        </div>
      </div>
    </main>
  );
}

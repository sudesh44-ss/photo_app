"use client";

import { useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import {
  FEATURE_CATEGORIES,
  GLIMPSE_FEATURES,
  type FeatureCategory,
} from "@/data/features";
import styles from "./FeaturesDocsShell.module.css";

function normalizePath(path: string): string {
  return path.replace(/\/+$/, "") || "/";
}

export function FeaturesDocsShell({ children }: { children: ReactNode }) {
  const pathname = normalizePath(usePathname() || "/features");
  const router = useRouter();
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [searchOpen, setSearchOpen] = useState(false);
  const [query, setQuery] = useState("");
  const [activeIndex, setActiveIndex] = useState(-1);
  const searchContainerRef = useRef<HTMLDivElement | null>(null);
  const inputRef = useRef<HTMLInputElement | null>(null);
  const resultRefs = useRef<(HTMLAnchorElement | null)[]>([]);

  const closeSearch = () => {
    setSearchOpen(false);
    setQuery("");
    setActiveIndex(-1);
    inputRef.current?.blur();
  };

  useEffect(() => {
    if (!searchOpen) return;
    const handleOutside = (e: MouseEvent | TouchEvent) => {
      if (
        searchContainerRef.current &&
        !searchContainerRef.current.contains(e.target as Node)
      ) {
        closeSearch();
      }
    };
    const handleKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        closeSearch();
      }
    };
    document.addEventListener("mousedown", handleOutside);
    document.addEventListener("touchstart", handleOutside);
    document.addEventListener("keydown", handleKey);
    return () => {
      document.removeEventListener("mousedown", handleOutside);
      document.removeEventListener("touchstart", handleOutside);
      document.removeEventListener("keydown", handleKey);
    };
  }, [searchOpen]);

  useEffect(() => {
    closeSearch();
  }, [pathname]);

  const categories = FEATURE_CATEGORIES.filter((c): c is FeatureCategory => c !== "All");

  const searchResults = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return GLIMPSE_FEATURES;
    return GLIMPSE_FEATURES.filter(
      (f) =>
        f.title.toLowerCase().includes(q) ||
        f.category.toLowerCase().includes(q) ||
        f.summary.toLowerCase().includes(q)
    );
  }, [query]);

  useEffect(() => {
    setActiveIndex(-1);
  }, [query, searchOpen]);

  useEffect(() => {
    if (activeIndex >= 0) {
      resultRefs.current[activeIndex]?.scrollIntoView({ block: "nearest" });
    }
  }, [activeIndex]);

  const handleSearchKeyDown = (e: React.KeyboardEvent<HTMLInputElement>) => {
    if (searchResults.length === 0) return;
    if (e.key === "ArrowDown") {
      e.preventDefault();
      setActiveIndex((prev) => (prev + 1) % searchResults.length);
    } else if (e.key === "ArrowUp") {
      e.preventDefault();
      setActiveIndex((prev) => (prev <= 0 ? searchResults.length - 1 : prev - 1));
    } else if (e.key === "Enter" && activeIndex >= 0) {
      e.preventDefault();
      const target = searchResults[activeIndex];
      if (target) {
        closeSearch();
        router.push(`/features/${target.id}`);
      }
    }
  };

  const renderNavItems = (onNavigate?: () => void) => (
    <>
      <div>
        <Link
          href="/features"
          onClick={onNavigate}
          className={`${styles.navLink} ${pathname === "/features" ? styles.navLinkActive : ""}`}
        >
          Overview
        </Link>
      </div>
      {categories.map((cat) => {
        const items = GLIMPSE_FEATURES.filter((f) => f.category === cat);
        if (items.length === 0) return null;
        return (
          <div key={cat}>
            <div className={styles.navGroupTitle}>{cat}</div>
            {items.map((f) => {
              const target = `/features/${f.id}`;
              const isActive = pathname === target;
              return (
                <Link
                  key={f.id}
                  href={target}
                  onClick={onNavigate}
                  className={`${styles.navLink} ${isActive ? styles.navLinkActive : ""}`}
                >
                  {f.title}
                </Link>
              );
            })}
          </div>
        );
      })}
    </>
  );

  return (
    <div className={styles.shell}>
      <div className={styles.toolbar}>
        <div className={styles.toolbarInner}>
          <div className={styles.toolbarLeft}>
            <button
              type="button"
              className={styles.sidebarToggle}
              onClick={() => setSidebarOpen(true)}
              aria-label="Open features menu"
            >
              <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                <path d="M4 7h16M4 12h16M4 17h16" />
              </svg>
            </button>
            <span className={styles.breadcrumb}>Glimpse Features</span>
          </div>

          <div className={styles.searchWrap} ref={searchContainerRef}>
            {searchOpen ? (
              <div className={styles.searchPill}>
                <svg
                  className={styles.searchLeadIcon}
                  width="15"
                  height="15"
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="2"
                  aria-hidden="true"
                >
                  <circle cx="11" cy="11" r="7" />
                  <path d="m20 20-3.5-3.5" />
                </svg>
                <input
                  ref={inputRef}
                  type="search"
                  autoFocus
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                  onKeyDown={handleSearchKeyDown}
                  placeholder="Search features..."
                  aria-label="Search features"
                  className={styles.searchInput}
                />
                <kbd className={styles.escBadge} aria-hidden="true">
                  ESC
                </kbd>
                <button
                  type="button"
                  className={styles.searchClearBtn}
                  aria-label={query ? "Clear search" : "Close feature search"}
                  onClick={() => {
                    if (query) {
                      setQuery("");
                      inputRef.current?.focus();
                    } else {
                      closeSearch();
                    }
                  }}
                >
                  <svg
                    width="13"
                    height="13"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2.2"
                    strokeLinecap="round"
                    aria-hidden="true"
                  >
                    <path d="M18 6 6 18M6 6l12 12" />
                  </svg>
                </button>
              </div>
            ) : (
              <button
                type="button"
                className={styles.searchBtn}
                aria-label="Search features"
                onClick={() => setSearchOpen(true)}
              >
                <svg
                  width="15"
                  height="15"
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="2"
                  aria-hidden="true"
                >
                  <circle cx="11" cy="11" r="7" />
                  <path d="m20 20-3.5-3.5" />
                </svg>
              </button>
            )}

            {searchOpen && (
              <div className={styles.searchDropdown} role="listbox" aria-label="Feature suggestions">
                {searchResults.length === 0 ? (
                  <div className={styles.searchEmpty}>
                    No features match &ldquo;{query}&rdquo;
                  </div>
                ) : (
                  searchResults.map((f, idx) => (
                    <Link
                      key={f.id}
                      ref={(el) => {
                        resultRefs.current[idx] = el;
                      }}
                      href={`/features/${f.id}`}
                      role="option"
                      aria-selected={idx === activeIndex}
                      className={`${styles.searchResult} ${idx === activeIndex ? styles.searchResultActive : ""}`}
                      onMouseEnter={() => setActiveIndex(idx)}
                      onClick={closeSearch}
                    >
                      <strong>{f.title}</strong>
                      <span className={styles.searchResultMeta}>{f.category} • {f.badge}</span>
                    </Link>
                  ))
                )}
              </div>
            )}
          </div>
        </div>
      </div>

      {sidebarOpen && (
        <div className={styles.drawerBackdrop} onClick={() => setSidebarOpen(false)}>
          <div className={styles.drawerPanel} onClick={(e) => e.stopPropagation()}>
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
              <span className={styles.breadcrumb}>Glimpse Features</span>
              <button
                type="button"
                className={styles.searchBtn}
                onClick={() => setSidebarOpen(false)}
                aria-label="Close features menu"
              >
                ✕
              </button>
            </div>
            {renderNavItems(() => setSidebarOpen(false))}
          </div>
        </div>
      )}

      <div className={styles.bodyGrid}>
        <aside className={styles.sidebar} aria-label="Features navigation">
          {renderNavItems()}
        </aside>
        <div className={styles.content}>{children}</div>
      </div>
    </div>
  );
}

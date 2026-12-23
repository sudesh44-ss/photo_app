"use client";

import { useEffect, useState } from "react";
import {
  GITHUB_REPO_URL,
  RELEASE_ASSETS,
  RELEASE_DATE,
  RELEASE_VERSION,
  type AbiVariant,
  type ReleaseAsset,
} from "@/data/releases";
import {
  ARCHIVED_RELEASES,
  type ArchivedRelease,
  type ReleaseLogGroup,
} from "@/data/releasesArchive";

const CACHE_KEY = "glimpse_gh_releases_cache_v1";
const CACHE_TTL_MS = 20 * 60 * 1000; // 20 minutes

interface GhAsset {
  name: string;
  size: number;
  browser_download_url: string;
  digest?: string | null;
}

interface GhRelease {
  tag_name: string;
  name: string | null;
  body: string | null;
  published_at: string | null;
  draft: boolean;
  prerelease: boolean;
  html_url: string;
  assets: GhAsset[];
}

export interface LiveReleasesState {
  latestVersion: string;
  latestDate: string;
  latestAssets: readonly ReleaseAsset[];
  releases: readonly ArchivedRelease[];
  isLive: boolean;
}

function repoSlugFromUrl(url: string): string {
  const match = url.match(/github\.com\/([^/]+\/[^/]+)/i);
  return match ? match[1].replace(/\.git$/i, "") : "sudesh44-ss/photo_app";
}

function formatBytesMb(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return "—";
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

function formatDate(iso: string | null): string {
  if (!iso) return RELEASE_DATE;
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return RELEASE_DATE;
  return d.toLocaleDateString("en-US", { month: "short", year: "numeric" });
}

function detectAbi(fileName: string): AbiVariant | null {
  const lower = fileName.toLowerCase();
  if (!lower.endsWith(".apk")) return null;
  if (lower.includes("arm64-v8a") || lower.includes("arm64")) return "arm64-v8a";
  if (lower.includes("armeabi-v7a") || lower.includes("armv7")) return "armeabi-v7a";
  if (lower.includes("universal")) return "universal";
  if (lower.includes("x86_64")) return "x86_64";
  if (lower.includes("x86")) return "x86";
  return "universal";
}

function abiLabel(abi: AbiVariant): string {
  switch (abi) {
    case "arm64-v8a":
      return "ARM64 (arm64-v8a)";
    case "armeabi-v7a":
      return "ARMv7 (armeabi-v7a)";
    case "universal":
      return "Universal (All-in-One)";
    case "x86_64":
      return "x86_64 (64-bit)";
    case "x86":
      return "x86 (32-bit)";
  }
}

function parseChangelog(body: string | null): ReleaseLogGroup[] {
  if (!body || !body.trim()) {
    return [{ type: "Added", items: ["See GitHub release notes for full details."] }];
  }
  const buckets: Record<"Added" | "Improved" | "Fixed", string[]> = {
    Added: [],
    Improved: [],
    Fixed: [],
  };
  let current: "Added" | "Improved" | "Fixed" = "Added";
  const lines = body.split(/\r?\n/);
  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (!line) continue;
    const lower = line.toLowerCase();
    if (/^#+\s*/.test(line) || /\*\*(added|improved|fixed|what'?s new|changes|bug\s*fixes)\*\*/i.test(line)) {
      if (lower.includes("fix")) current = "Fixed";
      else if (lower.includes("improv") || lower.includes("perf") || lower.includes("update") || lower.includes("chang")) current = "Improved";
      else current = "Added";
      continue;
    }
    const bullet = line.replace(/^[-*•]\s+/, "").trim();
    if (bullet && bullet !== line) {
      buckets[current].push(bullet);
    }
  }
  const groups: ReleaseLogGroup[] = [];
  if (buckets.Added.length > 0) groups.push({ type: "Added", items: buckets.Added });
  if (buckets.Improved.length > 0) groups.push({ type: "Improved", items: buckets.Improved });
  if (buckets.Fixed.length > 0) groups.push({ type: "Fixed", items: buckets.Fixed });
  if (groups.length === 0) {
    const summaryLine = body.trim().split(/\r?\n/)[0]?.slice(0, 180) || "Published on GitHub Releases.";
    return [{ type: "Added", items: [summaryLine] }];
  }
  return groups;
}

function stripMarkdown(text: string): string {
  return text
    .replace(/!\[[^\]]*\]\([^)]*\)/g, "")
    .replace(/\[([^\]]+)\]\([^)]*\)/g, "$1")
    .replace(/<[^>]+>/g, "")
    .replace(/\*\*([^*]+)\*\*/g, "$1")
    .replace(/__([^_]+)__/g, "$1")
    .replace(/`([^`]+)`/g, "$1")
    .replace(/^#+\s*/, "")
    .replace(/^[-*•]\s*/, "")
    .replace(/\s+/g, " ")
    .trim();
}

function extractCleanSummary(body: string | null): string {
  if (!body) return "Signed Android release published on GitHub.";
  const lines = body.split(/\r?\n/);
  for (const raw of lines) {
    const trimmed = raw.trim();
    if (!trimmed) continue;
    if (/^(#|>|!\[|<img|\||---|\*\*\*|```)/.test(trimmed)) continue;
    const cleaned = stripMarkdown(trimmed);
    if (cleaned.length < 18) continue;
    const lower = cleaned.toLowerCase();
    if (
      lower.startsWith("choose the apk") ||
      lower.startsWith("recommended:") ||
      lower.startsWith("download the apk") ||
      lower.startsWith("select the apk") ||
      lower.startsWith("pick the apk")
    ) {
      continue;
    }
    return cleaned.slice(0, 180);
  }
  return "Signed Android release published on GitHub.";
}

function mapGitHubReleases(ghReleases: GhRelease[]): LiveReleasesState | null {
  const published = ghReleases.filter((r) => !r.draft && r.tag_name);
  if (published.length === 0) return null;

  const latest = published.find((r) => !r.prerelease) ?? published[0];
  const mappedAssets: ReleaseAsset[] = [];
  const seenAbis = new Set<AbiVariant>();

  for (const a of latest.assets ?? []) {
    const abi = detectAbi(a.name);
    if (!abi || seenAbis.has(abi)) continue;
    seenAbis.add(abi);
    const fallback = RELEASE_ASSETS.find((x) => x.id === abi);
    const shaFromDigest = a.digest?.replace(/^sha256:/i, "").toUpperCase();
    mappedAssets.push({
      id: abi,
      fileName: a.name,
      gradleAlias: a.name,
      label: fallback?.label ?? abiLabel(abi),
      badge: fallback?.badge,
      recommended: abi === "arm64-v8a",
      architectureNote:
        fallback?.architectureNote ?? `Signed ${abi} APK from GitHub Releases.`,
      sizeLabel: formatBytesMb(a.size),
      sizeBytes: a.size,
      sha256: shaFromDigest || fallback?.sha256 || "Verify on GitHub Releases",
      downloadUrl: a.browser_download_url,
    });
  }

  const order: AbiVariant[] = ["arm64-v8a", "universal", "armeabi-v7a", "x86_64", "x86"];
  mappedAssets.sort((a, b) => order.indexOf(a.id) - order.indexOf(b.id));

  const archived: ArchivedRelease[] = published.map((r, idx) => {
    const apkLinks = (r.assets ?? [])
      .filter((a) => a.name.toLowerCase().endsWith(".apk"))
      .map((a) => {
        const abi = detectAbi(a.name) ?? "universal";
        return {
          label: abiLabel(abi),
          size: formatBytesMb(a.size),
          url: a.browser_download_url,
        };
      });
    const firstDigest = (r.assets ?? [])
      .find((a) => a.digest)
      ?.digest?.replace(/^sha256:/i, "")
      .toUpperCase();
    const summaryText = extractCleanSummary(r.body);

    return {
      version: r.tag_name,
      title: r.name?.trim() || `Glimpse ${r.tag_name}`,
      date: formatDate(r.published_at),
      category: r.prerelease ? "Beta" : idx === 0 ? "Major" : "Minor / Fixes",
      isLatest: r.tag_name === latest.tag_name,
      summary: summaryText,
      rawBody: r.body?.trim() || undefined,
      githubUrl: r.html_url || `${GITHUB_REPO_URL}/releases/tag/${r.tag_name}`,
      sha256Preview: firstDigest || RELEASE_ASSETS[0].sha256,
      apkLinks: apkLinks.length > 0 ? apkLinks : ARCHIVED_RELEASES[0].apkLinks,
      changelog: parseChangelog(r.body),
    };
  });

  return {
    latestVersion: latest.tag_name,
    latestDate: formatDate(latest.published_at),
    latestAssets: mappedAssets.length > 0 ? mappedAssets : RELEASE_ASSETS,
    releases: archived,
    isLive: true,
  };
}

const FALLBACK_STATE: LiveReleasesState = {
  latestVersion: RELEASE_VERSION,
  latestDate: RELEASE_DATE,
  latestAssets: RELEASE_ASSETS,
  releases: ARCHIVED_RELEASES,
  isLive: false,
};

export function useGitHubReleases(): LiveReleasesState {
  const [state, setState] = useState<LiveReleasesState>(FALLBACK_STATE);

  useEffect(() => {
    let active = true;
    const slug = repoSlugFromUrl(GITHUB_REPO_URL);

    try {
      const raw = localStorage.getItem(CACHE_KEY);
      if (raw) {
        const parsed = JSON.parse(raw) as { ts: number; data: GhRelease[] };
        if (Date.now() - parsed.ts < CACHE_TTL_MS && Array.isArray(parsed.data)) {
          const mapped = mapGitHubReleases(parsed.data);
          if (mapped && active) {
            setState(mapped);
            return;
          }
        }
      }
    } catch {
      // Ignore cache read failures
    }

    fetch(`https://api.github.com/repos/${slug}/releases?per_page=15`, {
      headers: { Accept: "application/vnd.github+json" },
    })
      .then((res) => (res.ok ? res.json() : null))
      .then((data: GhRelease[] | null) => {
        if (!active || !Array.isArray(data)) return;
        const mapped = mapGitHubReleases(data);
        if (!mapped) return;
        setState(mapped);
        try {
          localStorage.setItem(CACHE_KEY, JSON.stringify({ ts: Date.now(), data }));
        } catch {
          // Ignore cache write failures
        }
      })
      .catch(() => {
        // Offline or rate-limited — keep static fallback silently
      });

    return () => {
      active = false;
    };
  }, []);

  return state;
}

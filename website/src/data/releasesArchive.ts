import {
  GITHUB_RELEASES_BASE,
  GITHUB_REPO_URL,
  RELEASE_ASSETS,
  RELEASE_DATE,
  RELEASE_VERSION,
} from "./releases";

export type ReleaseCategory = "Major" | "Minor / Fixes" | "Beta";

export interface ReleaseLogGroup {
  type: "Added" | "Improved" | "Fixed";
  items: string[];
}

export interface ArchivedRelease {
  version: string;
  title: string;
  date: string;
  category: ReleaseCategory;
  isLatest?: boolean;
  summary: string;
  rawBody?: string;
  githubUrl: string;
  sha256Preview: string;
  apkLinks: {
    label: string;
    size: string;
    url: string;
  }[];
  changelog: ReleaseLogGroup[];
}

export const ARCHIVED_RELEASES: readonly ArchivedRelease[] = [
  {
    version: RELEASE_VERSION,
    title: "Liquid Glass 2.0, Customization & Smart Collections",
    date: RELEASE_DATE,
    category: "Major",
    isLatest: true,
    summary:
      "Added Font Style (29 Google Fonts), Font Size A−/A+ slider, Language picker (22+ locales), Saved Notes, and Voice Memo waveforms.",
    githubUrl: `${GITHUB_REPO_URL}/releases/tag/${RELEASE_VERSION}`,
    sha256Preview: RELEASE_ASSETS[0].sha256,
    apkLinks: RELEASE_ASSETS.slice(0, 4).map((a) => ({
      label: a.label,
      size: a.sizeLabel,
      url: a.downloadUrl,
    })),
    changelog: [
      {
        type: "Added",
        items: [
          "Settings → Appearance → Font Style with System Default + 29 downloadable Google Fonts",
          "Font Size stepped slider (85%–130%) with live preview and instant global scaling",
          "Language picker with All | India | Global segmented pill tabs and live search",
          "Saved Notes Smart Collection and interactive Voice Memo waveform player (1x / 1.5x / 2x)",
          "Extensions & Plugins manager UI and Open in Folder action in Photo Viewer",
          "Bug Report Copy All popup (English Only, Log Form, Both) and custom Clear All dialog",
        ],
      },
      {
        type: "Improved",
        items: [
          "Strict incremental scan guard with 15-minute backoff for background Vision & Face workers",
          "Reduced Coil in-memory cache budgets (12% local / 8% cloud) to eliminate low-memory kills",
          "OCR homoglyph fuzzy search fallback (0↔o, 1↔i↔l, 5↔s) for recent & older photos",
          "Identify & Fix source image pinning and +1 / +2 / -1 sliding-window prefetch cache",
          "Dynamic OCR stopword filter removing noisy labels (Promoted, Level, Rate, Sector)",
        ],
      },
      {
        type: "Fixed",
        items: [
          "Videos now move to Recycle Bin via MediaStore trash instead of permanent delete",
          "Recycle Bin permanent delete resolves URIs/paths before removing database rows",
          "Video player automatically disables failing embedded subtitle tracks and logs decoder info",
          "Date jump normalizes timestamps to milliseconds with same-day fallback",
          "Face ML worker advances cleanly across batches of non-face screenshots",
          "Rescan Face manual marking overlay keeps the photo visible on already-tagged images",
        ],
      },
    ],
  },
  {
    version: "v1.9.0",
    title: "Dual-Cloud B2 Vault & Portable Backups",
    date: "Nov 2026",
    category: "Major",
    summary:
      "Multi-bucket Backblaze B2 private vaults, stream-only Google Photos hub, and encrypted .glimpsebackup exports.",
    githubUrl: `${GITHUB_REPO_URL}/releases`,
    sha256Preview: RELEASE_ASSETS[0].sha256,
    apkLinks: [
      {
        label: "ARM64 (arm64-v8a)",
        size: "26.8 MB",
        url: `${GITHUB_RELEASES_BASE}/Glimpse-arm64-v8a-v2.0.0-release.apk`,
      },
      {
        label: "Universal (All-in-One)",
        size: "69.4 MB",
        url: `${GITHUB_RELEASES_BASE}/Glimpse-Universal-v2.0.0-release.apk`,
      },
    ],
    changelog: [
      {
        type: "Added",
        items: [
          "Backblaze B2 vault setup guide with endpoint validation",
          "Portable encrypted .glimpsebackup export & restore",
        ],
      },
      {
        type: "Improved",
        items: [
          "Faster Google Takeout ZIP restoration with EXIF timestamp recovery",
          "Two-way Android system trash reconciliation",
        ],
      },
    ],
  },
  {
    version: "v1.8.2",
    title: "YouTube-Style Video Watch Sheet & PiP Controls",
    date: "Oct 2026",
    category: "Minor / Fixes",
    summary:
      "Added inline portrait player, thin line-art PiP action icons, and folder filter chips.",
    githubUrl: `${GITHUB_REPO_URL}/releases`,
    sha256Preview: RELEASE_ASSETS[2].sha256,
    apkLinks: [
      {
        label: "ARM64 (arm64-v8a)",
        size: "25.9 MB",
        url: `${GITHUB_RELEASES_BASE}/Glimpse-arm64-v8a-v2.0.0-release.apk`,
      },
    ],
    changelog: [
      {
        type: "Fixed",
        items: [
          "Disabled inline portrait volume/brightness swipes so list scrolling stays smooth",
          "Fixed Light Mode Nano Music widget icon contrast",
          "Scaled Picture-in-Picture RemoteAction vector icons cleanly",
        ],
      },
    ],
  },
];

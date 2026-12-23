export type AbiVariant =
  | "arm64-v8a"
  | "universal"
  | "armeabi-v7a"
  | "x86_64"
  | "x86";

export interface ReleaseAsset {
  id: AbiVariant;
  fileName: string;
  gradleAlias: string;
  label: string;
  badge?: string;
  recommended?: boolean;
  architectureNote: string;
  sizeLabel: string;
  sizeBytes: number;
  sha256: string;
  downloadUrl: string;
}

export const RELEASE_VERSION = "v2.0.0";
export const RELEASE_DATE = "Dec 2026";
export const MIN_ANDROID_VERSION = "Android 7.0+ (API 24)";
export const GITHUB_RELEASES_BASE =
  "https://github.com/sudesh44-ss/photo_app/releases/download/v2.0.0";
export const GITHUB_REPO_URL = "https://github.com/sudesh44-ss/photo_app";

export const RELEASE_ASSETS: readonly ReleaseAsset[] = [
  {
    id: "arm64-v8a",
    fileName: "app-arm64-v8a-release.apk",
    gradleAlias: "app-arm64-v8a-release.apk",
    label: "ARM64 (arm64-v8a)",
    badge: "Recommended",
    recommended: true,
    architectureNote:
      "Optimized 64-bit native build for modern Android phones (2018+).",
    sizeLabel: "221.1 MB",
    sizeBytes: 231797106,
    sha256:
      "BF32F139C60E821A47739944DCC3A04FD73D34DC0B40C65708E45659E2C384A5",
    downloadUrl: `${GITHUB_RELEASES_BASE}/app-arm64-v8a-release.apk`,
  },
  {
    id: "universal",
    fileName: "app-universal-release.apk",
    gradleAlias: "app-universal-release.apk",
    label: "Universal (All-in-One)",
    badge: "All Devices",
    architectureNote:
      "Bundles every CPU ABI in one package — guaranteed compatibility if unsure.",
    sizeLabel: "380.1 MB",
    sizeBytes: 398519791,
    sha256:
      "5F8ED2F8072C5D88350ED421C4003909F6233DEE57955FF8185ED37B0075CA69",
    downloadUrl: `${GITHUB_RELEASES_BASE}/app-universal-release.apk`,
  },
  {
    id: "armeabi-v7a",
    fileName: "app-armeabi-v7a-release.apk",
    gradleAlias: "app-armeabi-v7a-release.apk",
    label: "ARMv7 (armeabi-v7a)",
    badge: "32-bit Legacy",
    architectureNote:
      "Lightweight build for older 32-bit Android smartphones and budget devices.",
    sizeLabel: "203.0 MB",
    sizeBytes: 212816548,
    sha256:
      "290585476A262689B336888AE4543CA892B4FCF21756767BB240AD0B2BB95DA2",
    downloadUrl: `${GITHUB_RELEASES_BASE}/app-armeabi-v7a-release.apk`,
  },
  {
    id: "x86_64",
    fileName: "app-x86_64-release.apk",
    gradleAlias: "app-x86_64-release.apk",
    label: "x86_64 (64-bit)",
    badge: "Tablets & ChromeOS",
    architectureNote:
      "For 64-bit Intel/AMD Android tablets, Chromebooks, and desktop emulators.",
    sizeLabel: "227.5 MB",
    sizeBytes: 238511439,
    sha256:
      "8B85FB5E6AE97740DF6526B016B7E959D8083BBF1B1F0312FE0046F62EB626ED",
    downloadUrl: `${GITHUB_RELEASES_BASE}/app-x86_64-release.apk`,
  },
  {
    id: "x86",
    fileName: "app-x86-release.apk",
    gradleAlias: "app-x86-release.apk",
    label: "x86 (32-bit)",
    badge: "Legacy Emulator",
    architectureNote:
      "For 32-bit x86 Android-x86 installations and legacy emulator images.",
    sizeLabel: "228.6 MB",
    sizeBytes: 239692744,
    sha256:
      "AAA70E0178B73E2543D2B7AD2CD9263455882C9C5BEF742D8469314E55F12841",
    downloadUrl: `${GITHUB_RELEASES_BASE}/app-x86-release.apk`,
  },
];

export const INSTALL_STEPS = [
  {
    step: "01",
    title: "Download your matching APK",
    description:
      "Tap Download on ARM64 (arm64-v8a) for almost any phone built after 2018, or pick Universal if you are unsure.",
  },
  {
    step: "02",
    title: 'Tap "Allow from this source"',
    description:
      "When Android prompts on first sideload, open Settings from the popup and toggle Allow from this source for your browser.",
  },
  {
    step: "03",
    title: "Install & launch offline AI",
    description:
      "Confirm Install. Glimpse verifies its release signature automatically and indexes your media 100% locally.",
  },
] as const;

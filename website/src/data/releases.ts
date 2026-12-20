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
    fileName: "Glimpse-arm64-v8a-v2.0.0-release.apk",
    gradleAlias: "app-arm64-v8a-release.apk",
    label: "ARM64 (arm64-v8a)",
    badge: "Recommended",
    recommended: true,
    architectureNote:
      "Optimized 64-bit native build for modern Android phones (2018+).",
    sizeLabel: "28.4 MB",
    sizeBytes: 29766100,
    sha256:
      "8E09A38C11D5E4580E587BA4AAF38DAD47DC147C5AAAE882B26D76D18E787121",
    downloadUrl: `${GITHUB_RELEASES_BASE}/Glimpse-arm64-v8a-v2.0.0-release.apk`,
  },
  {
    id: "universal",
    fileName: "Glimpse-Universal-v2.0.0-release.apk",
    gradleAlias: "app-universal-release.apk",
    label: "Universal (All-in-One)",
    badge: "All Devices",
    architectureNote:
      "Bundles every CPU ABI in one package — guaranteed compatibility if unsure.",
    sizeLabel: "72.1 MB",
    sizeBytes: 75589523,
    sha256:
      "88B77DCCB86D8577C3706514D9F0B92D71CA5D55FA0DA9B06F2414987033C515",
    downloadUrl: `${GITHUB_RELEASES_BASE}/Glimpse-Universal-v2.0.0-release.apk`,
  },
  {
    id: "armeabi-v7a",
    fileName: "Glimpse-armeabi-v7a-v2.0.0-release.apk",
    gradleAlias: "app-armeabi-v7a-release.apk",
    label: "ARMv7 (armeabi-v7a)",
    badge: "32-bit Legacy",
    architectureNote:
      "Lightweight build for older 32-bit Android smartphones and budget devices.",
    sizeLabel: "22.9 MB",
    sizeBytes: 24020556,
    sha256:
      "CDD7E8396213224CA6BEFD1F86D917E9AD16850B4E9B3146CBB65D112CEA1A66",
    downloadUrl: `${GITHUB_RELEASES_BASE}/Glimpse-armeabi-v7a-v2.0.0-release.apk`,
  },
  {
    id: "x86_64",
    fileName: "Glimpse-x86_64-v2.0.0-release.apk",
    gradleAlias: "app-x86_64-release.apk",
    label: "x86_64 (64-bit)",
    badge: "Tablets & ChromeOS",
    architectureNote:
      "For 64-bit Intel/AMD Android tablets, Chromebooks, and desktop emulators.",
    sizeLabel: "30.6 MB",
    sizeBytes: 32056192,
    sha256:
      "86D84C55A7792DAB059DF764AE30E2A431811E0D4B55A13332C2056D5CC970AF",
    downloadUrl: `${GITHUB_RELEASES_BASE}/Glimpse-x86_64-v2.0.0-release.apk`,
  },
  {
    id: "x86",
    fileName: "Glimpse-x86-v2.0.0-release.apk",
    gradleAlias: "app-x86-release.apk",
    label: "x86 (32-bit)",
    badge: "Legacy Emulator",
    architectureNote:
      "For 32-bit x86 Android-x86 installations and legacy emulator images.",
    sizeLabel: "31.2 MB",
    sizeBytes: 32735940,
    sha256:
      "8588BD1F054F64D34EE949C810E55BEB0E6E0C939BF659CFB0E731B838627D6C",
    downloadUrl: `${GITHUB_RELEASES_BASE}/Glimpse-x86-v2.0.0-release.apk`,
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

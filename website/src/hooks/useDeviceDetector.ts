"use client";

import { useEffect, useState } from "react";
import type { AbiVariant } from "@/data/releases";

export type DevicePlatform = "android" | "desktop" | "ios" | "chromebook";

export interface DeviceInfo {
  platform: DevicePlatform;
  recommendedAbi: AbiVariant;
  deviceLabel: string;
  detectedOsName: string;
  detectedSummary: string;
  badgeLabel: string;
  desktopHint?: string;
  isMobile: boolean;
  ready: boolean;
}

interface NavigatorUAData {
  platform?: string;
  mobile?: boolean;
  getHighEntropyValues?: (
    hints: string[]
  ) => Promise<{
    platform?: string;
    architecture?: string;
    bitness?: string;
  }>;
}

const SERVER_SNAPSHOT: DeviceInfo = {
  platform: "desktop",
  recommendedAbi: "arm64-v8a",
  deviceLabel: "Desktop PC",
  detectedOsName: "Desktop",
  detectedSummary: "Desktop • Android ARM64 Default",
  badgeLabel: "Recommended for Android Phones",
  isMobile: false,
  ready: false,
};

function detectOsLabelFromUa(ua: string): string {
  const lower = ua.toLowerCase();
  if (/android/.test(lower)) return "Android";
  if (/iphone|ipad|ipod/.test(lower)) return "iOS";
  if (/cros/.test(lower)) return "ChromeOS";
  if (/windows/.test(lower)) return "Windows";
  if (/macintosh|mac os x/.test(lower)) return "macOS";
  if (/linux/.test(lower)) return "Linux";
  return "Desktop";
}

function buildDeviceInfo(
  ua: string,
  hintPlatform?: string,
  hintArch?: string,
  hintBitness?: string
): DeviceInfo {
  const lowerUa = ua.toLowerCase();
  const osRaw = (hintPlatform || detectOsLabelFromUa(ua)).trim();
  const osLower = osRaw.toLowerCase();
  const arch = (hintArch || "").toLowerCase();
  const bitness = (hintBitness || "").toLowerCase();

  if (osLower.includes("android") || /android/i.test(ua)) {
    let abi: AbiVariant = "arm64-v8a";
    let label = "Android • ARM64";
    let hasExactArch = false;

    if (
      (arch.includes("x86") && bitness === "64") ||
      lowerUa.includes("x86_64") ||
      lowerUa.includes("amd64")
    ) {
      abi = "x86_64";
      label = "Android • x86_64";
      hasExactArch = true;
    } else if (
      (arch.includes("x86") && bitness === "32") ||
      lowerUa.includes("i686") ||
      (lowerUa.includes("x86") && !lowerUa.includes("arm"))
    ) {
      abi = "x86";
      label = "Android • x86 (32-bit)";
      hasExactArch = true;
    } else if (
      (arch.includes("arm") && bitness === "32") ||
      lowerUa.includes("armeabi-v7a") ||
      lowerUa.includes("armv7l") ||
      lowerUa.includes("armeabi")
    ) {
      abi = "armeabi-v7a";
      label = "Android • ARMv7";
      hasExactArch = true;
    } else if (
      (arch.includes("arm") && bitness === "64") ||
      lowerUa.includes("arm64") ||
      lowerUa.includes("aarch64")
    ) {
      abi = "arm64-v8a";
      label = "Android • ARM64";
      hasExactArch = true;
    }

    return {
      platform: "android",
      recommendedAbi: abi,
      deviceLabel: hasExactArch ? label : "Android Phone (64-bit)",
      detectedOsName: "Android",
      detectedSummary: label,
      badgeLabel: hasExactArch
        ? "Recommended for Your Device"
        : "Recommended for Android Phones",
      isMobile: true,
      ready: true,
    };
  }

  if (osLower.includes("chrome") || /cros/i.test(ua)) {
    return {
      platform: "chromebook",
      recommendedAbi: "x86_64",
      deviceLabel: "ChromeOS • x86_64",
      detectedOsName: "ChromeOS",
      detectedSummary: "ChromeOS • x86_64",
      badgeLabel: "Recommended for Your Device",
      isMobile: false,
      ready: true,
    };
  }

  if (osLower.includes("ios") || /iphone|ipad|ipod/i.test(ua)) {
    return {
      platform: "ios",
      recommendedAbi: "arm64-v8a",
      deviceLabel: "iOS / iPadOS (Android APK Preview)",
      detectedOsName: "iOS",
      detectedSummary: "iOS • Android ARM64 Preview",
      badgeLabel: "Recommended for Android Phones",
      desktopHint:
        "Viewing on iOS — open on your Android phone to install ARM64, or share the link.",
      isMobile: true,
      ready: true,
    };
  }

  const desktopOs =
    osRaw && osLower !== "unknown" ? osRaw : detectOsLabelFromUa(ua);
  const archSuffix =
    arch && bitness
      ? ` • ${arch === "x86" && bitness === "64" ? "x86_64" : `${arch.toUpperCase()} ${bitness}-bit`}`
      : "";

  return {
    platform: "desktop",
    recommendedAbi: "arm64-v8a",
    deviceLabel: `${desktopOs}${archSuffix}`,
    detectedOsName: desktopOs,
    detectedSummary: `${desktopOs}${archSuffix}`,
    badgeLabel: "Recommended for Android Phones",
    desktopHint: `Viewing on ${desktopOs} — scan QR to install ARM64 on your Android phone, or choose Universal if unsure.`,
    isMobile: false,
    ready: true,
  };
}

export function useDeviceDetector(): DeviceInfo {
  const [info, setInfo] = useState<DeviceInfo>(SERVER_SNAPSHOT);

  useEffect(() => {
    let active = true;
    const ua = typeof navigator !== "undefined" ? navigator.userAgent : "";

    // Set immediate UA-based detection so UI never flashes stale defaults
    setInfo(buildDeviceInfo(ua));

    // Upgrade with high-entropy Client Hints when available (Chrome/Edge/Brave on Android & Desktop)
    const uaData = (navigator as Navigator & { userAgentData?: NavigatorUAData })
      ?.userAgentData;
    if (uaData?.getHighEntropyValues) {
      uaData
        .getHighEntropyValues(["platform", "architecture", "bitness"])
        .then((values) => {
          if (!active) return;
          setInfo(
            buildDeviceInfo(
              ua,
              values.platform,
              values.architecture,
              values.bitness
            )
          );
        })
        .catch(() => {
          // Keep UA fallback silently
        });
    }

    return () => {
      active = false;
    };
  }, []);

  return info;
}

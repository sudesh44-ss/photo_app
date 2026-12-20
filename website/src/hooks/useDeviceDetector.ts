"use client";

import { useSyncExternalStore } from "react";
import type { AbiVariant } from "@/data/releases";

export type DevicePlatform = "android" | "desktop" | "ios" | "chromebook";

export interface DeviceInfo {
  platform: DevicePlatform;
  recommendedAbi: AbiVariant;
  deviceLabel: string;
  isMobile: boolean;
  ready: boolean;
}

const SERVER_SNAPSHOT: DeviceInfo = {
  platform: "desktop",
  recommendedAbi: "arm64-v8a",
  deviceLabel: "Desktop PC",
  isMobile: false,
  ready: false,
};

let cachedUa: string | null = null;
let cachedInfo: DeviceInfo = SERVER_SNAPSHOT;

function detectFromUserAgent(ua: string): DeviceInfo {
  if (ua === cachedUa) return cachedInfo;

  const lowerUa = ua.toLowerCase();
  let result: DeviceInfo;

  if (/android/i.test(ua)) {
    let abi: AbiVariant = "arm64-v8a";
    let label = "Android Phone (64-bit)";

    if (lowerUa.includes("x86_64") || lowerUa.includes("amd64")) {
      abi = "x86_64";
      label = "Android Tablet / x86_64";
    } else if (
      lowerUa.includes("i686") ||
      (lowerUa.includes("x86") && !lowerUa.includes("arm"))
    ) {
      abi = "x86";
      label = "Android x86 Device";
    } else if (
      lowerUa.includes("armeabi-v7a") ||
      lowerUa.includes("armv7l")
    ) {
      abi = "armeabi-v7a";
      label = "Android (32-bit ARMv7)";
    }

    result = {
      platform: "android",
      recommendedAbi: abi,
      deviceLabel: label,
      isMobile: true,
      ready: true,
    };
  } else if (/cros/i.test(ua)) {
    result = {
      platform: "chromebook",
      recommendedAbi: "x86_64",
      deviceLabel: "Chromebook (Android Container)",
      isMobile: false,
      ready: true,
    };
  } else if (/iphone|ipad|ipod/i.test(ua)) {
    result = {
      platform: "ios",
      recommendedAbi: "arm64-v8a",
      deviceLabel: "iOS / iPadOS (Android APK Preview)",
      isMobile: true,
      ready: true,
    };
  } else {
    result = {
      platform: "desktop",
      recommendedAbi: "arm64-v8a",
      deviceLabel: "Desktop PC",
      isMobile: false,
      ready: true,
    };
  }

  cachedUa = ua;
  cachedInfo = result;
  return result;
}

const subscribeNoop = () => () => {};
const getClientSnapshot = (): DeviceInfo =>
  detectFromUserAgent(typeof navigator !== "undefined" ? navigator.userAgent : "");
const getServerSnapshot = (): DeviceInfo => SERVER_SNAPSHOT;

export function useDeviceDetector(): DeviceInfo {
  return useSyncExternalStore(
    subscribeNoop,
    getClientSnapshot,
    getServerSnapshot
  );
}

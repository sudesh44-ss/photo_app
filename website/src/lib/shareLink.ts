export const SHARE_APP_LINK_ORIGIN = "https://glimpse.sudeshcreation.shop";
export const SHARE_APP_LINK_PREFIX = "/s/";
export const DEFAULT_SHARE_TTL_SECONDS = 300;

export interface EphemeralShareLink {
  sessionId: string;
  secretToken: string;
  expiresAtEpochSec: number;
  url: string;
}

export type ParsedShareLinkState =
  | {
      status: "valid";
      sessionId: string;
      secretToken: string;
      expiresAtEpochSec: number;
      remainingSeconds: number;
      deepLinkUrl: string;
    }
  | {
      status: "expired";
      sessionId: string;
    }
  | {
      status: "invalid";
      reason: string;
    };

function randomBase64Url(byteCount: number): string {
  const bytes = new Uint8Array(byteCount);
  if (typeof crypto !== "undefined" && typeof crypto.getRandomValues === "function") {
    crypto.getRandomValues(bytes);
  } else {
    for (let i = 0; i < bytes.length; i++) {
      bytes[i] = Math.floor(Math.random() * 256);
    }
  }
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

/**
 * Single centralized generator for unique, ephemeral, recipient-only HTTPS App Links.
 * The `#k=<secretToken>` fragment stays client-side and is never sent to server logs.
 */
export function createShareLink(ttlSeconds = DEFAULT_SHARE_TTL_SECONDS): EphemeralShareLink {
  const safeTtl = Math.max(30, Math.floor(ttlSeconds));
  const sessionId = randomBase64Url(16); // 128-bit unique session ID
  const secretToken = randomBase64Url(32); // 256-bit secret token
  const expiresAtEpochSec = Math.floor(Date.now() / 1000) + safeTtl;
  const url = `${SHARE_APP_LINK_ORIGIN}${SHARE_APP_LINK_PREFIX}${sessionId}?exp=${expiresAtEpochSec}#k=${secretToken}`;
  return { sessionId, secretToken, expiresAtEpochSec, url };
}

export function buildAppLaunchDeepLink(
  sessionId: string,
  expiresAtEpochSec: number,
  secretToken: string
): string {
  return `intent://nearby?id=${encodeURIComponent(sessionId)}&exp=${expiresAtEpochSec}#k=${encodeURIComponent(secretToken)};scheme=glimpse;package=com.example.photo;end`;
}

export function parseCurrentWindowShareLink(): ParsedShareLinkState {
  if (typeof window === "undefined") {
    return { status: "invalid", reason: "Waiting for browser context." };
  }
  const { pathname, search, hash } = window.location;
  const params = new URLSearchParams(search);
  const pathSession = pathname.startsWith(SHARE_APP_LINK_PREFIX)
    ? pathname.slice(SHARE_APP_LINK_PREFIX.length).replace(/\/+$/, "")
    : "";
  const sessionId = (pathSession || params.get("id") || "").trim();
  if (!sessionId) {
    return { status: "invalid", reason: "Missing session ID." };
  }

  const expSec = Number(params.get("exp"));
  if (!Number.isFinite(expSec) || expSec <= 0) {
    return { status: "invalid", reason: "Missing expiry timestamp." };
  }

  const hashParams = new URLSearchParams(hash.startsWith("#") ? hash.slice(1) : hash);
  const secretToken = (hashParams.get("k") || "").trim();
  if (!secretToken) {
    return { status: "invalid", reason: "Missing secret key fragment (#k=)." };
  }

  const remainingSeconds = Math.floor(expSec - Date.now() / 1000);
  if (remainingSeconds <= 0) {
    return { status: "expired", sessionId };
  }

  return {
    status: "valid",
    sessionId,
    secretToken,
    expiresAtEpochSec: expSec,
    remainingSeconds,
    deepLinkUrl: buildAppLaunchDeepLink(sessionId, expSec, secretToken),
  };
}

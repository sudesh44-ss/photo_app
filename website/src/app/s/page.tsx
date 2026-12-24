import type { Metadata } from "next";
import { ShareFallbackContent } from "@/components/ShareFallbackContent";

export const metadata: Metadata = {
  title: "Private Share Link — Glimpse",
  description: "Open a temporary, recipient-only Glimpse share link on Android or download the Glimpse APK.",
};

export default function ShareFallbackPage() {
  return <ShareFallbackContent />;
}

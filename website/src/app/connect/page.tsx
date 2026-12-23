import type { Metadata } from "next";
import { ConnectContent } from "@/components/ConnectContent";

export const metadata: Metadata = {
  title: "Connect & Community — Glimpse",
  description:
    "Official website, GitHub, email support, and social channels for Glimpse.",
};

export default function ConnectPage() {
  return <ConnectContent />;
}

import type { ReactNode } from "react";
import { FeaturesDocsShell } from "@/components/FeaturesDocsShell";

export default function FeaturesLayout({ children }: { children: ReactNode }) {
  return <FeaturesDocsShell>{children}</FeaturesDocsShell>;
}

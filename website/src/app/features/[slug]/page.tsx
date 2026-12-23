import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { GLIMPSE_FEATURES } from "@/data/features";
import styles from "@/components/LegalPage.module.css";

export function generateStaticParams() {
  return GLIMPSE_FEATURES.map((f) => ({ slug: f.id }));
}

export async function generateMetadata({
  params,
}: {
  params: Promise<{ slug: string }>;
}): Promise<Metadata> {
  const { slug } = await params;
  const feature = GLIMPSE_FEATURES.find((f) => f.id === slug);
  if (!feature) return { title: "Feature — Glimpse" };
  return {
    title: `${feature.title} — Glimpse Features`,
    description: feature.summary,
  };
}

export default async function FeatureDetailPage({
  params,
}: {
  params: Promise<{ slug: string }>;
}) {
  const { slug } = await params;
  const idx = GLIMPSE_FEATURES.findIndex((f) => f.id === slug);
  if (idx === -1) notFound();

  const feature = GLIMPSE_FEATURES[idx];
  const prev = idx > 0 ? GLIMPSE_FEATURES[idx - 1] : null;
  const next = idx < GLIMPSE_FEATURES.length - 1 ? GLIMPSE_FEATURES[idx + 1] : null;

  return (
    <article>
      <div className={styles.eyebrowRow}>
        <span className={styles.badge}>{feature.category}</span>
        <span className={`${styles.badge} ${styles.badgeMint}`}>{feature.badge}</span>
      </div>

      <h1 className={styles.title}>{feature.title}</h1>
      <p className={styles.lead}>{feature.summary}</p>

      <div className={styles.previewWrap}>
        <div className={styles.previewCard}>
          {feature.image ? (
            <img
              src={feature.image}
              alt={feature.imageCaption || `${feature.title} preview`}
              className={styles.previewImage}
            />
          ) : (
            <div className={styles.previewPlaceholder}>
              <svg
                width="28"
                height="28"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="1.6"
                strokeLinecap="round"
                strokeLinejoin="round"
                aria-hidden="true"
                style={{ opacity: 0.55 }}
              >
                <rect x="3" y="4" width="18" height="16" rx="3" />
                <circle cx="9" cy="10" r="1.75" />
                <path d="m21 16-5-5-8 8" />
              </svg>
              <span>Preview image coming soon</span>
            </div>
          )}
        </div>
        {feature.imageCaption && (
          <p className={styles.previewCaption}>{feature.imageCaption}</p>
        )}
      </div>

      <div className={styles.cardStack}>
        <section className={styles.card}>
          <h2 className={styles.sectionTitle} style={{ fontSize: "1.35rem", marginBottom: "12px" }}>
            What it is
          </h2>
          <p className={styles.bodyText}>{feature.whatItIs}</p>
        </section>

        <section className={styles.card}>
          <h2 className={styles.sectionTitle} style={{ fontSize: "1.35rem", marginBottom: "12px" }}>
            How it works
          </h2>
          <ul className={styles.list} style={{ gap: "10px" }}>
            {feature.howItWorks.map((item) => (
              <li key={item}>{item}</li>
            ))}
          </ul>
        </section>

        <section className={styles.card}>
          <h2 className={styles.sectionTitle} style={{ fontSize: "1.35rem", marginBottom: "12px" }}>
            How you can use it
          </h2>
          <ul className={styles.list} style={{ gap: "10px" }}>
            {feature.howToUse.map((item) => (
              <li key={item}>{item}</li>
            ))}
          </ul>
        </section>
      </div>

      <nav
        aria-label="Feature pagination"
        style={{
          marginTop: "32px",
          paddingTop: "20px",
          borderTop: "1px solid var(--hairline)",
          display: "flex",
          flexWrap: "wrap",
          justifyContent: "space-between",
          gap: "12px",
        }}
      >
        {prev ? (
          <Link
            href={`/features/${prev.id}`}
            style={{
              textDecoration: "none",
              color: "var(--text-secondary)",
              fontSize: "0.86rem",
              fontWeight: 600,
            }}
          >
            ← {prev.title}
          </Link>
        ) : (
          <Link
            href="/features"
            style={{
              textDecoration: "none",
              color: "var(--text-secondary)",
              fontSize: "0.86rem",
              fontWeight: 600,
            }}
          >
            ← Overview
          </Link>
        )}

        {next && (
          <Link
            href={`/features/${next.id}`}
            style={{
              textDecoration: "none",
              color: "var(--accent-clay)",
              fontSize: "0.86rem",
              fontWeight: 600,
            }}
          >
            {next.title} →
          </Link>
        )}
      </nav>
    </article>
  );
}

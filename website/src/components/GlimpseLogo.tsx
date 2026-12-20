import { useId } from "react";

interface GlimpseLogoProps {
  size?: number;
  className?: string;
}

/**
 * Glimpse overlapping frosted glass rounded-square + 4-point star emblem.
 * Matches the app icon design (sky blue -> periwinkle -> indigo translucent panes).
 */
export function GlimpseLogo({ size = 36, className }: GlimpseLogoProps) {
  const uid = useId().replace(/:/g, "");
  const backGradId = `glimpse-back-${uid}`;
  const frontGradId = `glimpse-front-${uid}`;
  const shineGradId = `glimpse-shine-${uid}`;

  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 120 120"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      className={className}
      aria-hidden="true"
    >
      <defs>
        <linearGradient id={backGradId} x1="16" y1="14" x2="104" y2="108" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#99D5FF" stopOpacity="0.92" />
          <stop offset="55%" stopColor="#6B8CFF" stopOpacity="0.88" />
          <stop offset="100%" stopColor="#4364F7" stopOpacity="0.95" />
        </linearGradient>
        <linearGradient id={frontGradId} x1="22" y1="16" x2="96" y2="106" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#C4E5FF" stopOpacity="0.86" />
          <stop offset="50%" stopColor="#8DB3FF" stopOpacity="0.72" />
          <stop offset="100%" stopColor="#5C7CFA" stopOpacity="0.82" />
        </linearGradient>
        <linearGradient id={shineGradId} x1="20" y1="14" x2="100" y2="106" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#FFFFFF" stopOpacity="0.65" />
          <stop offset="45%" stopColor="#FFFFFF" stopOpacity="0.14" />
          <stop offset="100%" stopColor="#FFFFFF" stopOpacity="0.32" />
        </linearGradient>
      </defs>

      {/* Back tilted frosted rounded pane */}
      <g transform="rotate(-10 60 60)">
        <rect
          x="21"
          y="16"
          width="78"
          height="88"
          rx="16"
          fill={`url(#${backGradId})`}
        />
      </g>

      {/* Front counter-tilted translucent glass pane */}
      <g transform="rotate(9 60 60)">
        <rect
          x="21"
          y="16"
          width="78"
          height="88"
          rx="16"
          fill={`url(#${frontGradId})`}
          stroke={`url(#${shineGradId})`}
          strokeWidth="1.6"
        />
      </g>

      {/* Crisp 4-point star emblem cutout */}
      <path
        d="M60 32 C62.1 50.5 69.5 57.9 88 60 C69.5 62.1 62.1 69.5 60 88 C57.9 69.5 50.5 62.1 32 60 C50.5 57.9 57.9 50.5 60 32 Z"
        fill="#0B1324"
      />
    </svg>
  );
}

/**
 * Minimal, dependency-free QR Code generator (Byte mode, ECC Level L, Versions 1-6).
 * Generates a square boolean matrix (true = dark module) scannable by mobile cameras.
 */

const GF_EXP = new Uint8Array(512);
const GF_LOG = new Uint8Array(256);

(() => {
  let x = 1;
  for (let i = 0; i < 255; i++) {
    GF_EXP[i] = x;
    GF_LOG[x] = i;
    x <<= 1;
    if (x & 0x100) x ^= 0x11d;
  }
  for (let i = 255; i < 512; i++) {
    GF_EXP[i] = GF_EXP[i - 255];
  }
})();

function gfMul(a: number, b: number): number {
  if (a === 0 || b === 0) return 0;
  return GF_EXP[GF_LOG[a] + GF_LOG[b]];
}

function rsGeneratorPoly(degree: number): Uint8Array {
  let poly: Uint8Array = new Uint8Array([1]);
  for (let i = 0; i < degree; i++) {
    const next = new Uint8Array(poly.length + 1);
    const factor = GF_EXP[i];
    for (let j = 0; j < poly.length; j++) {
      next[j] ^= poly[j];
      next[j + 1] ^= gfMul(poly[j], factor);
    }
    poly = next;
  }
  return poly;
}

function rsEncode(data: Uint8Array, ecCount: number): Uint8Array {
  const gen = rsGeneratorPoly(ecCount);
  const res = new Uint8Array(data.length + ecCount);
  res.set(data);
  for (let i = 0; i < data.length; i++) {
    const coef = res[i];
    if (coef !== 0) {
      for (let j = 0; j < gen.length; j++) {
        res[i + j] ^= gfMul(gen[j], coef);
      }
    }
  }
  return res.slice(data.length);
}

interface VersionSpec {
  version: number;
  size: number;
  dataCodewords: number;
  ecCodewords: number;
  blocks: number;
  alignmentCenters: number[];
}

// ECC Level L specifications for Versions 1..8 (covers URLs up to ~192 UTF-8 bytes)
const VERSION_SPECS: readonly VersionSpec[] = [
  { version: 1, size: 21, dataCodewords: 19, ecCodewords: 7, blocks: 1, alignmentCenters: [] },
  { version: 2, size: 25, dataCodewords: 34, ecCodewords: 10, blocks: 1, alignmentCenters: [6, 18] },
  { version: 3, size: 29, dataCodewords: 55, ecCodewords: 15, blocks: 1, alignmentCenters: [6, 22] },
  { version: 4, size: 33, dataCodewords: 80, ecCodewords: 20, blocks: 1, alignmentCenters: [6, 26] },
  { version: 5, size: 37, dataCodewords: 108, ecCodewords: 26, blocks: 1, alignmentCenters: [6, 30] },
  { version: 6, size: 41, dataCodewords: 136, ecCodewords: 18, blocks: 2, alignmentCenters: [6, 34] },
  { version: 7, size: 45, dataCodewords: 156, ecCodewords: 20, blocks: 2, alignmentCenters: [6, 22, 38] },
  { version: 8, size: 49, dataCodewords: 194, ecCodewords: 24, blocks: 2, alignmentCenters: [6, 24, 42] },
];

// Precomputed BCH(15, 5) format strings for ECC Level L (01) and masks 0..7, XORed with 0x5412
const FORMAT_INFO_L: readonly number[] = [
  0x77c4, 0x72f3, 0x7daa, 0x789d, 0x662f, 0x6318, 0x6c41, 0x6976,
];

function computeVersionInfo(version: number): number {
  let d = version << 12;
  const poly = 0x1f25;
  for (let i = 17; i >= 12; i--) {
    if ((d >> i) & 1) d ^= poly << (i - 12);
  }
  return (version << 12) | d;
}

function encodeDataBits(bytes: Uint8Array, spec: VersionSpec): Uint8Array {
  const bits: number[] = [];
  const pushBits = (val: number, len: number) => {
    for (let i = len - 1; i >= 0; i--) {
      bits.push((val >> i) & 1);
    }
  };

  // Byte mode indicator (0100) + 8-bit character count (for versions 1-9)
  pushBits(0b0100, 4);
  pushBits(bytes.length, 8);
  for (const b of bytes) pushBits(b, 8);

  const maxBits = spec.dataCodewords * 8;
  const terminatorLen = Math.min(4, maxBits - bits.length);
  pushBits(0, terminatorLen);

  while (bits.length % 8 !== 0) bits.push(0);

  const codewords = new Uint8Array(spec.dataCodewords);
  for (let i = 0; i < bits.length / 8; i++) {
    let val = 0;
    for (let b = 0; b < 8; b++) val = (val << 1) | bits[i * 8 + b];
    codewords[i] = val;
  }

  const padBytes = [0xec, 0x11];
  for (let i = bits.length / 8, p = 0; i < spec.dataCodewords; i++, p++) {
    codewords[i] = padBytes[p & 1];
  }

  // Split into equal blocks (Versions 1..8 Level L all have equal block sizes)
  const blockLen = Math.floor(spec.dataCodewords / spec.blocks);
  const dataBlocks: Uint8Array[] = [];
  const ecBlocks: Uint8Array[] = [];
  for (let b = 0; b < spec.blocks; b++) {
    const slice = codewords.slice(b * blockLen, (b + 1) * blockLen);
    dataBlocks.push(slice);
    ecBlocks.push(rsEncode(slice, spec.ecCodewords));
  }

  const interleaved: number[] = [];
  for (let i = 0; i < blockLen; i++) {
    for (const blk of dataBlocks) interleaved.push(blk[i]);
  }
  for (let i = 0; i < spec.ecCodewords; i++) {
    for (const blk of ecBlocks) interleaved.push(blk[i]);
  }
  return new Uint8Array(interleaved);
}

function buildMatrix(spec: VersionSpec, stream: Uint8Array): boolean[][] {
  const n = spec.size;
  const grid: (boolean | null)[][] = Array.from({ length: n }, () =>
    Array<boolean | null>(n).fill(null)
  );
  const reserved: boolean[][] = Array.from({ length: n }, () =>
    Array<boolean>(n).fill(false)
  );

  const setModule = (r: number, c: number, dark: boolean, isReserved = true) => {
    if (r < 0 || r >= n || c < 0 || c >= n) return;
    grid[r][c] = dark;
    if (isReserved) reserved[r][c] = true;
  };

  const placeFinder = (top: number, left: number) => {
    for (let dr = -1; dr <= 7; dr++) {
      for (let dc = -1; dc <= 7; dc++) {
        const r = top + dr;
        const c = left + dc;
        if (r < 0 || r >= n || c < 0 || c >= n) continue;
        const inBorder = dr === 0 || dr === 6 || dc === 0 || dc === 6;
        const inCore = dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4;
        const outside = dr === -1 || dr === 7 || dc === -1 || dc === 7;
        setModule(r, c, !outside && (inBorder || inCore));
      }
    }
  };

  placeFinder(0, 0);
  placeFinder(0, n - 7);
  placeFinder(n - 7, 0);

  // Timing patterns
  for (let i = 8; i < n - 8; i++) {
    setModule(6, i, i % 2 === 0);
    setModule(i, 6, i % 2 === 0);
  }

  // Alignment patterns
  const centers = spec.alignmentCenters;
  for (const rCenter of centers) {
    for (const cCenter of centers) {
      if (reserved[rCenter][cCenter]) continue;
      for (let dr = -2; dr <= 2; dr++) {
        for (let dc = -2; dc <= 2; dc++) {
          const dark =
            Math.max(Math.abs(dr), Math.abs(dc)) === 2 ||
            (dr === 0 && dc === 0);
          setModule(rCenter + dr, cCenter + dc, dark);
        }
      }
    }
  }

  // Dark module
  setModule(n - 8, 8, true);

  // Reserve format info cells
  for (let i = 0; i < 9; i++) {
    if (!reserved[8][i]) reserved[8][i] = true;
    if (!reserved[i][8]) reserved[i][8] = true;
  }
  for (let i = 0; i < 8; i++) {
    reserved[8][n - 1 - i] = true;
    reserved[n - 1 - i][8] = true;
  }

  // Reserve & write version info for version >= 7
  if (spec.version >= 7) {
    const vInfo = computeVersionInfo(spec.version);
    for (let i = 0; i < 18; i++) {
      const bit = ((vInfo >> i) & 1) === 1;
      const r = Math.floor(i / 3);
      const c = n - 11 + (i % 3);
      setModule(r, c, bit);
      setModule(c, r, bit);
    }
  }

  // Place data bits in zig-zag
  let bitIdx = 0;
  const totalBits = stream.length * 8;
  let upward = true;
  for (let rightCol = n - 1; rightCol >= 1; rightCol -= 2) {
    if (rightCol === 6) rightCol = 5;
    for (let step = 0; step < n; step++) {
      const r = upward ? n - 1 - step : step;
      for (let offset = 0; offset < 2; offset++) {
        const c = rightCol - offset;
        if (reserved[r][c]) continue;
        let dark = false;
        if (bitIdx < totalBits) {
          const byte = stream[bitIdx >> 3];
          dark = ((byte >> (7 - (bitIdx & 7))) & 1) === 1;
          bitIdx++;
        }
        grid[r][c] = dark;
      }
    }
    upward = !upward;
  }

  // Evaluate mask 0..7 and choose lowest penalty
  const maskFns: ((r: number, c: number) => boolean)[] = [
    (r, c) => (r + c) % 2 === 0,
    (r) => r % 2 === 0,
    (_r, c) => c % 3 === 0,
    (r, c) => (r + c) % 3 === 0,
    (r, c) => (Math.floor(r / 2) + Math.floor(c / 3)) % 2 === 0,
    (r, c) => ((r * c) % 2) + ((r * c) % 3) === 0,
    (r, c) => (((r * c) % 2) + ((r * c) % 3)) % 2 === 0,
    (r, c) => (((r + c) % 2) + ((r * c) % 3)) % 2 === 0,
  ];

  let bestMatrix: boolean[][] = [];
  let bestPenalty = Number.POSITIVE_INFINITY;

  for (let m = 0; m < 8; m++) {
    const candidate = grid.map((row, r) =>
      row.map((cell, c) => {
        const val = Boolean(cell);
        return reserved[r][c] ? val : maskFns[m](r, c) ? !val : val;
      })
    );

    // Apply format info for mask m
    const fmt = FORMAT_INFO_L[m];
    const fmtBits = Array.from({ length: 15 }, (_, i) => ((fmt >> (14 - i)) & 1) === 1);
    const tlCoords: [number, number][] = [
      [8, 0], [8, 1], [8, 2], [8, 3], [8, 4], [8, 5], [8, 7], [8, 8],
      [7, 8], [5, 8], [4, 8], [3, 8], [2, 8], [1, 8], [0, 8],
    ];
    for (let i = 0; i < 15; i++) {
      const [r1, c1] = tlCoords[i];
      candidate[r1][c1] = fmtBits[i];
      if (i < 8) {
        candidate[n - 1 - i][8] = fmtBits[i];
      } else {
        candidate[8][n - 15 + i] = fmtBits[i];
      }
    }

    const penalty = scorePenalty(candidate, n);
    if (penalty < bestPenalty) {
      bestPenalty = penalty;
      bestMatrix = candidate;
    }
  }

  return bestMatrix;
}

function scorePenalty(mat: boolean[][], n: number): number {
  let score = 0;
  // Rule 1: 5+ consecutive same-color modules
  for (let r = 0; r < n; r++) {
    let run = 1;
    for (let c = 1; c < n; c++) {
      if (mat[r][c] === mat[r][c - 1]) {
        run++;
        if (run === 5) score += 3;
        else if (run > 5) score += 1;
      } else {
        run = 1;
      }
    }
  }
  for (let c = 0; c < n; c++) {
    let run = 1;
    for (let r = 1; r < n; r++) {
      if (mat[r][c] === mat[r - 1][c]) {
        run++;
        if (run === 5) score += 3;
        else if (run > 5) score += 1;
      } else {
        run = 1;
      }
    }
  }
  // Rule 2: 2x2 blocks
  for (let r = 0; r < n - 1; r++) {
    for (let c = 0; c < n - 1; c++) {
      const v = mat[r][c];
      if (mat[r][c + 1] === v && mat[r + 1][c] === v && mat[r + 1][c + 1] === v) {
        score += 3;
      }
    }
  }
  return score;
}

export function generateQrMatrix(text: string): boolean[][] {
  const bytes = new TextEncoder().encode(text);
  // 2 bytes overhead (mode + count) -> total data bytes must fit dataCodewords
  const spec =
    VERSION_SPECS.find((v) => bytes.length + 2 <= v.dataCodewords) ??
    VERSION_SPECS[VERSION_SPECS.length - 1];
  const clamped =
    bytes.length + 2 <= spec.dataCodewords
      ? bytes
      : bytes.slice(0, spec.dataCodewords - 2);
  const stream = encodeDataBits(clamped, spec);
  return buildMatrix(spec, stream);
}

import type { ReactNode } from 'react'
import { productType } from '../lib/sku'

const CASE = '#0f2126'
const CAP = '#e6ecec'
const MODIFIER = '#a9bcbd'
const ACCENT = '#f6c945'

const U = 20 // one key unit

interface Key {
  x: number
  y: number
  width: number
  fill: string
}

/** Lays out one row of keycaps. Negative numbers are gaps; all sizes are in key units. */
function row(y: number, sizes: number[], from = 0): Key[] {
  let x = from
  const keys: Key[] = []
  for (const size of sizes) {
    if (size > 0) {
      keys.push({ x, y, width: size, fill: size === 1 || size > 6 ? CAP : MODIFIER })
    }
    x += Math.abs(size)
  }
  return keys
}

const ones = (count: number) => Array<number>(count).fill(1)

// An 87-key (tenkeyless) board.
const keys: Key[] = [
  { x: 0, y: 0, width: 1, fill: ACCENT },
  ...row(0, [...ones(4), -0.5, ...ones(4), -0.5, ...ones(4)], 2),
  ...row(1.25, [...ones(13), 2]),
  ...row(2.25, [1.5, ...ones(12), 1.5]),
  ...row(3.25, [1.75, ...ones(11)]),
  { x: 12.75, y: 3.25, width: 2.25, fill: ACCENT },
  ...row(4.25, [2.25, ...ones(10), 2.75]),
  ...row(5.25, [1.25, 1.25, 1.25, 6.25, 1.25, 1.25, 1.25, 1.25]),
  ...[0, 1.25, 2.25].flatMap((y) => row(y, ones(3), 15.25)),
  ...row(4.25, [1], 16.25),
  ...row(5.25, ones(3), 15.25),
]

const keyboard = (
  <svg viewBox="0 0 389 149">
    <rect width="389" height="149" rx="10" fill={CASE} />
    {keys.map((key) => (
      <rect
        key={`${key.x}:${key.y}`}
        x={12 + key.x * U + 1}
        y={12 + key.y * U + 1}
        width={key.width * U - 2}
        height={U - 2}
        rx="3"
        fill={key.fill}
      />
    ))}
  </svg>
)

const mouse = (
  <svg viewBox="0 0 90 149">
    <path d="M45 4c25 0 38 18 38 46v45c0 30-15 50-38 50S7 125 7 95V50C7 22 20 4 45 4z" fill={CAP} />
    <path d="M45 4v52M7 62c12-5 26-6 38-6s26 1 38 6" fill="none" stroke={MODIFIER} strokeWidth="2.5" />
    <rect x="39" y="22" width="12" height="26" rx="6" fill={CASE} />
    <rect x="42" y="27" width="6" height="11" rx="3" fill={ACCENT} />
  </svg>
)

const monitor = (
  <svg viewBox="0 0 300 200">
    <path d="M128 164h44l5 26h-54z" fill={MODIFIER} />
    <rect x="98" y="187" width="104" height="8" rx="4" fill={CAP} />
    <rect width="300" height="170" rx="8" fill={CASE} />
    <rect x="7" y="7" width="286" height="150" rx="3" fill="#cfe0dd" />
    <path d="M7 157V112l70-42 62 40 74-58 80 50v55z" fill="#5f9a94" />
    <path d="M7 157v-18l84-29 80 26 62-20 60 18v23z" fill="#2c6b70" />
    <circle cx="76" cy="42" r="14" fill={ACCENT} />
  </svg>
)

const headset = (
  <svg viewBox="0 0 170 170">
    <path d="M28 98V80a57 57 0 0 1 114 0v18" fill="none" stroke={CASE} strokeWidth="13" strokeLinecap="round" />
    <path d="M42 45a57 57 0 0 1 86 0" fill="none" stroke={CAP} strokeWidth="13" strokeLinecap="round" />
    <path d="M136 132c0 20-18 27-40 27" fill="none" stroke={CASE} strokeWidth="5" strokeLinecap="round" />
    <rect x="78" y="151" width="24" height="14" rx="7" fill={ACCENT} />
    <rect x="12" y="84" width="34" height="58" rx="15" fill={CAP} />
    <rect x="124" y="84" width="34" height="58" rx="15" fill={CAP} />
    <rect x="38" y="90" width="13" height="46" rx="6" fill={MODIFIER} />
    <rect x="119" y="90" width="13" height="46" rx="6" fill={MODIFIER} />
  </svg>
)

const parcel = (
  <svg viewBox="0 0 160 140">
    <path d="M10 36h140v90a8 8 0 0 1-8 8H18a8 8 0 0 1-8-8z" fill={MODIFIER} />
    <path d="M24 8h112l14 30H10z" fill={CAP} />
    <path d="M68 8h24l4 30v26H64V38z" fill={ACCENT} />
  </svg>
)

// By product type. Anything unknown is shown as a parcel.
const artByType: Record<string, ReactNode> = { KB: keyboard, MS: mouse, MN: monitor, HS: headset }

/** Decorative: the product name is always next to it. */
export function ProductArt({ sku, className }: { sku: string; className?: string }) {
  return (
    <div className={className} aria-hidden="true">
      {artByType[productType(sku)] ?? parcel}
    </div>
  )
}

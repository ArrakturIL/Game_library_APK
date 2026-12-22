/*
 * Внутренний контур колбы на рисунке (hourglass_empty.webp, 246×455 единиц): две одинаковые половины,
 * поэтому он снят один раз, от горлышка до дна. Числа из SandShape.kt.
 */
export const GLASS_W = 246
export const GLASS_H = 455
export const GLASS_CX = GLASS_W / 2
export const GLASS_NECK = GLASS_H / 2
/** От горлышка до дна колбы. */
export const GLASS_DEEP = 164

const PROFILE: readonly (readonly [number, number])[] = [
  [0, 4.4], [3, 4.8], [8, 8], [17, 16], [29, 29], [43, 44], [59, 57], [77, 66], [97, 70], [115, 70],
  [129, 67], [138, 63], [148, 57], [154, 51], [158, 46], [161, 38], [163, 24], [GLASS_DEEP, 8],
]

/** Полуширина колбы изнутри на высоте [at] рисунка: одна гладкая кривая через снятые точки. */
export function glassHalfWidth(at: number): number {
  const y = Math.abs(at - GLASS_NECK)
  if (y >= GLASS_DEEP) return 0
  const i = Math.max(1, PROFILE.findIndex(([d]) => d >= y))
  const [y0, w0] = PROFILE[i - 1]
  const [y1, w1] = PROFILE[i]
  const lean = (k: number) => {
    const a = PROFILE[Math.max(0, k - 1)]
    const b = PROFILE[Math.min(PROFILE.length - 1, k + 1)]
    return (b[1] - a[1]) / (b[0] - a[0])
  }
  const span = y1 - y0
  const t = Math.min(1, Math.max(0, (y - y0) / span))
  const t2 = t * t
  const t3 = t2 * t
  return Math.max(0, (2 * t3 - 3 * t2 + 1) * w0 + (t3 - 2 * t2 + t) * span * lean(i - 1) + (3 * t2 - 2 * t3) * w1 + (t3 - t2) * span * lean(i))
}

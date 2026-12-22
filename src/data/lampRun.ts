/**
 * Ход лампы вокруг [n] миплов как одной тяжёлой вещи, которую толкнули (LampRun.kt): сама замедляется, замирает чуть
 * дальше выбранного или чуть не доходя, висит и качается обратно. Места считаются по кругу, 0 — с которого начали.
 * [winner] — место по кругу, [laps] — полных кругов до него, [miss] — где повиснет, в местах от выбранного.
 */
const SWING = 1.35

export class LampRun {
  readonly n: number
  readonly length: number
  private end: number
  private roll: number
  private miss: number

  constructor(n: number, winner: number, laps: number, miss: number) {
    this.n = n
    this.miss = miss
    this.end = laps * n + winner
    this.roll = 1.5 + 0.16 * Math.min(18, this.end)
    this.length = this.roll + SWING
  }

  /** Место на [t]-й секунде: растёт дальше [n], пока лампа кружит. */
  at(t: number): number {
    if (this.n < 2) return 0
    const { end, miss, roll } = this
    if (t < roll) return (end + miss) * (1 - Math.min(1, Math.max(0, 1 - t / roll)) ** 2.6)
    const s = t - roll
    if (s >= SWING) return end
    // Обратно к выбранному: сначала медленно, чуть дальше, чем надо, и замирает.
    return end + miss * Math.exp(-3.4 * s) * (Math.cos(4.6 * s) + 0.74 * Math.sin(4.6 * s)) * (1 - (s / SWING) ** 4)
  }
  nearest(t: number): number {
    return ((Math.floor(this.at(t) + 0.5) % this.n) + this.n) % this.n
  }
  /** Мест в секунду. */
  speed(t: number): number {
    return (this.at(t + 0.02) - this.at(t)) / 0.02
  }
}

export interface Point { x: number; y: number }
const mod = (a: number, n: number) => ((a % n) + n) % n

/** Путь лампы через [stops], один за другим и снова по кругу, без углов. */
export function lampWay(stops: readonly Point[], place: number): Point {
  const n = stops.length
  if (!n) return { x: 0, y: 0 }
  if (n === 1) return stops[0]
  const i = Math.floor(place)
  const t = place - i
  const a = stops[mod(i, n)]
  const b = stops[mod(i + 1, n)]
  if (n === 2) {
    // Между двумя — туда одной стороной, обратно другой, как лампа, которую качнули по кругу.
    const along = (1 - Math.cos(Math.PI * t)) / 2
    const side = 0.22 * Math.sin(Math.PI * t)
    const gx = b.x - a.x, gy = b.y - a.y
    return { x: a.x + gx * along - gy * side, y: a.y + gy * along + gx * side }
  }
  const p = stops[mod(i - 1, n)]
  const q = stops[mod(i + 2, n)]
  const curve = (k: 'x' | 'y') => (a[k] * 2 + (b[k] - p[k]) * t + (p[k] * 2 - a[k] * 5 + b[k] * 4 - q[k]) * t * t + (a[k] * 3 - p[k] - b[k] * 3 + q[k]) * t ** 3) * 0.5
  return { x: curve('x'), y: curve('y') }
}

/** Сколько держится каждая из 3-2-1, мс: к концу сердце бьётся чаще. */
export const COUNT_BEATS = [720, 580, 430] as const

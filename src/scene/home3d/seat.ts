/** Посадка предметов на сукно: перенос HomeWeightPlacement.kt. Предмет скользит вдоль луча зрения, пока не встанет на стол. */
import type { Draw } from './cabinet'
import type { Projection } from './projection'

const cx = (d: Draw) => d.rect.x + d.rect.w / 2
const cy = (d: Draw) => d.rect.y + d.rect.h / 2

class Felt {
  private nearY: number
  private nearZ: number
  farZ: number
  rise: number
  constructor(p: Projection, t: Draw) {
    this.nearY = p.unproject(cx(t), cy(t) + 0.12 * t.rect.h, t.z)[1]
    this.nearZ = t.z - 0.075 * t.depth
    this.farZ = t.z - 0.951 * t.depth
    this.rise = (p.unproject(cx(t), cy(t) - 0.419 * t.rect.h, t.z)[1] - this.nearY) / (this.nearZ - this.farZ)
  }
  yAt(z: number) {
    return this.nearY + this.rise * (this.nearZ - z)
  }
}

type Foot = [screenY: number, depth: number][]
const both = [-1, 1]

/** Нижние точки каждого предмета: высота на экране и глубина в долях предмета. */
const FEET: Record<string, (d: Draw) => Foot> = {
  Weight: (d) => [[347, 19, 0.39], [343, 26, 0.42], [329, 31, 0.44], [318, 29, 0.43], [310, 25, 0.41]].flatMap(([y, ry, rz]) =>
    both.map((s) => [d.rect.y + ((y + ry * s - 27) / 346) * d.rect.h, (-0.51 + rz * s) * d.depth] as [number, number])),
  Hourglass: (d) => [[329, 22, 73, -0.51], [325, 30, 88, -0.51], [314, 31, 90, -0.51], [351, 4, 8, -0.26], [347, 4, 10, -0.26], [340, 4, 12, -0.26]].flatMap(([y, rise, r, c]) =>
    both.map((s) => [d.rect.y + ((y + rise * s - 4) / 367) * d.rect.h, (c + (r / 181) * s) * d.depth] as [number, number])),
  Meeple: (d) => [[0.975, 0], [1, 0.065], [1, 0.935], [0.975, 1]].flatMap(([inset, t]) =>
    [349, 334, 324].map((y) => [d.rect.y + ((195 + (y - 195) * inset - 39 * t - 47) / 306) * d.rect.h, -0.83 * t * d.depth] as [number, number])),
  Die: (d) => DIE.map(([z, y]) => [cy(d) - y * d.rect.h, z * d.depth]),
  Played: medal,
  Owner: medal,
}

function medal(d: Draw): Foot {
  return [[0.478, -0.043], [0.5, -0.104], [0.5, -0.187], [0.483, -0.246]].map(([r, z]) => [cy(d) + r * d.rect.h, z * d.depth])
}

const DIE: [number, number][] = [
  [-0.972695, 0.014016], [-0.970957, -0.007559], [-0.962759, -0.030211], [-0.9408, -0.056827], [-0.3792, -0.498933],
  [-0.349935, -0.512641], [-0.329051, -0.512883], [-0.311489, -0.506501], [-0.290197, -0.48472], [-0.056197, -0.071323], [-0.047305, -0.03978],
]

/** Плитка возраста и карты лежат плашмя: [где перегиб, толщина, задняя глубина, наклон]. */
const SHEETS: Record<string, [number, number, number, number]> = {
  Age: [(125.75 - 1) / 310, 53 / 310, -0.995, 0.96],
  Cards: [(184.5 - 34) / 324, 11 / 324, -0.97, 0.87],
}

export function seat(p: Projection, table: Draw, d: Draw): Draw {
  const felt = new Felt(p, table)
  const sheet = SHEETS[d.node]
  if (sheet) {
    const [pivot, thick, backZ, slopeZ] = sheet
    const yFoot = d.rect.y + (pivot + thick) * d.rect.h
    const zUnit = backZ + slopeZ * pivot
    const depthAt = (z: number) => (p.unproject(cx(d), d.rect.y, z)[1] - p.unproject(cx(d), d.rect.y + d.rect.h, z)[1]) / (slopeZ * felt.rise)
    const gapAt = (z: number) => p.unproject(cx(d), yFoot, z)[1] - felt.yAt(z + zUnit * depthAt(z))
    const gap = gapAt(0)
    const slope = gapAt(1) - gap
    if (!Number.isFinite(slope) || slope <= 0.001) return d
    const z = (0.0005 - gap) / slope
    return { ...d, z, depth: depthAt(z) }
  }
  const feet = FEET[d.node]
  if (!feet) return d
  let depth = felt.farZ
  for (const [sy, dz] of feet(d)) {
    const y0 = p.unproject(cx(d), sy, 0)[1]
    const slope = p.unproject(cx(d), sy, 1)[1] - y0 + felt.rise
    if (slope > 0.001) depth = Math.max(depth, (felt.yAt(dz) - y0) / slope)
  }
  return { ...d, z: Math.min(depth, d.z) }
}

const CONTACTS: Record<string, [number, number, number]> = {
  Meeple: [1.1, 1.01, -0.46], Hourglass: [1.22, 1.13, -0.56], Weight: [1.1, 1.14, -0.54], Cards: [1.34, 1.29, -0.545],
  Age: [1.2, 1, -0.6], Played: [0.84, 0.32, -0.24], Owner: [0.84, 0.32, -0.24], Die: [1.06, 1.03, -0.835],
}
export const PROPS = Object.keys(CONTACTS)

/** Матрица (по столбцам) тёмного пятна под предметом; undefined — предмет в воздухе. */
export function contactMatrix(p: Projection, table: Draw, d: Draw): number[] | undefined {
  const c = CONTACTS[d.node]
  if (!c || (d.node === 'Die' && Math.cos(d.angle ?? 0) < 0.997)) return undefined
  const felt = new Felt(p, table)
  const left = p.unproject(d.rect.x, d.rect.y, d.z)[0]
  const right = p.unproject(d.rect.x + d.rect.w, d.rect.y, d.z)[0]
  const span = d.depth * c[1]
  const z = d.z + d.depth * c[2]
  return [(right - left) * c[0], 0, 0, 0, 0, felt.rise * span, -span, 0, 0, 1, 0, 0, (left + right) / 2, felt.yAt(z) + 0.0022, z, 1]
}

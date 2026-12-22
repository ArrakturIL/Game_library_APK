/** Посадка предметов на сукно: перенос HomeWeightPlacement.kt. Предмет скользит вдоль луча зрения, пока не встанет на стол. */
import type { Draw } from './cabinet'
import type { Projection, Vec } from './projection'

/** Края сукна в долях стола (build-home-scene.py). */
export const FELT_NEAR = 0.12
export const FELT_FAR = 0.419
export const FELT_FRONT = 0.075
export const FELT_BACK = 0.951

const cx = (d: Draw) => d.rect.x + d.rect.w / 2
const cy = (d: Draw) => d.rect.y + d.rect.h / 2

/** Сукно как плоскость в комнате. */
export class Felt {
  private nearY: number
  private nearZ: number
  farZ: number
  rise: number
  constructor(p: Projection, t: Draw) {
    this.nearY = p.unproject(cx(t), cy(t) + FELT_NEAR * t.rect.h, t.z)[1]
    this.nearZ = t.z - FELT_FRONT * t.depth
    this.farZ = t.z - FELT_BACK * t.depth
    this.rise = (p.unproject(cx(t), cy(t) - FELT_FAR * t.rect.h, t.z)[1] - this.nearY) / (this.nearZ - this.farZ)
  }
  yAt(z: number) {
    return this.nearY + this.rise * (this.nearZ - z)
  }
  /** Прямо вверх от сукна. */
  get normal(): Vec {
    const l = Math.hypot(1, this.rise)
    return [0, 1 / l, this.rise / l]
  }
  /** Высота точки над сукном. */
  above(v: Vec) {
    return (v[1] - this.yAt(v[2])) / Math.hypot(1, this.rise)
  }
  /** Точка на высоте height над сукном, которую прямо стоящая камера видит в (x, y) экрана. */
  under(p: Projection, x: number, y: number, height = 0): Vec {
    const a = this.above(p.unproject(x, y, 0)) - height
    const b = this.above(p.unproject(x, y, 1)) - height
    return p.unproject(x, y, a / (a - b))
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
  Age: [(125.75 - 1) / 310, 53 / 310, -0.995 - 0.55, 0.96],
  Cards: [(184.5 - 34) / 324, 16 / 324, -0.97 - 0.42, 0.87],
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

export const PROPS = [...Object.keys(FEET), ...Object.keys(SHEETS)]

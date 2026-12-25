/** Две лампы комнаты с настоящими тенями (HomeLight.kt, HomeShades.kt). */
import { Color, type Scene, SpotLight } from 'three'
import type { Tilt, Vec } from './projection'

const STIFFNESS = 9
const DAMPING = 5.4
const STILL = 0.004

/** Лампа тяжёлая: идёт за рукой с опозданием, плавно разгоняется и останавливается, не раскачиваясь. */
export class LampSway {
  x = 0
  y = 0
  private vx = 0
  private vy = 0
  push(v: number) {
    this.vx += v
  }
  settle(at: Tilt) {
    this.x = at.x
    this.y = at.y
    this.vx = this.vy = 0
  }
  /** false — лампа висит неподвижно, кадры больше не нужны. */
  step(at: Tilt, seconds: number): boolean {
    for (let left = Math.min(0.5, Math.max(0, seconds)); left > 0; left -= 0.008) {
      const dt = Math.min(left, 0.008)
      this.vx += (STIFFNESS * (at.x - this.x) - DAMPING * this.vx) * dt
      this.vy += (STIFFNESS * (at.y - this.y) - DAMPING * this.vy) * dt
      this.x += this.vx * dt
      this.y += this.vy * dt
    }
    if (Math.abs(at.x - this.x) + Math.abs(at.y - this.y) > STILL || Math.abs(this.vx) + Math.abs(this.vy) > STILL * 4) return true
    this.settle(at)
    return false
  }
}

function spot(color: [number, number, number], candela: number, reach: number, inner: number, outer: number, near: number) {
  const l = new SpotLight(new Color().setRGB(...color), candela, reach, outer, 1 - inner / outer, 2)
  l.castShadow = true
  l.shadow.mapSize.set(1024, 1024)
  l.shadow.camera.near = near
  return l
}

/** середина сукна: нижняя лампа всегда светит на неё */
const FELT: Vec = [0, -1.23, 0.62]

export class Lamps {
  readonly sway = new LampSway()
  /** над шкафом: карниз, полки и стойки затеняют коробки за собой */
  private over = spot([1, 0.86, 0.66], 290 / Math.PI, 16, 0.5, 1, 1)
  /** слева и низко: предметы на столе бросают длинные тени */
  private low = spot([1, 0.84, 0.62], 1750 / Math.PI, 19, 0.23, 0.34, 4)
  /** где сейчас нижняя лампа */
  at: Vec = [-7, 1.31, 4]

  constructor(scene: Scene) {
    this.over.shadow.radius = 5
    this.over.shadow.bias = -0.0006
    this.over.shadow.normalBias = 0.012
    this.low.shadow.radius = 4
    this.low.shadow.bias = -0.0004
    this.low.shadow.normalBias = 0.01
    scene.add(this.over, this.over.target, this.low, this.low.target)
    this.place()
  }

  place() {
    const { x, y } = this.sway
    // Ход лампы вдвое с лишним шире, чем в APK: на сайте тени стояли почти неподвижно (владелец, 24.12).
    this.over.position.set(0.7 - 1.6 * x, 4.1, 2.77 + 0.7 * y)
    this.over.target.position.copy(this.over.position)
    this.over.target.position.x -= 0.13
    this.over.target.position.y -= 0.82
    this.over.target.position.z -= 0.55
    this.at = [-7, 1.31 + 1.5 * y, 4 + 2 * x]
    this.low.position.set(...this.at)
    this.low.target.position.set(...FELT)
  }

  dispose() {
    this.over.dispose()
    this.low.dispose()
  }
}

/** Плоские предметы лежат так близко к сукну, что их тень то есть, то нет. Её бросает невидимый двойник ближе к лампе. */
export const SHADED = new Set(['Age', 'Cards', 'Played', 'Owner', 'Die', 'Stat_0', 'Stat_1', 'Stat_2', 'Stat_3'])
export const LIFT = 0.8
export const OPEN_LIFT = 0.22

/** Матрица m, сжатая к лампе так, что её середина ближе на lift: для лампы очертания те же. */
export function towards(lamp: Vec, m: ArrayLike<number>, lift = LIFT): number[] {
  const k = 1 - lift / Math.hypot(m[12] - lamp[0], m[13] - lamp[1], m[14] - lamp[2])
  return Array.from({ length: 16 }, (_, i) => (i % 4 === 3 ? m[i] : m[i] * k + (i >= 12 ? lamp[i % 4] * (1 - k) : 0)))
}

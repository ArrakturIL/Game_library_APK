import { GLASS_CX, GLASS_DEEP, GLASS_H, GLASS_NECK, GLASS_W, glassHalfWidth } from './sandShape'

/**
 * Песок в часах, как в APK (PartySand.kt): настоящие песчинки на сетке внутри колбы. Каждая падает по тяжести,
 * скатывается с других и ложится горкой; тяжесть поворачивается вместе с часами, и песок пересыпается вдоль стекла.
 * Горлышко пропускает ровно столько, сколько велит время. Как это выглядит, решает sandPaint.ts.
 */
export interface SandFrame {
  /** доля песка в колбе, которая сейчас сверху на экране (0…1) */
  top: number
  running: boolean
  /** часы стоят вверх дном относительно рисунка */
  upside: boolean
  /** поворот часов, градусы по часовой */
  angle: number
}

export const X0 = GLASS_CX - 72
export const Y0 = GLASS_NECK - GLASS_DEEP
export const COLS = 144
export const ROWS = 2 * GLASS_DEEP
const GRAINS = 126
/** За сколько секунд высыпается полная колба, если время остановили, и полуширина этой струи в клетках. */
const POUR = 0.7
const STREAM = 9
const DIRS: readonly (readonly [number, number])[] = [[1, 0], [1, 1], [0, 1], [-1, 1], [-1, 0], [-1, -1], [0, -1], [1, -1]]

/** «Вниз» экрана в системе самих часов. */
export function gravity(angle: number): [number, number] {
  const a = (angle * Math.PI) / 180
  return [Math.sin(a), Math.cos(a)]
}

/** Струйка под горлышком: где начинается и кончается (от горлышка) и сколько уже пробежала. */
export class SandThread {
  from = 0
  to = 0
  run = 0
  step(dt: number, flows: boolean) {
    const way = 260 * dt
    this.run = (this.run + way) % 4096
    if (flows) {
      if (this.from > 0) { this.from = 0; this.to = Math.min(this.to, way) } else this.to = Math.min(this.to + way, 160)
    } else if (this.to > 0) {
      this.from += way
      this.to = Math.min(this.to + way, 160)
      if (this.from >= this.to) { this.from = 0; this.to = 0 }
    }
  }
}

export class Sand {
  readonly grid = new Uint8Array(COLS * ROWS)
  readonly inside = new Uint8Array(COLS * ROWS)
  readonly thread = new SandThread()
  readonly total: number
  inTop = 0
  busy = false
  /** Песчинки сдвинулись с прошлого рисунка. */
  dirty = true
  private cells: Int32Array
  private orders: (Int32Array | undefined)[] = []
  private ready = false
  private sweep = false
  private quiet = 1
  private rnd: () => number

  constructor(rnd: () => number = Math.random) {
    this.rnd = rnd
    let top = 0
    let bottom = 0
    const cells: number[] = []
    for (let r = 0; r < ROWS; r++) for (let c = 0; c < COLS; c++) {
      const y = Y0 + r + 0.5
      const half = glassHalfWidth(y) - 0.6
      if (half <= 0 || Math.abs(X0 + c + 0.5 - GLASS_CX) >= half) continue
      const i = r * COLS + c
      this.inside[i] = 1
      cells.push(i)
      if (y < GLASS_NECK) top++
      else bottom++
    }
    this.cells = Int32Array.from(cells)
    this.total = Math.round(Math.min(top, bottom) * 0.62)
  }

  step(dt: number, f: SandFrame) {
    const target = Math.round(this.total * (f.upside ? 1 - f.top : f.top))
    if (!this.ready) return this.fill(f, target)
    const { grid } = this
    const [gx, gy] = gravity(f.angle)
    const k = (Math.round(Math.atan2(gy, gx) / (Math.PI / 4)) + 8) % 8
    const [px, py] = DIRS[k]
    const [ax, ay] = DIRS[(k + 1) % 8]
    const [bx, by] = DIRS[(k + 7) % 8]
    const upright = px === 0
    const before = this.inTop
    let moved = 0
    const times = Math.min(6, Math.max(1, Math.round(dt * 240)))
    for (let n = 0; n < times; n++) {
      // Слой проходим то слева направо, то обратно, иначе песок сползает в одну сторону.
      this.sweep = !this.sweep
      const order = this.order(k)
      // Сначала прямо вниз: за ушедшей песчинкой опускается весь столбик, поэтому верхний песок проседает в середине.
      for (const i of order) if (grid[i] && this.move(i, (i % COLS) + px, ((i / COLS) | 0) + py, target)) moved++
      for (const i of order) {
        if (!grid[i]) continue
        const c = i % COLS
        const r = (i / COLS) | 0
        const first = this.rnd() < 0.5
        if (this.move(i, c + (first ? ax : bx), r + (first ? ay : by), target) || this.move(i, c + (first ? bx : ax), r + (first ? by : ay), target)) moved++
        // Каждая вторая песчинка круглая и катится дальше: горка положе 45°, и на воронке никто не застревает.
        else if (upright && !(grid[i] & 1)) {
          const side = first ? 1 : -1
          if ((this.free(c + side, r) && this.move(i, c + 2 * side, r + py, target)) || (this.free(c - side, r) && this.move(i, c - 2 * side, r + py, target))) moved++
        }
      }
    }
    // Время сменили или остановили на ходу: ни одна песчинка не должна остаться не в той колбе.
    const rises = gy > 0 ? this.inTop < target : this.inTop > target
    const pours = this.inTop !== target && (!f.running || rises)
    if (pours) moved += this.pour(target, Math.max(1, Math.round((this.total * dt) / POUR)), this.order(k))
    // При долгом времени песчинка проходит раз в несколько кадров: струйка такие паузы переживает.
    this.quiet = this.inTop !== before ? 0 : this.quiet + dt
    this.thread.step(dt, (f.running || pours) && this.quiet < 0.25)
    this.busy = moved > 0 || this.thread.to > 0 || (!f.running && this.inTop !== target)
    if (moved) this.dirty = true
  }

  private free(c: number, r: number) {
    return c >= 0 && c < COLS && !!this.inside[r * COLS + c] && !this.grid[r * COLS + c]
  }

  private move(i: number, c: number, r: number, target: number): boolean {
    if (c < 0 || c >= COLS || r < 0 || r >= ROWS) return false
    const j = r * COLS + c
    if (!this.inside[j] || this.grid[j]) return false
    const fromTop = Y0 + ((i / COLS) | 0) + 0.5 < GLASS_NECK
    if (fromTop !== Y0 + r + 0.5 < GLASS_NECK) {
      if (fromTop ? this.inTop <= target : this.inTop >= target) return false
      this.inTop += fromTop ? -1 : 1
    }
    this.grid[j] = this.grid[i]
    this.grid[i] = 0
    return true
  }

  /** Горлышко раскрыто: до [most] песчинок с поверхности одной кучи уходят в струю над другой. */
  private pour(target: number, most: number, order: Int32Array): number {
    const down = this.inTop > target
    const upper = (i: number) => Y0 + ((i / COLS) | 0) + 0.5 < GLASS_NECK
    let at = order.length - 1
    let done = 0
    while (done < most && this.inTop !== target) {
      while (at >= 0 && (!this.grid[order[at]] || upper(order[at]) !== down)) at--
      if (at < 0) break
      let to = -1
      for (let n = 0; n < 12 && to < 0; n++) {
        const i = ((this.rnd() * ROWS) | 0) * COLS + COLS / 2 - STREAM + ((this.rnd() * 2 * STREAM) | 0)
        if (this.inside[i] && !this.grid[i] && upper(i) !== down) to = i
      }
      if (to < 0) to = order.find((i) => !this.grid[i] && upper(i) !== down)!
      this.grid[to] = this.grid[order[at]]
      this.grid[order[at]] = 0
      this.inTop += down ? -1 : 1
      done++
    }
    return done
  }

  /** Песок в покое для этого кадра. */
  private fill(f: SandFrame, target: number) {
    this.grid.fill(0)
    const [gx, gy] = gravity(f.angle)
    const key = new Map<number, number>()
    for (const i of this.cells) key.set(i, (i % COLS) * gx + ((i / COLS) | 0) * gy + this.rnd() * 0.8)
    const lay = (list: number[], n: number) => {
      list.sort((a, b) => key.get(b)! - key.get(a)!)
      for (const i of list.slice(0, n)) this.grid[i] = 1 + ((this.rnd() * GRAINS) | 0)
    }
    const isTop = (i: number) => Y0 + ((i / COLS) | 0) + 0.5 < GLASS_NECK
    lay([...this.cells].filter(isTop), target)
    lay([...this.cells].filter((i) => !isTop(i)), this.total - target)
    this.inTop = target
    this.ready = true
    this.dirty = true
    this.busy = false
  }

  /** Клетки от пола вверх, чтобы за проход песчинка не двинулась дважды. */
  private order(k: number): Int32Array {
    const o = k * 2 + (this.sweep ? 1 : 0)
    let made = this.orders[o]
    if (!made) {
      const [dx, dy] = DIRS[k]
      const side = this.sweep ? -1 : 1
      const across = buckets(this.cells, (i) => side * ((i % COLS) * -dy + ((i / COLS) | 0) * dx))
      made = this.orders[o] = buckets(across, (i) => -((i % COLS) * dx + ((i / COLS) | 0) * dy))
    }
    return made
  }
}

/** Устойчивая раскладка по целым ключам: дешёвая, готова посреди переворота без запинки. */
function buckets(cells: Int32Array, key: (i: number) => number): Int32Array {
  const span = COLS + ROWS
  const count = new Int32Array(2 * span + 2)
  for (const c of cells) count[key(c) + span + 1]++
  for (let i = 1; i < count.length; i++) count[i] += count[i - 1]
  const out = new Int32Array(cells.length)
  for (const c of cells) out[count[key(c) + span]++] = c
  return out
}

/** Блики стекла из самого рисунка: светлые бесцветные места белым с прозрачностью, они лежат поверх песка. */
export function glassGlints(img: HTMLImageElement): HTMLCanvasElement {
  const canvas = document.createElement('canvas')
  const w = (canvas.width = Math.round(img.naturalWidth / 2))
  const h = (canvas.height = Math.round(img.naturalHeight / 2))
  const g = canvas.getContext('2d', { willReadFrequently: true })!
  g.drawImage(img, 0, 0, w, h)
  const d = g.getImageData(0, 0, w, h)
  const p = d.data
  for (let i = 0; i < p.length; i += 4) {
    const at = i / 4
    const lum = 0.3 * p[i] + 0.59 * p[i + 1] + 0.11 * p[i + 2]
    const most = Math.max(p[i], p[i + 1], p[i + 2])
    const sat = most ? (most - Math.min(p[i], p[i + 1], p[i + 2])) / most : 0
    // Нарисованное дно лежит под песком, а не перед ним.
    const floor = Math.abs(((((at / w) | 0) + 0.5) / h) * GLASS_H - GLASS_NECK) > GLASS_DEEP - 22 && Math.abs((((at % w) + 0.5) / w) * GLASS_W - GLASS_CX) < 45
    const k = !floor && sat < 0.3 ? Math.min(1, Math.max(0, (lum - 182) / 55)) : 0
    p[i + 3] = 255 * k ** 1.3 * 0.95 * (p[i + 3] / 255)
    p[i] = p[i + 1] = p[i + 2] = 255
  }
  g.putImageData(d, 0, 0)
  return canvas
}

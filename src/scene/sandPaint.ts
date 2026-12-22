import { GLASS_CX, GLASS_NECK, GLASS_W, glassHalfWidth } from './sandShape'
import { COLS, glassGlints, gravity, ROWS, Sand, X0, Y0, type SandFrame } from './sand'
import { Shade } from './relief/gl'
import { SAND } from './relief/shaders'

/** Рисует песок: телом в круглом стекле (шейдер APK, SandPaint.kt), а без WebGL — отдельными песчинками. */
export interface SandPainter { draw(canvas: HTMLCanvasElement, sand: Sand, f: SandFrame): void; dispose(): void }

const REACH = 2
/** Сколько из 5×5 клеток вокруг каждой заняты. */
function spread(here: (i: number) => boolean): Uint8Array {
  const line = new Uint8Array(COLS * ROWS)
  for (let r = 0; r < ROWS; r++) for (let c = 0; c < COLS; c++) {
    let sum = 0
    for (let k = Math.max(0, c - REACH); k <= Math.min(COLS - 1, c + REACH); k++) if (here(r * COLS + k)) sum++
    line[r * COLS + c] = sum
  }
  const out = new Uint8Array(COLS * ROWS)
  for (let r = 0; r < ROWS; r++) for (let k = Math.max(0, r - REACH); k <= Math.min(ROWS - 1, r + REACH); k++)
    for (let c = 0; c < COLS; c++) out[r * COLS + c] += line[k * COLS + c]
  return out
}

const clamp = (v: number) => Math.min(1, Math.max(0, v))

/** Линия, до которой лежит песок, в каждом столбце обеих колб: песчинки в воздухе в неё не входят. */
export function sandSurface(inside: Uint8Array, taken: Uint8Array, room: Uint8Array, floorBelow: boolean) {
  const neck = Math.trunc(GLASS_NECK - Y0)
  const rims = new Array<number>(8).fill(0)
  const lies = new Uint8Array(COLS * 2 * 4)
  const way = floorBelow ? 1 : -1
  for (let bulb = 0; bulb < 2; bulb++) {
    const [lo, hi] = bulb === 0 ? [0, neck - 1] : [neck, ROWS - 1]
    const line = Array.from({ length: COLS }, (_, c) => {
      let y = NaN
      let open = false
      for (let n = 0; n <= hi - lo; n++) {
        const r = floorBelow ? hi - n : lo + n
        const i = r * COLS + c
        if (!inside[i]) { if (Number.isNaN(y)) continue; break }
        if (taken[i] * 2 < room[i]) { open = true; break }
        y = floorBelow ? r : r + 1
      }
      // Шире самого широкого места стекло смыкается над песком: там поверхности нет.
      return open ? y : NaN
    })
    const first = line.findIndex((y) => !Number.isNaN(y))
    let last = COLS - 1
    while (last >= 0 && Number.isNaN(line[last])) last--
    if (first < 0 || last - first < 6) continue
    for (let c = first; c <= last; c++) if (Number.isNaN(line[c])) line[c] = line[c - 1]
    const mean = (from: number) => (line[from] + line[from + 1] + line[from + 2] + line[from + 3]) / 4
    const left = mean(first)
    const right = mean(last - 3)
    rims.splice(bulb * 4, 4, (first + last + 1) / 2, (last - first + 1) / 2, left, right)
    const at = (k: number) => line[Math.min(last, Math.max(first, k))]
    for (let c = 0; c < COLS; c++) {
      let rise = 0
      for (let n = 0; n <= 6; n++) rise += at(c - 1 - n) - at(c + 1 + n)
      let deep = 0
      for (let n = -3; n <= 3; n++) deep += at(c + n)
      const o = (bulb * COLS + c) * 4
      lies[o] = Math.round(clamp(((rise / 56) * way) / 3 + 0.5) * 255)
      lies[o + 1] = Math.round(clamp(((deep / 7 - (left + right) / 2) * way) / 40) * 255)
      lies[o + 3] = 255
    }
  }
  return { rims, lies, neck }
}

class SandLight implements SandPainter {
  private shade: Shade
  private soft: WebGLTexture
  private walls: WebGLTexture
  private tops: WebGLTexture
  private glints: WebGLTexture
  private room: Uint8Array
  private pixels = new Uint8Array(COLS * ROWS * 4)
  private rims: number[] = new Array<number>(8).fill(0)
  private neck = 0

  constructor(shade: Shade, sand: Sand, glints: HTMLCanvasElement) {
    this.shade = shade
    this.soft = shade.texture(null)
    this.tops = shade.texture(null)
    this.glints = shade.texture(glints)
    this.walls = shade.texture(null)
    this.room = spread((i) => !!sand.inside[i])
    const out = new Uint8Array(COLS * ROWS * 4)
    for (let r = 0; r < ROWS; r++) {
      const half = glassHalfWidth(Y0 + r + 0.5)
      for (let c = 0; c < COLS; c++) {
        const o = (r * COLS + c) * 4
        out[o] = Math.round((Math.max(-1, Math.min(1, (X0 + c + 0.5 - GLASS_CX) / 74)) * 0.5 + 0.5) * 255)
        out[o + 1] = Math.round((half / 72) * 255)
        out[o + 2] = sand.inside[r * COLS + c] ? 255 : 0
        out[o + 3] = 255
      }
    }
    shade.data(this.walls, COLS, ROWS, out)
  }

  private cells(sand: Sand, down: number) {
    const taken = spread((i) => !!sand.grid[i])
    const { pixels, room } = this
    for (let i = 0; i < room.length; i++) {
      const o = i * 4
      const grain = sand.grid[i]
      pixels[o] = grain
      // У стенки половина соседей — стекло: считаем только клетки, где песок вообще бывает.
      pixels[o + 1] = room[i] ? (255 * taken[i]) / room[i] : 0
      pixels[o + 2] = grain ? 255 : 0
      pixels[o + 3] = 255
    }
    this.shade.data(this.soft, COLS, ROWS, pixels)
    const top = sandSurface(sand.inside, taken, room, down >= 0)
    this.rims = top.rims
    this.neck = top.neck
    this.shade.data(this.tops, COLS, 2, top.lies)
  }

  draw(canvas: HTMLCanvasElement, sand: Sand, f: SandFrame) {
    const down = gravity(f.angle)
    if (sand.dirty) { this.cells(sand, down[1]); sand.dirty = false }
    const px = canvas.width / GLASS_W
    const { thread } = sand
    this.shade.draw(SAND, canvas, 0, 0, 1, {
      soft: this.soft, walls: this.walls, tops: this.tops, glints: this.glints, grid: [COLS, ROWS], size: [canvas.width, canvas.height],
      origin: [X0, Y0], scale: px, down, 'rims[0]': this.rims, thread: [GLASS_CX - X0, thread.from, thread.to, thread.run], neck: this.neck,
    })
  }

  dispose() {
    for (const t of [this.soft, this.walls, this.tops, this.glints]) this.shade.gl.deleteTexture(t)
  }
}

const TONES = [0xe6bc73, 0xc99347, 0xddb066, 0xb98540, 0xedcb8a, 0xcfa05a, 0xd4a257, 0xf1d08a]

class SandGrains implements SandPainter {
  private image = document.createElement('canvas')
  private glints: HTMLCanvasElement
  constructor(glints: HTMLCanvasElement) {
    this.glints = glints
    this.image.width = COLS
    this.image.height = ROWS
  }
  draw(canvas: HTMLCanvasElement, sand: Sand, f: SandFrame) {
    const g = this.image.getContext('2d')!
    const d = g.createImageData(COLS, ROWS)
    const [gx, gy] = gravity(f.angle)
    const up = -Math.round(gx) - Math.round(gy) * COLS
    for (let r = 0; r < ROWS; r++) {
      const half = Math.max(1, glassHalfWidth(Y0 + r + 0.5))
      for (let c = 0; c < COLS; c++) {
        const i = r * COLS + c
        if (!sand.grid[i]) continue
        const u = (X0 + c + 0.5 - GLASS_CX) / half
        const k = (0.62 + 0.38 * (1 - u * u) + 0.1 * Math.max(0, 1 - Math.abs(u + 0.3) / 0.5)) * (sand.grid[i + up] ? 1 : 1.12)
        const tone = TONES[sand.grid[i] % TONES.length]
        d.data.set([(tone >> 16) * k, ((tone >> 8) & 255) * k, (tone & 255) * k, 255], i * 4)
      }
    }
    g.putImageData(d, 0, 0)
    const ctx = canvas.getContext('2d')!
    const px = canvas.width / GLASS_W
    ctx.clearRect(0, 0, canvas.width, canvas.height)
    ctx.drawImage(this.image, X0 * px, Y0 * px, COLS * px, ROWS * px)
    ctx.globalCompositeOperation = 'source-atop'
    ctx.drawImage(this.glints, 0, 0, canvas.width, canvas.height)
    ctx.globalCompositeOperation = 'source-over'
  }
  dispose() { /* свои холсты уберёт браузер */ }
}

/** Живой песок в [canvas]; кадры идут, только пока часы идут, их вертят или что-то ещё сыплется. Возвращает «разбудить» и «убрать». */
export function runSand(canvas: HTMLCanvasElement, img: HTMLImageElement, light: boolean, get: () => SandFrame & { turning: boolean }) {
  const sand = new Sand()
  const glints = glassGlints(img)
  const shade = light ? Shade.get() : null
  const painter: SandPainter = shade ? new SandLight(shade, sand, glints) : new SandGrains(glints)
  let raf = 0
  let last = 0
  const size = () => {
    const dots = Math.min(3, window.devicePixelRatio || 1)
    const w = Math.round(canvas.clientWidth * dots)
    const h = Math.round(canvas.clientHeight * dots)
    if (w && (canvas.width !== w || canvas.height !== h)) { canvas.width = w; canvas.height = h }
  }
  const frame = (now: number) => {
    const f = get()
    sand.step(last ? Math.min(0.05, (now - last) / 1000) : 0, f)
    last = now
    size()
    painter.draw(canvas, sand, f)
    raf = f.running || f.turning || sand.busy ? requestAnimationFrame(frame) : 0
    if (!raf) last = 0
  }
  const wake = () => { if (!raf) raf = requestAnimationFrame(frame) }
  wake()
  window.addEventListener('resize', wake)
  return { wake, stop: () => { cancelAnimationFrame(raf); window.removeEventListener('resize', wake); painter.dispose() } }
}

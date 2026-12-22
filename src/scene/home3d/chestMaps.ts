/**
 * Лицо коробки-сундука (стиль Г владельца): тёмная доска цвета игры, латунные уголки, заклёпки, две полосы и тёмная табличка.
 * Перенос ChestMaps.kt и ChestLight.kt; название ложится отдельным слоем (chestLabel.ts), поэтому здесь его нет.
 * Чистый расчёт: работает и в Web Worker, и в тесте.
 */
export interface ChestSpec {
  key: string
  seed: number
  /** 0xRRGGBB */
  color: number
  w: number
  h: number
  /** пикселей на единицу сцены */
  r: number
  /** где лампа ячейки относительно середины коробки, в единицах сцены */
  lampDx: number
  /** бок и торец: доска с латунными уголками, без полос и таблички */
  bare?: boolean
}

const clamp = (v: number, a: number, b: number) => (v < a ? a : v > b ? b : v)

function mulberry(seed: number) {
  let a = seed >>> 0
  return () => {
    a = (a + 0x6d2b79f5) >>> 0
    let t = Math.imul(a ^ (a >>> 15), 1 | a)
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

/** Сумма октав шума: клетки в пикселях и их веса. */
function fbm(seed: number, w: number, h: number, cells: number[], amps: number[]): Float32Array {
  const rnd = mulberry(seed)
  const out = new Float32Array(w * h)
  cells.forEach((cell, k) => {
    const c = Math.max(cell, 1)
    const gw = Math.trunc(w / c) + 3
    const gh = Math.trunc(h / c) + 3
    const g = new Float32Array(gw * gh)
    for (let i = 0; i < g.length; i++) g[i] = rnd()
    const xs = new Int32Array(w)
    const ts = new Float32Array(w)
    for (let x = 0; x < w; x++) {
      const f = x / c
      xs[x] = Math.floor(f)
      const t = f - xs[x]
      ts[x] = t * t * (3 - 2 * t)
    }
    for (let y = 0, i = 0; y < h; y++) {
      const f = y / c
      const iy = Math.floor(f)
      const t = f - iy
      const ty = t * t * (3 - 2 * t)
      const r0 = iy * gw
      const r1 = r0 + gw
      for (let x = 0; x < w; x++, i++) {
        const ix = xs[x]
        const tx = ts[x]
        const top = g[r0 + ix] + (g[r0 + ix + 1] - g[r0 + ix]) * tx
        const low = g[r1 + ix] + (g[r1 + ix + 1] - g[r1 + ix]) * tx
        out[i] += (top + (low - top) * ty) * amps[k]
      }
    }
  })
  return out
}

/** Три прохода коробочного размытия ≈ гауссово. */
function blur(src: Float32Array, w: number, h: number, radius: number): Float32Array {
  const rad = Math.max(1, Math.trunc(radius * 0.87))
  const n = 2 * rad + 1
  let cur = src
  const pass = (from: Float32Array, len: number, lines: number, step: number, jump: number) => {
    const out = new Float32Array(from.length)
    for (let l = 0; l < lines; l++) {
      const o = l * jump
      const at = (k: number) => from[o + clamp(k, 0, len - 1) * step]
      let acc = 0
      for (let k = -rad; k <= rad; k++) acc += at(k)
      for (let k = 0; k < len; k++) {
        out[o + k * step] = acc / n
        acc += at(k + rad + 1) - at(k - rad)
      }
    }
    return out
  }
  for (let i = 0; i < 3; i++) cur = pass(pass(cur, w, h, 1, w), h, w, w, 1)
  return cur
}

/** Готовое лицо, уже освещённое лампой ячейки: RGBA. */
export function bakeChest({ seed, color, w, h, r, lampDx, bare }: Omit<ChestSpec, 'key'>): Uint8ClampedArray<ArrayBuffer> {
  const base = [((color >> 16) & 255) * 0.75, ((color >> 8) & 255) * 0.75, (color & 255) * 0.75]
  const board = fbm(seed, w, h, [2.2 * r, 0.9 * r, 0.33 * r, 0.11 * r], [0.4, 0.3, 0.2, 0.1])
  const tex = fbm(seed ^ 0x5eed, w, h, [1.3 * r, 0.45 * r, 0.22 * r, 0.11 * r], [0.3, 0.3, 0.2, 0.2])
  const cs = r * 6
  const px0 = r * 2.2, py0 = h * 0.165, px1 = w - r * 2.2, py1 = h * 0.835
  const rv = r * 2.4
  const brassC = [176, 128, 56]
  const plaqueC = [58, 40, 26]
  const n = w * h
  const height = new Float32Array(n)
  const metal = new Float32Array(n)
  const col = new Float32Array(n * 3)
  let top = 1e-3
  for (let y = 0, i = 0; y < h; y++) {
    const fy = y + 0.5
    const ay = Math.min(fy, h - fy)
    const band = bare ? 0 : Math.abs(fy - h * 0.12) < r * 0.9 || Math.abs(fy - h * 0.88) < r * 0.9 ? 1 : 0
    for (let x = 0; x < w; x++, i++) {
      const fx = x + 0.5
      const ax = Math.min(fx, w - fx)
      const corner = ax + ay < cs * 1.45 ? clamp(((cs - Math.max(ax, ay)) / r) * 1.5, 0, 1) : 0
      const d = Math.hypot(ax - rv, ay - rv) / (r * 1.1)
      const rivet = d < 1 ? Math.sqrt(1 - d) : 0
      const pd = bare ? -99 : Math.min(fx - px0, px1 - fx, fy - py0, py1 - fy)
      const plaque = clamp(pd / (r * 0.8), 0, 1)
      const rim = Math.pow(clamp(1 - Math.abs(pd - r * 0.7) / (r * 0.7), 0, 1), 1.5)
      const brass = clamp(corner + band + rim, 0, 1)
      const b = board[i]
      for (let c = 0; c < 3; c++) {
        let v = base[c] * (0.85 + 0.3 * b)
        v = v * (1 - brass) + brassC[c] * brass
        v = v * (1 - plaque) + plaqueC[c] * (0.8 + 0.4 * tex[i]) * plaque
        col[i * 3 + c] = v
      }
      const z = b * 0.3 + corner * 1.2 + band + rivet * 1.6 + rim * 1.2 + plaque * 0.5
      height[i] = z
      if (z > top) top = z
      metal[i] = clamp(brass + rivet, 0, 1)
    }
  }
  const norm = height.map((v) => v / top)
  const cave = blur(norm, w, h, r * 2)
  const k = r / 3
  const seam = Math.trunc(h * 0.8)
  const lx0 = w / 2 + lampDx * r, ly0 = -h * 0.28, lz = h * 0.95
  const ex = w / 2, ey = h / 2, ez = h * 16
  const out = new Uint8ClampedArray(n * 4)
  for (let y = 0, i = 0; y < h; y++) {
    const up = y > 0 ? -w : 0
    const down = y < h - 1 ? w : 0
    for (let x = 0; x < w; x++, i++) {
      let shade = clamp(1 - (cave[i] - norm[i]) * 1.6, 0.55, 1)
      const onPlate = !bare && x > px0 && x < px1 && y < py1
      if (y >= seam && !onPlate) shade *= 0.9
      if (Math.abs(y - seam) < r / 2 && !onPlate) shade *= 0.45
      const gx = (height[i + (x < w - 1 ? 1 : 0)] - height[i - (x > 0 ? 1 : 0)]) * 0.5 * k
      const gy = (height[i + down] - height[i + up]) * 0.5 * k
      const nl = 1 / Math.sqrt(gx * gx + gy * gy + 1)
      const nx = -gx * nl, ny = -gy * nl, nz = nl
      const px = x + 0.5, py = y + 0.5
      const lx = lx0 - px, ly = ly0 - py
      const ll = Math.sqrt(lx * lx + ly * ly + lz * lz)
      const vx = ex - px, vy = ey - py
      const vl = Math.sqrt(vx * vx + vy * vy + ez * ez)
      let hx = lx / ll + vx / vl, hy = ly / ll + vy / vl, hz = lz / ll + ez / vl
      const hl = Math.sqrt(hx * hx + hy * hy + hz * hz)
      hx /= hl; hy /= hl; hz /= hl
      const diff = Math.max(0, (nx * lx + ny * ly + nz * lz) / ll)
      const spec = Math.max(0, nx * hx + ny * hy + nz * hz)
      const dist = ll / (r * 64)
      const fall = 1 / (0.55 + dist * dist * 0.7)
      const lit = (0.3 + 0.8 * diff * fall) * shade
      const m = metal[i]
      const sm = m > 0 ? m * Math.pow(spec, 38) * 1.3 * fall * 255 : 0
      const sp = m < 1 ? (1 - m) * Math.pow(spec, 14) * 0.22 * fall * 255 : 0
      const edge = 0.8 + 0.2 * clamp(Math.min(px, w - px) / (r * 2.5), 0, 1)
      out[i * 4] = (col[i * 3] * lit + sm + sp) * edge
      out[i * 4 + 1] = (col[i * 3 + 1] * lit + sm * 0.925 + sp) * edge
      out[i * 4 + 2] = (col[i * 3 + 2] * lit + sm * 0.745 + sp) * edge
      out[i * 4 + 3] = 255
    }
  }
  return out
}

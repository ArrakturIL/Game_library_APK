/**
 * Материал кубиков, как в APK (DiceSkin.kt): узор считается в объёме, поэтому прожилки и кольца переходят через рёбра,
 * точки — золотая инкрустация или краска.
 */
export const DICE_STYLES = [
  { id: 'ruby', title: 'Рубин', rough: 0.24, swatch: '#9E1622' },
  { id: 'obsidian', title: 'Обсидиан', rough: 0.16, swatch: '#1A1716' },
  { id: 'walnut', title: 'Орех', rough: 0.55, swatch: '#6B3E1E' },
  { id: 'ivory', title: 'Кость', rough: 0.38, swatch: '#EFE3C6' },
] as const
export type DiceStyle = (typeof DICE_STYLES)[number]['id']

type RGB = [number, number, number]
const rgb = (n: number): RGB => [n >> 16, (n >> 8) & 255, n & 255]
const mix = (a: RGB, b: RGB, k: number): RGB => {
  const t = Math.min(1, Math.max(0, k))
  return [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t]
}
const smooth = (a: number, b: number, x: number) => {
  const t = Math.min(1, Math.max(0, (x - a) / (b - a)))
  return t * t * (3 - 2 * t)
}
function hash(x: number, y: number, z: number) {
  let h = (Math.imul(x, 374761393) + Math.imul(y, 668265263) + Math.imul(z, 1274126177)) | 0
  h = Math.imul(h ^ (h >>> 13), 1274126177)
  return ((h ^ (h >>> 16)) & 0xffffff) / 16777215
}
function noise(x: number, y: number, z: number) {
  const ix = Math.floor(x), iy = Math.floor(y), iz = Math.floor(z)
  const fx = x - ix, fy = y - iy, fz = z - iz
  const u = fx * fx * (3 - 2 * fx), v = fy * fy * (3 - 2 * fy), w = fz * fz * (3 - 2 * fz)
  const row = (j: number, k: number) => { const a = hash(ix, iy + j, iz + k); return a + (hash(ix + 1, iy + j, iz + k) - a) * u }
  const flat = (k: number) => { const a = row(0, k); return a + (row(1, k) - a) * v }
  const a = flat(0)
  return a + (flat(1) - a) * w
}
function fbm(x: number, y: number, z: number) {
  let sum = 0, amp = 0.5, f = 1
  for (let i = 0; i < 4; i++) {
    sum += amp * noise(x * f, y * f, z * f)
    amp *= 0.5
    f *= 2.03
  }
  return sum / 0.9375
}

const C = {
  ruby0: rgb(0x5c0814), ruby1: rgb(0xb3202f), ruby2: rgb(0x8a1220), rubyV: rgb(0xf07a7e),
  obs0: rgb(0x0b0a0a), obs1: rgb(0x45403c), obsV: rgb(0xd2a64e),
  wal0: rgb(0x85502a), wal1: rgb(0x3e200c), wal2: rgb(0x9a6236), wal3: rgb(0x2e180a),
  iv0: rgb(0xf6edd6), iv1: rgb(0xe2d3b0),
}

/** Цвет материала в точке кубика (−1…1 по каждой оси). */
export function body(style: DiceStyle, x: number, y: number, z: number): RGB {
  if (style === 'ruby') {
    const n = fbm(x * 1.6, y * 1.6, z * 1.6)
    const swirl = Math.abs(Math.sin((x * 1.1 + y * 0.6 - z * 0.8 + n * 3.4) * 2.6))
    const c = mix(C.ruby0, C.ruby1, smooth(0.25, 0.85, fbm(x * 0.8 + 7, y * 0.8, z * 0.8)))
    return mix(mix(c, C.ruby2, smooth(0.5, 0.9, swirl) * 0.4), C.rubyV, smooth(0.9, 1, swirl) * 0.55)
  }
  if (style === 'obsidian') {
    const n = fbm(x * 2.1 + 3, y * 2.1, z * 2.1)
    const vein = smooth(0.985, 1, Math.abs(Math.sin((x * 0.7 - y * 1.2 + z * 0.5 + n * 2.2) * 2.4)))
    return mix(mix(C.obs0, C.obs1, smooth(0.45, 0.9, n) * 0.55), C.obsV, vein * 0.8)
  }
  if (style === 'walnut') {
    const n = fbm(x * 1.2, y * 1.2 + 5, z * 1.2)
    const r = Math.hypot(y * 0.8 + x * 0.15, z * 0.9 + 0.35) * 5.5 + n * 1.4
    const pore = hash(Math.floor(x * 320), Math.floor(y * 48), Math.floor(z * 48))
    const c = mix(mix(C.wal0, C.wal1, smooth(0.55, 1, Math.abs(Math.sin(r * Math.PI))) * 0.85), C.wal2, smooth(0.6, 0.9, n) * 0.35)
    return mix(c, C.wal3, smooth(0.9, 1, pore) * 0.5)
  }
  return mix(C.iv0, C.iv1, smooth(0.45, 0.95, fbm(x * 1.4, y * 6, z * 1.4)) * 0.4)
}

/** Точка грани (порядок граней BoxGeometry: +x −x +y −y +z −z) по месту в картинке: a вправо, d вниз, −1…1. */
export function facePoint(face: number, a: number, d: number): RGB {
  return ([[1, -d, -a], [-1, -d, a], [a, 1, d], [a, -1, -d], [a, -d, 1], [-a, -d, -1]] as RGB[])[face]
}

const S = 192
/** Картинка грани: материал и лунки точек. */
export function paintFace(style: DiceStyle, face: number, value: number, pips: [number, number][]): HTMLCanvasElement {
  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = S
  const c = canvas.getContext('2d')!
  const img = c.createImageData(S, S)
  for (let y = 0, i = 0; y < S; y++)
    for (let x = 0; x < S; x++, i += 4) {
      const [r, g, b] = body(style, ...facePoint(face, (2 * (x + 0.5)) / S - 1, (2 * (y + 0.5)) / S - 1))
      img.data[i] = r
      img.data[i + 1] = g
      img.data[i + 2] = b
      img.data[i + 3] = 255
    }
  c.putImageData(img, 0, 0)
  const one = value === 1
  const rad = (one ? (style === 'ivory' ? 0.13 : 0.12) : 0.085) * S
  const dot = (x: number, y: number, r: number, fill: string | CanvasGradient) => {
    c.fillStyle = fill
    c.beginPath()
    c.arc(x, y, r, 0, Math.PI * 2)
    c.fill()
  }
  for (const [px, py] of pips) {
    const x = px * S, y = py * S
    dot(x + rad * 0.08, y + rad * 0.12, rad * 1.1, 'rgba(255,255,255,.33)')
    dot(x, y, rad * 1.1, 'rgba(0,0,0,.82)')
    const paint = style === 'ivory'
    const g = paint ? c.createRadialGradient(x - rad * 0.2, y - rad * 0.25, 0, x - rad * 0.2, y - rad * 0.25, rad * 1.3)
      : c.createRadialGradient(x - rad * 0.35, y - rad * 0.4, 0, x - rad * 0.35, y - rad * 0.4, rad * 1.6)
    const [a, b, d] = paint ? (one ? ['#2A0603', '#8F1C10', '#C23A2A'] : ['#000', '#141210', '#3B3631'])
      : style === 'walnut' ? ['#F3D99A', '#C0913E', '#6E4614'] : ['#FFF6CF', '#E8B850', '#5E3A08']
    g.addColorStop(0, a)
    g.addColorStop(paint ? 0.62 : 0.4, b)
    g.addColorStop(1, d)
    dot(x, y, rad, g)
  }
  return canvas
}

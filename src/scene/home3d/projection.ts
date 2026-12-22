/**
 * Камера 3D-комнаты: перенос HomeProjection.kt один к одному. Экранные координаты — в пикселях сцены (ширина 390),
 * мировые — «метры» Filament: 390 пикселей сцены = 3,9. Одна и та же камера рисует комнату и двигает надписи DOM.
 */
export interface Rect { x: number; y: number; w: number; h: number }
export interface Tilt { x: number; y: number }
export type Vec = [number, number, number]

export const FOV = 40

export interface Projection {
  distance: number
  eye(t: Tilt): Vec
  unproject(x: number, y: number, z: number): Vec
  project(v: Vec, t: Tilt): [number, number]
  /** размер пикселя экрана в комнате на глубине z */
  perPixel(z: number): number
  /** во сколько раз предмет с глубины z уменьшится, если отодвинуть его на to */
  shrink(z: number, to: number): number
}

const clamp1 = (v: number) => Math.max(-1, Math.min(1, v))
const dot = (a: Vec, b: Vec) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
const cross = (a: Vec, b: Vec): Vec => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]
const unit = (a: Vec): Vec => {
  const l = Math.sqrt(dot(a, a))
  return [a[0] / l, a[1] / l, a[2] / l]
}

export function projection(w: number, h: number): Projection {
  const focal = h / (2 * Math.tan((FOV * Math.PI) / 360))
  const distance = focal / (w / 3.9)
  const eye = (t: Tilt): Vec => [distance * 0.079 * clamp1(t.x), distance * 0.06 * clamp1(t.y), distance]
  return {
    distance,
    eye,
    perPixel: (z) => (distance - z) / focal,
    shrink: (z, to) => (distance - z) / (distance - to),
    unproject(x, y, z) {
      const k = (distance - z) / focal
      return [(x - w / 2) * k, (h / 2 - y) * k, z]
    },
    project(v, t) {
      const e = eye(t)
      const forward = unit([-e[0], -e[1], -e[2]])
      const right = unit(cross(forward, [0, 1, 0]))
      const up = cross(right, forward)
      const ray: Vec = [v[0] - e[0], v[1] - e[1], v[2] - e[2]]
      const k = focal / dot(ray, forward)
      return [w / 2 + dot(ray, right) * k, h / 2 - dot(ray, up) * k]
    },
  }
}

/** Насколько сдвинулся при наклоне предмет, стоящий в точке (x, y) на глубине z. */
export function shiftAt(p: Projection, x: number, y: number, z: number, t: Tilt): [number, number] {
  const at = p.project(p.unproject(x, y, z), t)
  return [at[0] - x, at[1] - y]
}

/** Плавная кривая полёта коробки и наезда на стол (boxEase в APK): cubic-bezier(.42, 0, .2, 1). */
export const BOX_EASE: [number, number, number, number] = [0.42, 0, 0.2, 1]

/**
 * Путь к кейсу (CaseTimeline.kt): поворот на 90° вправо, шаги к столу, наклон над кейсом, защёлка, крышка откидывается.
 * Чистая математика; секунды и метры те же, что в APK и в android/tools/build-case-scene.py.
 */
import { MathUtils, Matrix4, Quaternion, Vector3 } from 'three'

export const FOV = 50
export const START = 0.5
export const END = 4.1
const EYE = 1.2
export const TABLE_X = 2.05
const TABLE_TOP = 0.78
const CASE_LENGTH = 0.56
const CASE_HEIGHT = 0.11
const TURN: [number, number] = [0.55, 1.55]
const WALK: [number, number] = [1.45, 2.65]
export const LATCH = 2.75
export const LID = 2.95
const LIFT = 0.3
const FALL = 0.28
export const LID_LANDS = LID + LIFT + FALL
const LID_OPEN = MathUtils.degToRad(176)
const HOP = 0.15
const HOP2 = 0.08

/** Где на экране должен оказаться кейс: высота и центр в долях окна. */
export interface Frame { height: number; x: number; y: number }

const clamp = (x: number) => Math.min(1, Math.max(0, x))
const ease = (x: number) => (x < 0.5 ? 4 * x * x * x : 1 - (-2 * x + 2) ** 3 / 2)
const HALF = Math.tan(MathUtils.degToRad(FOV / 2))

const standing = new Quaternion().setFromAxisAngle(new Vector3(0, 1, 0), -Math.PI / 2)
  .multiply(new Quaternion().setFromAxisAngle(new Vector3(1, 0, 0), -0.18))
// Смотрим прямо вниз; верх экрана — к дальней стене (+X).
const leaning = new Quaternion().setFromRotationMatrix(new Matrix4().makeBasis(new Vector3(0, 0, 1), new Vector3(1, 0, 0), new Vector3(0, 1, 0)))

/** Точка прямо над кейсом, откуда он занимает на экране нужное место. */
export function above(aspect: number, f: Frame): Vector3 {
  const height = CASE_LENGTH / f.height / (2 * HALF)
  const view = 2 * HALF * height
  return new Vector3(TABLE_X + (f.y - 0.5) * view, TABLE_TOP + 0.001 + CASE_HEIGHT + height, -(f.x - 0.5) * view * aspect)
}

export function pose(t: number, aspect: number, f: Frame): { eye: Vector3; q: Quaternion } {
  const turn = ease(clamp((t - TURN[0]) / (TURN[1] - TURN[0])))
  const q = new Quaternion().slerp(standing, turn)
  const eye = new Vector3(0, EYE - Math.sin(Math.PI * turn) * 0.03, 0)
  const walk = clamp((t - WALK[0]) / (WALK[1] - WALK[0]))
  if (walk <= 0) return { eye, q }
  const s = ease(walk), u = 1 - s
  const end = above(aspect, f)
  eye.set(0, EYE, 0).multiplyScalar(u * u * u)
    .addScaledVector(new Vector3(0.9, EYE + 0.1, 0), 3 * s * u * u)
    .addScaledVector(new Vector3(TABLE_X - 0.35, end.y + 0.15, end.z), 3 * s * s * u)
    .addScaledVector(end, s * s * s)
  return { eye, q: q.copy(standing).slerp(leaning, ease(clamp((walk - 0.08) / 0.92))) }
}

/** Доля открытия крышки: пружина толкает, у верхней точки она медленнее всего, потом падает — одной кривой. */
const curve = (() => {
  const n = 256, out = [0]
  for (let i = 1; i <= n; i++) {
    const s = (i - 0.5) / n
    const r = clamp(s / 0.1)
    out.push(out[i - 1] + (r * r * (3 - 2 * r) * (1 + 0.65 * Math.cos(2 * Math.PI * s))) / n)
  }
  return out.map((v) => v / out[n])
})()

export function lid(t: number, closing = false): number {
  const x = t - LID
  if (x <= 0) return 0
  if (x < LIFT + FALL) {
    const f = (x / (LIFT + FALL)) * 256, i = Math.min(255, Math.floor(f))
    return LID_OPEN * (curve[i] + (curve[i + 1] - curve[i]) * (f - i))
  }
  if (closing) return LID_OPEN
  const y = x - LIFT - FALL
  const bounce = MathUtils.degToRad(5)
  return LID_OPEN - (y < HOP ? bounce * Math.sin((Math.PI * y) / HOP) : y < HOP + HOP2 ? bounce * 0.3 * Math.sin((Math.PI * (y - HOP)) / HOP2) : 0)
}

export function latch(t: number): number {
  const x = t - LATCH
  if (x <= 0) return 0
  const k = clamp(x / 0.25)
  return MathUtils.degToRad(-28) * (1 - (1 - clamp(x / 0.12)) ** 3) + Math.sin(k * Math.PI * 3) * 0.12 * (1 - k)
}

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
export const TABLE_TOP = 0.78
const CASE_LENGTH = 0.56
/** верхний край раскрытого кейса над столом */
const CASE_HEIGHT = 0.075
/** Насколько камера отклонена от отвеса: видны передняя стенка кейса и толщина вещей. */
export const LEAN = MathUtils.degToRad(22)
/** Ближний край кейса ближе к глазу и выходит шире своего места в вёрстке. */
const ROOM = 0.9
const TURN: [number, number] = [0.55, 1.55]
const WALK: [number, number] = [1.45, 2.65]
export const LATCH = 2.75
export const LID = 2.95
const LIFT = 0.3
const FALL = 0.28
export const LID_LANDS = LID + LIFT + FALL
/** Крышка откинута назад примерно на 45°: держится на упорах и бросает тень. */
export const LID_OPEN = MathUtils.degToRad(135)
const HOP = 0.15
const HOP2 = 0.08

/** Где на экране должен оказаться кейс: высота и центр в долях окна. */
export interface Frame { height: number; x: number; y: number }

const clamp = (x: number) => Math.min(1, Math.max(0, x))
const ease = (x: number) => (x < 0.5 ? 4 * x * x * x : 1 - (-2 * x + 2) ** 3 / 2)
export const HALF = Math.tan(MathUtils.degToRad(FOV / 2))

const standing = new Quaternion().setFromAxisAngle(new Vector3(0, 1, 0), -Math.PI / 2)
  .multiply(new Quaternion().setFromAxisAngle(new Vector3(1, 0, 0), -0.18))
// Смотрим на кейс от себя, чуть с наклоном; верх экрана — к дальней стене (+X).
const up = new Vector3(Math.cos(LEAN), Math.sin(LEAN), 0)
const away = new Vector3(-Math.sin(LEAN), Math.cos(LEAN), 0)
const leaning = new Quaternion().setFromRotationMatrix(new Matrix4().makeBasis(new Vector3(0, 0, 1), up, away))

/** От глаза до середины кейса, когда камера остановилась. */
const distance = (f: Frame) => (CASE_LENGTH * Math.cos(LEAN)) / (f.height * ROOM) / (2 * HALF)

/** Место над кейсом, откуда он занимает на экране нужное место. */
export function above(aspect: number, f: Frame): Vector3 {
  const d = distance(f)
  const view = 2 * HALF * d
  return new Vector3(TABLE_X, TABLE_TOP + 0.001 + CASE_HEIGHT, 0).addScaledVector(away, d).addScaledVector(up, (f.y - 0.5) * view)
    .add(new Vector3(0, 0, -(f.x - 0.5) * view * aspect))
}

export interface Pose { eye: Vector3; q: Quaternion }
const ahead = (p: Pose) => new Vector3(0, 0, -1).applyQuaternion(p.q)
const over = (p: Pose) => new Vector3(0, 1, 0).applyQuaternion(p.q)
const aside = (p: Pose) => new Vector3(1, 0, 0).applyQuaternion(p.q)

/** Телефон наклонили: глаз уходит в сторону, но смотрит в то же место кейса. */
export function leaned(p: Pose, t: number, f: Frame, x: number, y: number): Pose {
  const k = ease(clamp((t - WALK[1]) / (END - WALK[1])))
  if (k <= 0 || (x === 0 && y === 0)) return p
  const d = distance(f)
  const spot = p.eye.clone().addScaledVector(ahead(p), d)
  const eye = p.eye.clone().addScaledVector(aside(p), x * k * d * 0.1).addScaledVector(over(p), y * k * d * 0.05)
  return { eye, q: new Quaternion().setFromRotationMatrix(new Matrix4().lookAt(eye, spot, over(p))) }
}

/** Где на экране точка v: доли окна. */
export function onScreen(v: Vector3, p: Pose, aspect: number): [number, number] {
  const ray = v.clone().sub(p.eye)
  const depth = ray.dot(ahead(p))
  return [0.5 + ray.dot(aside(p)) / depth / (HALF * aspect) / 2, 0.5 - ray.dot(over(p)) / depth / HALF / 2]
}
/** Куда смотрит глаз через точку экрана (x, y); длина — на единицу глубины. */
export const ray = (x: number, y: number, p: Pose, aspect: number) =>
  ahead(p).addScaledVector(aside(p), (x - 0.5) * 2 * HALF * aspect).addScaledVector(over(p), (0.5 - y) * 2 * HALF)

const PIXEL = CASE_LENGTH / 1117
/** Точка рисунка кейса (900 пикселей в ширину) на высоте h над столом. */
const inCase = (x: number, y: number, h: number) => new Vector3(TABLE_X - (y - 558.5) * PIXEL, TABLE_TOP + 0.001 + h, (x - 450) * PIXEL)

export type Item = 'first' | 'score' | 'journal' | 'dice' | 'glass'
/** Где вещи лежат в кейсе (с подписью) и как высоко их верх: пиксели рисунка. */
const ITEMS: Record<Item, [l: number, t: number, r: number, b: number, h: number]> = {
  first: [88, 107, 436, 503, 0.06], score: [488, 74, 810, 585, 0.05], journal: [84, 524, 411, 971, 0.06], dice: [503, 613, 789, 756, 0.07], glass: [476, 778, 828, 973, 0.08],
}
export interface Spot { x: number; y: number; w: number; h: number }
/** Место вещи на экране, когда камера остановилась, в долях окна. */
export function spotOf(item: Item | 'cover', aspect: number, f: Frame): Spot {
  const [l, t, r, b, h] = item === 'cover' ? [78, 521, 415, 853, 0.06] : ITEMS[item]
  const p = pose(END, aspect, f)
  const pts = [[l, t], [r, t], [r, b], [l, b]].map(([x, y]) => onScreen(inCase(x, y, h), p, aspect))
  const xs = pts.map((v) => v[0]), ys = pts.map((v) => v[1])
  const x = Math.min(...xs), y = Math.min(...ys)
  return { x, y, w: Math.max(...xs) - x, h: Math.max(...ys) - y }
}

export function pose(t: number, aspect: number, f: Frame): Pose {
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

/** Доля открытия крышки: пружина толкает, дальше она замедляется до самых упоров. */
const curve = (() => {
  const n = 256, out = [0]
  for (let i = 1; i <= n; i++) {
    const s = (i - 0.5) / n
    const r = clamp(s / 0.1)
    out.push(out[i - 1] + (r * r * (3 - 2 * r) * (1 + 0.7 * Math.cos(Math.PI * s))) / n)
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
  const bounce = MathUtils.degToRad(2.4)
  return LID_OPEN - (y < HOP ? bounce * Math.sin((Math.PI * y) / HOP) : y < HOP + HOP2 ? bounce * 0.3 * Math.sin((Math.PI * (y - HOP)) / HOP2) : 0)
}

export function latch(t: number): number {
  const x = t - LATCH
  if (x <= 0) return 0
  const k = clamp(x / 0.25)
  return MathUtils.degToRad(-28) * (1 - (1 - clamp(x / 0.12)) ** 3) + Math.sin(k * Math.PI * 3) * 0.12 * (1 - k)
}

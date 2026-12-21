/**
 * Полёт коробки с полки на стол (BoxFlight.kt, BoxPainter.kt): корешок выдвигается и наклоняется, коробка летит
 * дугой, поворачиваясь, и ложится на сукно обложкой вверх, чуть от нас, — под обложкой виден корешок.
 * Единицы сцены: x вправо, y вниз, z к нам. Коробка: ширина обложки 1, высота 1/aspect, толщина thick.
 */
export type V3 = readonly [number, number, number]
export type Quat = readonly [number, number, number, number]
export interface Rect { left: number; top: number; width: number; height: number }
export interface Pose { x: number; y: number; z: number; scale: number; q: Quat }

const mul = ([aw, ax, ay, az]: Quat, [w, x, y, z]: Quat): Quat => [
  aw * w - ax * x - ay * y - az * z, aw * x + ax * w + ay * z - az * y, aw * y - ax * z + ay * w + az * x, aw * z + ax * y - ay * x + az * w,
]
export function turn([w, x, y, z]: Quat, [vx, vy, vz]: V3): V3 {
  const tx = 2 * (y * vz - z * vy), ty = 2 * (z * vx - x * vz), tz = 2 * (x * vy - y * vx)
  return [vx + w * tx + (y * tz - z * ty), vy + w * ty + (z * tx - x * tz), vz + w * tz + (x * ty - y * tx)]
}
const axis = (x: number, y: number, z: number, a: number): Quat => [Math.cos(a / 2), x * Math.sin(a / 2), y * Math.sin(a / 2), z * Math.sin(a / 2)]
function slerp(a: Quat, b: Quat, t: number): Quat {
  let d = a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3]
  const s = d < 0 ? -1 : 1
  d = Math.min(1, Math.abs(d))
  const th = Math.acos(d)
  const [k0, k1] = d > 0.9995 ? [1 - t, s * t] : [Math.sin((1 - t) * th) / Math.sin(th), (s * Math.sin(t * th)) / Math.sin(th)]
  const q = a.map((v, i) => v * k0 + b[i] * k1) as unknown as [number, number, number, number]
  const l = Math.hypot(...q)
  return [q[0] / l, q[1] / l, q[2] / l, q[3] / l]
}
const clamp = (v: number, a = 0, b = 1) => Math.min(b, Math.max(a, v))
export const cubic = (x: number) => (x < 0.5 ? 4 * x * x * x : 1 - (-2 * x + 2) ** 3 / 2)

const TILT = (38 * Math.PI) / 180
/** на полке: к нам корешок, ширина обложки идёт вдоль полки вверх */
const SHELF = mul(axis(0, 0, 1, -Math.PI / 2), axis(1, 0, 0, Math.PI / 2))
/** на столе: обложка к нам, верхний край дальше */
const REST = axis(1, 0, 0, TILT)
const LIGHT: V3 = (() => { const v = [-0.4, -0.75, 0.55]; const l = Math.hypot(...v); return [v[0] / l, v[1] / l, v[2] / l] })()
const dot = (a: V3, b: V3) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
const REST_LIGHT = dot(turn(REST, [0, 0, 1]), LIGHT)

export const CORNERS: V3[] = [[-1, -1, -1], [1, -1, -1], [1, 1, -1], [-1, 1, -1], [-1, -1, 1], [1, -1, 1], [1, 1, 1], [-1, 1, 1]]

/** Грани: углы картинки по порядку (лево-верх, право-верх, право-низ, лево-низ) и нормаль. */
export const FACES: { at: [number, number, number, number]; n: V3; skin: 'cover' | 'spine' | 'cap' | 'side' | 'back' }[] = [
  { at: [4, 5, 6, 7], n: [0, 0, 1], skin: 'cover' },
  { at: [7, 6, 2, 3], n: [0, 1, 0], skin: 'spine' },
  { at: [0, 1, 5, 4], n: [0, -1, 0], skin: 'cap' },
  { at: [5, 1, 2, 6], n: [1, 0, 0], skin: 'side' },
  { at: [0, 4, 7, 3], n: [-1, 0, 0], skin: 'side' },
  { at: [1, 0, 3, 2], n: [0, 0, -1], skin: 'back' },
]

/** Яркость грани под лампой; лежащая обложка показывает ровно свои цвета. */
export const lit = (q: Quat, n: V3) => clamp(0.55 + (0.45 * Math.max(0, dot(turn(q, n), LIGHT))) / REST_LIGHT, 0.45, 1.12)

export interface Flight {
  aspect: number
  thick: number
  source: Rect
  target: Rect
  /** размер сцены: от него глубина перспективы */
  w: number
  h: number
}

export const flyOf = (p: number) => clamp((clamp(p) - 0.22) / 0.78)

function poseAt(f: Flight, progress: number, land: number, settle: readonly [number, number]): Pose {
  const { source: s, target: t } = f
  const height = 1 / f.aspect
  const rest = Math.min(t.width, t.height / (height * Math.cos(TILT) + f.thick * Math.sin(TILT)))
  const start = s.height
  const pull = clamp(clamp(progress) / 0.3)
  const fly = flyOf(progress)
  const e = cubic(fly)
  const px = s.left + s.width / 2, py = s.top + s.height / 2 - pull * s.height * 0.18
  const fx = t.left + t.width / 2 + settle[0], fy = t.top + t.height / 2 + settle[1]
  const cx = (px + fx) / 2, cy = Math.min(py, fy) - t.height * 0.55
  const k = 1 - e
  const x = k * k * px + 2 * e * k * cx + e * e * fx
  let y = k * k * py + 2 * e * k * cy + e * e * fy
  const z = pull * s.height * 1.2 * k + Math.sin(Math.PI * e) * t.height * 0.9
  const tip = mul(axis(1, 0, 0, -0.3 * Math.sin(Math.PI * pull * 0.8)), SHELF)
  let q = mul(axis(0, 0, 1, -0.25 * Math.sin(Math.PI * fly)), slerp(tip, REST, cubic(clamp((fly - 0.05) / 0.9))))
  if (land < 1 && fly >= 1) {
    const ts = clamp(land) * 0.65
    y -= Math.abs(Math.sin(ts * 22)) * Math.exp(-ts * 14) * t.height * 0.06
    q = mul(mul(q, axis(1, 0, 0, Math.sin(ts * 26) * Math.exp(-ts * 12) * 0.06)), axis(0, 0, 1, Math.sin(ts * 19) * Math.exp(-ts * 12) * 0.035))
  }
  return { x, y, z, scale: start + (rest - start) * e, q }
}

/** Углы коробки на экране, с перспективой. */
export function outline(f: Flight, p: Pose): [number, number][] {
  const focal = f.h * 1.5
  return CORNERS.map(([x, y, z]) => {
    const [dx, dy, dz] = turn(p.q, [(x / 2) * p.scale, (y / 2 / f.aspect) * p.scale, ((z * f.thick) / 2) * p.scale])
    const k = focal / (focal - (p.z + dz))
    return [f.w / 2 + (p.x + dx - f.w / 2) * k, f.h / 2 + (p.y + dy - f.h / 2) * k]
  })
}
export function bounds(pts: [number, number][]) {
  const xs = pts.map((p) => p[0]), ys = pts.map((p) => p[1])
  const l = Math.min(...xs), r = Math.max(...xs), t = Math.min(...ys), b = Math.max(...ys)
  return { cx: (l + r) / 2, cy: (t + b) / 2, l, r, t, b }
}

/** Поправка, чтобы лежащая коробка была ровно по центру своего места тем, что видно на экране. */
export function settleOf(f: Flight): readonly [number, number] {
  const rest = poseAt(f, 1, 1, [0, 0])
  const b = bounds(outline(f, rest))
  return [rest.x - b.cx, rest.y - b.cy]
}

export const pose = (f: Flight, progress: number, land = 1, settle = settleOf(f)) => poseAt(f, progress, land, settle)

/** matrix3d коробки, у которой ширина обложки в вёрстке — base. */
export function cssMatrix(p: Pose, base: number): string {
  const k = p.scale / base
  const c = [turn(p.q, [1, 0, 0]), turn(p.q, [0, 1, 0]), turn(p.q, [0, 0, 1])]
  const m = c.flatMap((v) => [v[0] * k, v[1] * k, v[2] * k, 0])
  return `matrix3d(${[...m, p.x, p.y, p.z, 1].map((v) => v.toFixed(5)).join(',')})`
}

/** Место грани в коробке (размеры в вёрстке): из плоской картинки w×h. */
export function faceMatrix(at: readonly number[], n: V3, size: V3): string {
  const corner = (i: number): V3 => [(CORNERS[i][0] * size[0]) / 2, (CORNERS[i][1] * size[1]) / 2, (CORNERS[i][2] * size[2]) / 2]
  const [o, r, , d] = at.map(corner)
  const unit = (a: V3, b: V3) => { const v = [b[0] - a[0], b[1] - a[1], b[2] - a[2]]; const l = Math.hypot(...v) || 1; return v.map((x) => x / l) }
  return `matrix3d(${[...unit(o, r), 0, ...unit(o, d), 0, ...n, 0, ...o, 1].join(',')})`
}

/** Тень на сукне: след лежащей коробки, сдвинутый от лампы; пока коробка высоко — бледнее, шире и мягче. */
export function shadowOf(f: Flight, progress: number, settle: readonly [number, number]) {
  const fly = flyOf(progress)
  const rest = poseAt(f, 1, 1, settle)
  const now = poseAt(f, progress, 1, settle)
  const pts = outline(f, rest)
  const b = bounds(pts)
  const reach = rest.scale * 0.06
  const grow = 0.78 + 0.22 * fly
  return {
    points: hull(pts),
    dx: (now.x - rest.x) * 0.5 + reach,
    dy: (now.y - rest.y) * 0.12 + reach * 1.3,
    cx: b.cx,
    cy: b.cy,
    grow,
    blur: rest.scale * (0.03 + 0.16 * (1 - fly)),
    alpha: (150 / 255) * fly * fly,
  }
}

function hull(pts: [number, number][]): [number, number][] {
  const list = [...pts].sort((a, b) => a[0] - b[0] || a[1] - b[1])
  const cross = (o: number[], a: number[], b: number[]) => (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0])
  const half = (src: [number, number][]) => {
    const out: [number, number][] = []
    for (const p of src) {
      while (out.length >= 2 && cross(out[out.length - 2], out[out.length - 1], p) <= 0) out.pop()
      out.push(p)
    }
    return out.slice(0, -1)
  }
  return [...half(list), ...half([...list].reverse())]
}

/** Где коробка стоит на полке, в единицах сцены. Коробка за краем окна (или её нет на виду) вылетает из середины шкафа. */
export function shelfRect(id: string, stage: { h: number; scale: number }): Rect {
  const root = document.getElementById('stage')?.getBoundingClientRect()
  const win = document.getElementById('win')?.getBoundingClientRect()
  const boxes = [...document.querySelectorAll<HTMLElement>(`#cab [data-id="${CSS.escape(id)}"]`)].map((el) => ({ el, r: el.getBoundingClientRect() }))
  // Игра может стоять и на своей полке, и сбоку: берём ту, что видна.
  const seen = boxes.find(({ el, r }) => r.height > 0 && (el.classList.contains('face') || (win && r.bottom > win.top + 4 && r.top < win.bottom - 4)))
  if (!root || !seen) return { left: 183, top: Math.min(300, stage.h / 2 - 60), width: 24, height: 76 }
  const { r } = seen
  return { left: (r.left - root.left) / stage.scale, top: (r.top - root.top) / stage.scale, width: r.width / stage.scale, height: r.height / stage.scale }
}

/** Открытая игра в той же комнате: стол поворачивает сукно к игроку, предметы идут на места, коробка ложится (HomeMove.kt, HomeOpened.kt). */
import { pose, type Pose, turn, type V3 } from '../boxFlight'
import { artBounds, type Draw, focusedTable, ROW, type Stage } from './cabinet'
import { projection, type Projection, type Rect, type Vec } from './projection'
import { Felt, FELT_BACK, FELT_FAR, FELT_FRONT, FELT_NEAR, seat } from './seat'

const CABINET_BACK = 1.9
/** Наклон сукна под открытой игрой: коробка, повёрнутая корешком к нам (38°), лежит на нём плашмя. */
const OPEN_SLOPE = Math.tan((38 * Math.PI) / 180)
export const TABLE_DEPTH = 0.42
const DUSK = 0.62
const ARRIVES_AT = 0.93
const CABINET = /^(Cubby|Beam|Spine|Side|Label|Sign)_/

const clamp = (v: number, a = 0, b = 1) => Math.min(b, Math.max(a, v))
const mix = (a: number, b: number, t: number) => a + (b - a) * t
const mixRect = (a: Rect, b: Rect, t: number): Rect => ({ x: mix(a.x, b.x, t), y: mix(a.y, b.y, t), w: mix(a.w, b.w, t), h: mix(a.h, b.h, t) })
/** cubic-bezier(.42, 0, .2, 1), та же кривая, что у полёта в APK: здесь довольно плавной S. */
const part = (t: number, from: number, to: number) => {
  const x = clamp((t - from) / (to - from))
  return x < 0.5 ? 4 * x * x * x : 1 - (-2 * x + 2) ** 3 / 2
}
const hop = (e: number) => Math.sin(Math.PI * e)

/** Насколько приехали таблички открытой игры. */
export const arrived = (p: number) => 1 - (1 - clamp((p - ARRIVES_AT) / (1 - ARRIVES_AT))) ** 2
/** Надписи проступают, когда их таблички почти на месте. */
export const lettering = (p: number) => clamp((arrived(p) - 0.85) / 0.15)

function scaled(r: Rect, px: number, py: number, k: number, dy: number): Rect {
  return { x: px + (r.x - px) * k, y: py + (r.y - py) * k + dy, w: r.w * k, h: r.h * k }
}
const shiftOf = (s: Stage) => -140 + 2 * s.cutRows * ROW + s.midSel - s.mid

/** Дальний край сукна уходит вглубь и опустился бы на экране: стол подрастает ровно настолько, чтобы край остался на своей линии. */
function laid(d: Draw, p: number, s: Stage, lens: Projection): Draw {
  const to = mixRect(d.rect, focusedTable(s), p)
  const mid = s.h / 2
  const cy = to.y + to.h / 2
  const near = cy + FELT_NEAR * to.h
  const far = cy - FELT_FAR * to.h
  let depth = d.depth
  let height = to.h
  for (let i = 0; i < 6; i++) {
    const back = d.z - FELT_BACK * depth
    height = (near - mid + (mid - far) / lens.shrink(d.z, back)) / (FELT_NEAR + FELT_FAR)
    const slope = (((FELT_NEAR + FELT_FAR) * height * lens.perPixel(d.z)) / (FELT_BACK - FELT_FRONT)) * OPEN_SLOPE
    depth = mix(d.depth, slope, p)
  }
  const grown = mix(to.h, height, p)
  return { ...d, rect: { ...to, y: near - (0.5 + FELT_NEAR) * grown, h: grown }, depth }
}

/** Где предмет комнаты, когда игра открыта на p. */
export function moved(d: Draw, p: number, s: Stage, lens = projection(390, s.h)): Draw {
  if (p <= 0) return d
  if (d.node === 'Wall') return { ...d, rect: scaled(d.rect, 195, s.h / 2, 1 + 0.08 * p, 0), z: d.z - CABINET_BACK * p }
  if (d.node === 'Table') return laid(d, p, s, lens)
  if (CABINET.test(d.node)) return { ...d, rect: scaled(d.rect, 195, 580 + s.mid, 1 + p, shiftOf(s) * p), z: d.z - CABINET_BACK * p }
  return d
}

/** Полумрак над полками позади открытой игры. */
export function dusk(p: number, s: Stage): Draw {
  const r = scaled({ x: 0, y: 84 + s.mid, w: 390, h: 420 }, 195, 580 + s.mid, 1 + p, shiftOf(s) * p)
  return { node: 'Veil', rect: { ...r, x: r.x - r.w * 0.1, w: r.w * 1.2 }, z: 0.26 - CABINET_BACK * p, depth: 0.01, light: DUSK * p }
}

/** Таблички и кнопки открытой игры въезжают с ближнего края экрана. */
export function arriving(d: Draw, p: number, h: number): Draw {
  const away = (1 - arrived(p)) * h * (d.rect.y + d.rect.h / 2 < h * 0.6 ? -0.36 : 0.2)
  return { ...d, rect: { ...d.rect, y: d.rect.y + away } }
}

const ICONS: [string, number, number][] = [['Meeple', 11, 365], ['Hourglass', 11, 460], ['Weight', 337, 365], ['Age', 337, 460]]
const MEDALS: [number, number][] = [[54, 365], [54, 460], [289, 365], [289, 460]]
const SWEPT = ['Cards', 'Played', 'Owner', 'Die']
const MEDAL_DEPTH = 0.22

/** Предметы фильтров идут к коробке, лишние съезжают к игроку, медали въезжают с боков. from — как они стояли в покое. */
export function openedProps(lens: Projection, p: number, table: Draw, from: Map<string, Draw>, s: Stage): Draw[] {
  const out: Draw[] = []
  for (const [node, x, y] of ICONS) {
    const start = from.get(node)
    if (!start) continue
    const e = part(p, 0.04, 0.9)
    const end = seat(lens, table, { node, rect: artBounds(node, { x, y: y + s.midSel, w: 39, h: 45 }, false), z: 0.6, depth: 0.125, lit: true })
    const rect = mixRect(start.rect, end.rect, e)
    out.push({ ...end, rect: { ...rect, y: rect.y - 10 * hop(e) }, z: mix(start.z, end.z, e) + 0.45 * hop(e), depth: mix(start.depth, end.depth, e), light: mix(start.light ?? 1, 1, e) })
  }
  for (const node of SWEPT) {
    const start = from.get(node)
    const e = part(p, 0, 0.62)
    if (start && e < 1) out.push({ ...start, rect: { ...start.rect, y: start.rect.y + e * 330 }, z: start.z + 0.4 * Math.min(1, e * 5) })
  }
  MEDALS.forEach(([x, y], i) => {
    const e = part(p, 0.42 + 0.06 * (i % 2), 0.94 + 0.06 * (i % 2))
    if (e <= 0) return
    const r = artBounds('Played', { x, y: y + s.midSel, w: 44, h: 44 })
    out.push(coin(lens, table, `Stat_${i}`, { ...r, x: r.x + (i < 2 ? -1 : 1) * 130 * (1 - e) }, 0.5 * hop(e)))
  })
  return out
}

/** Монета лежит на наклонном сукне, но прямо смотрится полным кругом рисунка. */
function coin(lens: Projection, table: Draw, node: string, rect: Rect, lift: number): Draw {
  const felt = new Felt(lens, table)
  const n = felt.normal
  const at = felt.under(lens, rect.x + rect.w / 2, rect.y + rect.h / 2, MEDAL_DEPTH * 0.284 + lift)
  const k = lens.perPixel(at[2])
  const h = rect.h * k
  return {
    node, rect, z: at[2], depth: MEDAL_DEPTH, lit: true,
    model: [rect.w * k, 0, 0, 0, 0, h, -h / felt.rise, 0, 0, n[1] * MEDAL_DEPTH, n[2] * MEDAL_DEPTH, 0, ...at, 1],
  }
}

/** Три части тёмной плашки с латунным кантом: края сохраняют скругление при любой ширине. */
export function slab(index: number, r: Rect): Draw[] {
  const end = Math.min(12, r.w / 2)
  const piece = (name: string, x: number, w: number): Draw => ({ node: `Slab_${index}_${name}`, rect: { x, y: r.y, w, h: r.h }, z: SLAB_Z, depth: 0.07 })
  return [piece('Left', r.x, end), piece('Middle', r.x + end, r.w - 2 * end), piece('Right', r.x + r.w - end, end)]
}
export const SLAB_Z = 0.56
const SPINE_Z = 0.075

export interface OpenBox { aspect: number; thick: number; source: { left: number; top: number; width: number; height: number }; land: number }

/** На столе крышка смотрит на лампу, а корешок от неё: это возвращает краскам их цвет. */
const LYING = [0.66, 2.3, 1.4]
export const OPEN_PARTS = ['Open_Cover', 'Open_Spine', 'Open_Body']

/** Коробка в полёте и на сукне. */
export function boxDraws(lens: Projection, box: OpenBox, p: number, table: Draw, s: Stage): Draw[] {
  const f = { aspect: box.aspect, thick: box.thick, source: box.source, target: { left: 125, top: 360 + s.midSel, width: 140, height: 140 }, w: 390, h: s.h }
  const t = clamp(p)
  const tall = 1 / f.aspect
  const rest = pose(f, 1, 1, [0, 0])
  // Плоскость, в пикселях которой считается полёт: сначала полка, в конце та, где коробка ложится на сукно.
  const felt = new Felt(lens, table)
  const clear = (z: number) => felt.above([0, (s.h / 2 - rest.y) * lens.perPixel(z), z]) - (f.thick * rest.scale * lens.perPixel(z)) / 2
  const onFelt = clear(0) / (clear(0) - clear(1))
  const start = pose(f, 0, 1, [0, 0])
  const inShelf = SPINE_Z - (tall * start.scale * lens.perPixel(SPINE_Z)) / 2
  const e = part(t, 0.22, 1)
  const plane = mix(inShelf, onFelt, e)
  const toRoom = (v: V3, z: number): Vec => {
    const k = lens.perPixel(z)
    return [(v[0] - 195) * k, (s.h / 2 - v[1]) * k, z + v[2] * k]
  }
  const seen: [number, number][] = []
  for (const a of [-0.5, 0.5]) for (const b of [-0.5, 0.5]) for (const c of [-0.5, 0.5]) {
    const d = turn(rest.q, [a * rest.scale, b * tall * rest.scale, c * f.thick * rest.scale])
    seen.push(lens.project(toRoom([rest.x + d[0], rest.y + d[1], rest.z + d[2]], onFelt), { x: 0, y: 0 }))
  }
  const middle = (i: 0 | 1) => (Math.min(...seen.map((v) => v[i])) + Math.max(...seen.map((v) => v[i]))) / 2
  const settle = [rest.x - middle(0), rest.y - middle(1)] as const
  const k = mix(lens.perPixel(SPINE_Z) / lens.perPixel(inShelf), 1, e)
  const raw = pose(f, t, box.land, settle)
  const at: Pose = { ...raw, x: 195 + (raw.x - 195) * k, y: s.h / 2 + (raw.y - s.h / 2) * k, scale: raw.scale * k }
  const unit = lens.perPixel(plane) * at.scale
  const axis = (v: V3) => { const [x, y, z] = turn(at.q, v); return [x * unit, -y * unit, z * unit] }
  const x = axis([1, 0, 0]), y = axis([0, -tall, 0]), z = axis([0, 0, f.thick])
  const o = toRoom([at.x, at.y, at.z], plane)
  const model = [...x, 0, ...y, 0, ...z, 0, o[0] + z[0] / 2, o[1] + z[1] / 2, o[2] + z[2] / 2, 1]
  return OPEN_PARTS.map((node, i) => ({ node, rect: { x: at.x, y: at.y, w: 1, h: 1 }, z: plane, depth: 1, light: mix(1, LYING[i], e), lit: true, model }))
}

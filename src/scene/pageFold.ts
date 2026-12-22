/** Где на предмете лежит лист, в долях его ширины и высоты: корешок слева, свободный край справа. */
export interface Sheet { left: number; right: number; top: number; bottom: number }
export interface Fold { ox: number; oy: number; dx: number; dy: number; fold: number; roll: number }

/** Лист огибает лежащий валик: слева от сгиба он ещё лежит, остальное ушло через валик назад (PageTurn.kt). */
export function foldAt(t: number, w: number, h: number, s: Sheet): Fold {
  const wide = w * (s.right - s.left)
  const roll = wide * 0.13 * Math.max(0.02, Math.min(1, t * 5, (1 - t) * 4))
  const tilt = 0.2 * Math.sin(Math.PI * t)
  return { ox: w * s.left, oy: h / 2, dx: Math.cos(tilt), dy: Math.sin(tilt), fold: wide - (wide + roll) * t, roll }
}

/** Отрезок листа на прямой, что идёт вдоль сгиба на расстоянии [s] от корешка; null — листа там нет. */
function across(f: Fold, s: number, x0: number, x1: number, y0: number, y1: number): [number, number] | null {
  // Точка прямой: o + d·s + e·(−dy, dx)
  const px = f.ox + f.dx * s, py = f.oy + f.dy * s
  let lo = -1e6, hi = 1e6
  const cut = (p: number, v: number, a: number, b: number) => {
    if (Math.abs(v) < 1e-6) { if (p < a || p > b) hi = -1e7; return }
    const u = (a - p) / v, w = (b - p) / v
    lo = Math.max(lo, Math.min(u, w))
    hi = Math.min(hi, Math.max(u, w))
  }
  cut(px, -f.dy, x0, x1)
  cut(py, f.dx, y0, y1)
  return lo < hi ? [lo, hi] : null
}

/** Лицо листа, что уже поднимается на валик, но ещё не ушло за него: полоска от сгиба, [точка на экране, расстояние от сгиба]. */
export function rising(f: Fold, x0: number, x1: number, y0: number, y1: number): [number, number][] {
  const near: [number, number][] = [], far: [number, number][] = []
  for (let i = 0; i <= 12; i++) {
    const a = (Math.PI / 2) * (i / 12)
    const e = across(f, f.fold + f.roll * a, x0, x1, y0, y1)
    if (!e) break
    const d = f.roll * Math.sin(a)
    near.push(spot(f, d, e[0]))
    far.push(spot(f, d, e[1]))
  }
  return [...near, ...far.reverse()]
}
export const spot = (f: Fold, d: number, e: number): [number, number] => [f.ox + f.dx * (f.fold + d) - f.dy * e, f.oy + f.dy * (f.fold + d) + f.dx * e]

const PAPER = [237, 202, 138]
const tone = (k: number) => `rgb(${PAPER.map((v) => Math.min(255, Math.round(v * k))).join(',')})`

/** Рисует тень под сгибом и оборот листа; [left] — запас холста слева, куда лист перелетает. */
export function drawTurn(g: CanvasRenderingContext2D, t: number, w: number, h: number, s: Sheet, left: number, dots: number) {
  g.setTransform(dots, 0, 0, dots, left * dots, 0)
  g.clearRect(-left, 0, w + left, h)
  if (t <= 0 || t >= 1) return
  const f = foldAt(t, w, h, s)
  const [x0, x1, y0, y1] = [w * s.left, w * s.right, h * s.top, h * s.bottom]
  const { roll } = f
  const at = (d: number, e: number) => spot(f, d, e)
  const ramp = (from: number, to: number) => {
    const [ax, ay] = at(from, 0), [bx, by] = at(to, 0)
    return g.createLinearGradient(ax, ay, bx, by)
  }
  // Страница под сгибом лежит в его тени.
  g.save()
  g.beginPath()
  g.rect(x0, y0, x1 - x0, y1 - y0)
  g.clip()
  const far = roll * 3.5 + 12
  const under = ramp(0, far)
  const dark = 0.55 * Math.min(1, roll / 12)
  for (let i = 0; i <= 8; i++) {
    const d = (far * i) / 8
    under.addColorStop(i / 8, `rgba(0,0,0,${i === 8 ? 0 : dark * Math.exp(-Math.max(d - roll * 0.7, 0) / (roll * 0.9 + 3))})`)
  }
  g.fillStyle = under
  g.beginPath()
  for (const [d, e] of [[0, -h * 2], [far, -h * 2], [far, h * 2], [0, h * 2]] as const) g.lineTo(...at(d, e))
  g.fill()
  g.restore()
  // Лицо на валике темнеет к его гребню, чужая тень на него не ложится.
  const up = rising(f, x0, x1, y0, y1)
  if (up.length > 2) {
    g.beginPath()
    for (const p of up) g.lineTo(...p)
    g.closePath()
    g.globalCompositeOperation = 'destination-out'
    g.fillStyle = '#000'
    g.fill()
    g.globalCompositeOperation = 'source-over'
    const crest = ramp(0, roll)
    crest.addColorStop(0, 'rgba(20,8,0,0)')
    crest.addColorStop(1, 'rgba(20,8,0,.45)')
    g.fillStyle = crest
    g.fill()
  }
  // Оборот: каждая полоска вдоль сгиба лежит там, куда её завернул валик.
  const reach = (x1 - x0) * 1.1 + Math.abs(f.dy) * h
  const above: [number, number][] = [], below: [number, number][] = []
  const strip = (d: number) => {
    const over = d < 0 ? Math.PI * roll - d : roll * (Math.PI - Math.asin(Math.min(1, d / roll)))
    const e = across(f, f.fold + over, x0, x1, y0, y1)
    if (e) { above.push(at(d, e[0])); below.push(at(d, e[1])) }
  }
  const STEPS = 90
  for (let i = 0; i <= STEPS; i++) strip(-reach + (reach * i) / STEPS)
  for (let i = 1; i <= 14; i++) strip(roll * Math.sin((Math.PI / 2) * (i / 14)))
  if (above.length < 2) return
  const back = ramp(-reach, roll)
  const whole = reach + roll
  const stop = (d: number, k: number) => back.addColorStop(Math.min(1, Math.max(0, (d + reach) / whole)), tone(k))
  for (let i = 0; i <= 6; i++) { const d = -roll * 4 * (1 - i / 6); stop(d, 0.97 + 0.1 * Math.exp(d / (roll * 0.8))) }
  for (let i = 1; i <= 8; i++) { const b = i / 8; stop(roll * b, 0.42 + 0.65 * Math.sqrt(1 - b * b)) }
  g.save()
  g.beginPath()
  for (const p of above) g.lineTo(...p)
  for (const p of below.reverse()) g.lineTo(...p)
  g.closePath()
  g.fillStyle = back
  g.shadowColor = 'rgba(20,8,0,.6)'
  g.shadowBlur = 22 * dots
  g.fill()
  g.restore()
}

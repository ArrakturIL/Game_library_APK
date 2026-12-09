/**
 * Песок в песочных часах, нарисованный на canvas поверх колбы (картинка 246×500).
 * Песок плотный и зернистый, лежит по законам тяжести: в верхней колбе воронка, внизу горка,
 * между ними струйка из отдельных песчинок. Блики стекла рисуются поверх песка, будто он за стеклом.
 */

// полуширина колбы изнутри по высоте (координаты картинки 246×500), снято с рисунка
const PROFILE: [number, number][] = [
  [118, 34], [124, 52], [132, 62], [145, 67], [160, 68], [180, 66], [198, 60], [212, 51], [226, 39], [240, 25], [252, 13], [261, 7], [267, 4.5],
  [271, 4.5], [277, 8], [286, 16], [298, 29], [312, 44], [328, 57], [346, 66], [366, 70], [384, 70], [398, 66], [408, 57], [415, 44], [420, 26], [422, 12],
]
const CX = 123
const NECK = 269
const TOP: [number, number] = [118, 267]
const BOT: [number, number] = [271, 422]
const FILL = 0.72 // весь песок занимает такую долю меньшей колбы

function halfW(y: number) {
  if (y <= PROFILE[0][0] || y >= PROFILE[PROFILE.length - 1][0]) return 0
  for (let i = 1; i < PROFILE.length; i++) {
    const [y1, w1] = PROFILE[i]
    if (y <= y1) {
      const [y0, w0] = PROFILE[i - 1]
      const t = (y - y0) / (y1 - y0)
      return w0 + (w1 - w0) * (t * t * (3 - 2 * t))
    }
  }
  return 0
}

/** Объём «тела вращения» от пола колбы на высоту u (в пикселях картинки). */
function volumeTable(bulb: [number, number], g: 1 | -1) {
  const floor = g === 1 ? bulb[1] : bulb[0]
  const len = bulb[1] - bulb[0]
  const acc: number[] = [0]
  for (let u = 1; u <= len; u++) {
    const w = halfW(floor - g * (u - 0.5))
    acc.push(acc[u - 1] + w * w)
  }
  return { floor, acc }
}
function levelFor(tbl: { acc: number[] }, v: number) {
  const a = tbl.acc
  if (v <= 0) return 0
  for (let u = 1; u < a.length; u++) if (a[u] >= v) return u - 1 + (v - a[u - 1]) / (a[u] - a[u - 1])
  return a.length - 1
}

function grainPattern(ctx: CanvasRenderingContext2D, scale: number) {
  const S = Math.round(128 * scale)
  const c = document.createElement('canvas')
  c.width = c.height = S
  const g = c.getContext('2d')!
  g.fillStyle = '#D4A257'
  g.fillRect(0, 0, S, S)
  // мягкие пятна: песок не однотонный
  for (let i = 0; i < 40; i++) {
    const x = Math.random() * S
    const y = Math.random() * S
    const r = (6 + Math.random() * 14) * scale
    const gr = g.createRadialGradient(x, y, 0, x, y, r)
    const light = Math.random() < 0.5
    gr.addColorStop(0, light ? 'rgba(240,200,130,.35)' : 'rgba(170,115,50,.3)')
    gr.addColorStop(1, 'rgba(0,0,0,0)')
    g.fillStyle = gr
    g.fillRect(x - r, y - r, r * 2, r * 2)
  }
  // мелкие песчинки, близкие по тону
  const tones = ['#E6BC73', '#C99347', '#DDB066', '#B98540', '#EDCB8A', '#CFA05A']
  const n = Math.round((S * S) / (scale * scale) * 0.9)
  for (let i = 0; i < n; i++) {
    g.fillStyle = tones[(Math.random() * tones.length) | 0]
    const r = (0.22 + Math.random() * 0.3) * scale
    g.fillRect(Math.random() * S, Math.random() * S, r * 2, r * 2)
  }
  return ctx.createPattern(c, 'repeat')!
}

/** Блики стекла из самой картинки: светлые места колбы — белым с прозрачностью. */
function glassHighlights(img: HTMLImageElement, w: number, h: number) {
  const c = document.createElement('canvas')
  c.width = w
  c.height = h
  const g = c.getContext('2d', { willReadFrequently: true })!
  g.drawImage(img, 0, 0, w, h)
  const d = g.getImageData(0, 0, w, h)
  const p = d.data
  for (let i = 0; i < p.length; i += 4) {
    const lum = 0.3 * p[i] + 0.59 * p[i + 1] + 0.11 * p[i + 2]
    const mx = Math.max(p[i], p[i + 1], p[i + 2])
    const sat = mx ? (mx - Math.min(p[i], p[i + 1], p[i + 2])) / mx : 0
    const k = sat < 0.3 ? Math.max(0, Math.min(1, (lum - 182) / 55)) : 0
    p[i] = p[i + 1] = p[i + 2] = 255
    p[i + 3] = Math.round(255 * Math.pow(k, 1.3) * 0.95)
  }
  g.putImageData(d, 0, 0)
  return c
}

interface Grain { x: number; y: number; v: number; c: string }

export interface SandState {
  /** доля песка в колбе, которая сейчас сверху (0..1) */
  top: number
  running: boolean
  /** часы перевёрнуты относительно картинки (верх картинки внизу) */
  upside: boolean
}

export function createSand(canvas: HTMLCanvasElement, img: HTMLImageElement, get: () => SandState) {
  const ctx = canvas.getContext('2d')!
  let s = 1
  let pattern: CanvasPattern | null = null
  let hl: HTMLCanvasElement | null = null
  const grains: Grain[] = []
  const tones = ['#F1D08A', '#E2B567', '#C99446', '#FBE6B5']
  const vTop = volumeTable(TOP, 1)
  const cap = Math.min(vTop.acc[vTop.acc.length - 1], volumeTable(BOT, 1).acc.at(-1)!) * FILL

  const size = () => {
    const dpr = Math.min(window.devicePixelRatio || 1, 3)
    const w = Math.round(canvas.clientWidth * dpr)
    const h = Math.round(canvas.clientHeight * dpr)
    if (!w || !h || (w === canvas.width && h === canvas.height && pattern)) return
    canvas.width = w
    canvas.height = h
    s = w / 246
    pattern = grainPattern(ctx, Math.max(1, dpr * 0.9))
    hl = glassHighlights(img, w, h)
  }

  /** Контур песка в колбе: от пола на высоту level, поверхность — воронка (dip<0) или горка (dip>0). */
  const sandPath = (bulb: [number, number], g: 1 | -1, level: number, dip: number) => {
    const floor = g === 1 ? bulb[1] : bulb[0]
    const p = new Path2D()
    const yAt = (u: number) => (floor - g * u) * s
    const surfW = halfW(floor - g * level)
    const steps = 40
    // одна сторона от пола до поверхности
    p.moveTo(CX * s, yAt(0))
    for (let u = 0; u <= level; u += 1) p.lineTo((CX - halfW(floor - g * u)) * s, yAt(u))
    // поверхность
    for (let i = 0; i <= steps; i++) {
      const t = -1 + (2 * i) / steps
      const shape = dip > 0 ? 1 - Math.abs(t) : 1 - t * t
      const uu = Math.max(0, level + dip * shape)
      const x = CX + t * Math.min(surfW, halfW(floor - g * uu) || surfW)
      p.lineTo(x * s, yAt(uu))
    }
    for (let u = level; u >= 0; u -= 1) p.lineTo((CX + halfW(floor - g * u)) * s, yAt(u))
    p.closePath()
    const surf = new Path2D()
    for (let i = 0; i <= steps; i++) {
      const t = -1 + (2 * i) / steps
      const shape = dip > 0 ? 1 - Math.abs(t) : 1 - t * t
      const uu = Math.max(0, level + dip * shape)
      const x = CX + t * Math.min(surfW, halfW(floor - g * uu) || surfW)
      if (i) surf.lineTo(x * s, yAt(uu))
      else surf.moveTo(x * s, yAt(uu))
    }
    return { p, surf, surfY: (t: number) => yAt(Math.max(0, level + dip * (dip > 0 ? 1 - Math.abs(t) : 1 - t * t))) }
  }

  const paintSand = (path: Path2D, bulb: [number, number], surf?: Path2D) => {
    ctx.save()
    ctx.clip(path)
    ctx.fillStyle = pattern!
    ctx.fill(path)
    if (surf) {
      // освещённая кромка поверхности и тень под ней
      ctx.lineWidth = 2.2 * s
      ctx.strokeStyle = 'rgba(120,75,25,.35)'
      ctx.stroke(surf)
      ctx.lineWidth = 0.9 * s
      ctx.strokeStyle = 'rgba(255,236,190,.75)'
      ctx.stroke(surf)
    }
    // объём: края колбы темнее, середина светлее (свет лампы сверху-слева)
    const x0 = (CX - 72) * s
    const x1 = (CX + 72) * s
    const g = ctx.createLinearGradient(x0, 0, x1, 0)
    g.addColorStop(0, 'rgba(60,32,8,.6)')
    g.addColorStop(0.22, 'rgba(60,32,8,.08)')
    g.addColorStop(0.42, 'rgba(255,235,190,.12)')
    g.addColorStop(0.7, 'rgba(60,32,8,.05)')
    g.addColorStop(1, 'rgba(50,26,6,.65)')
    ctx.fillStyle = g
    ctx.fillRect(x0, bulb[0] * s, x1 - x0, (bulb[1] - bulb[0]) * s)
    // за стеклом: лёгкая дымка и блики стекла поверх
    ctx.fillStyle = 'rgba(235,230,220,.07)'
    ctx.fillRect(x0, bulb[0] * s, x1 - x0, (bulb[1] - bulb[0]) * s)
    if (hl) ctx.drawImage(hl, 0, 0)
    ctx.restore()
  }

  let last = performance.now()
  const draw = (now: number) => {
    size()
    const dt = Math.min(0.05, (now - last) / 1000)
    last = now
    const st = get()
    const g: 1 | -1 = st.upside ? -1 : 1
    // колба, которая сейчас сверху на экране, и та, что снизу
    const upper = st.upside ? BOT : TOP
    const lower = st.upside ? TOP : BOT
    const tU = volumeTable(upper, g)
    const tL = volumeTable(lower, g)
    const vU = cap * st.top
    const vL = cap * (1 - st.top)
    const lU = levelFor(tU, vU)
    const lL = levelFor(tL, vL)
    const flowing = st.running && st.top > 0.0005

    ctx.clearRect(0, 0, canvas.width, canvas.height)
    ctx.drawImage(img, 0, 0, canvas.width, canvas.height)

    const fullU = tU.acc.length - 1
    const dipU = vU > 0 ? -Math.min(lU, (flowing ? 6 : 2) + 10 * (1 - lU / fullU)) * (lU > 3 ? 1 : 0) : 0
    const peak = vL > 0 ? Math.min(14, 3 + lL * 0.4) : 0
    if (vU > 0.5) {
      const su = sandPath(upper, g, lU, dipU)
      paintSand(su.p, upper, su.surf)
    }
    let landY = (g === 1 ? lower[1] : lower[0]) * s
    if (vL > 0.5) {
      const sp = sandPath(lower, g, lL, peak)
      paintSand(sp.p, lower, sp.surf)
      landY = sp.surfY(0)
    }

    // струйка: отдельные песчинки, падают с ускорением, чуть расходятся
    if (flowing) {
      for (let i = 0; i < 7; i++) {
        grains.push({ x: CX * s + (Math.random() - 0.5) * 1.6 * s, y: NECK * s + g * Math.random() * 6 * s, v: (40 + Math.random() * 40) * s, c: tones[(Math.random() * tones.length) | 0] })
      }
    }
    const acc = 900 * s
    ctx.save()
    for (let i = grains.length - 1; i >= 0; i--) {
      const q = grains[i]
      q.v += acc * dt
      q.y += g * q.v * dt
      q.x += (Math.random() - 0.5) * 0.4 * s
      if ((g === 1 && q.y >= landY) || (g === -1 && q.y <= landY)) {
        grains.splice(i, 1)
        continue
      }
      ctx.fillStyle = q.c
      const r = 0.75 * s
      ctx.fillRect(q.x - r, q.y - r, r * 2, r * 2.6)
    }
    if (flowing) {
      // плотная середина струйки у горлышка
      const gr = ctx.createLinearGradient(0, NECK * s, 0, landY)
      gr.addColorStop(0, 'rgba(214,166,88,.95)')
      gr.addColorStop(0.5, 'rgba(214,166,88,.55)')
      gr.addColorStop(1, 'rgba(214,166,88,.25)')
      ctx.fillStyle = gr
      ctx.fillRect(CX * s - 1 * s, Math.min(NECK * s, landY), 2 * s, Math.abs(landY - NECK * s))
      // брызги на горке
      for (let i = 0; i < 3; i++) {
        ctx.fillStyle = tones[(Math.random() * tones.length) | 0]
        ctx.fillRect(CX * s + (Math.random() - 0.5) * 9 * s, landY - g * Math.random() * 2.5 * s, 1.2 * s, 1.2 * s)
      }
    }
    ctx.restore()
  }

  let raf = 0
  const loop = (t: number) => {
    draw(t)
    raf = requestAnimationFrame(loop)
  }
  raf = requestAnimationFrame(loop)
  return () => cancelAnimationFrame(raf)
}

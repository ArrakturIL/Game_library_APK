import { tiltX, tiltY } from '../tilt'
import { Shade } from './gl'
import { isArt, RULES, type Art, type Kind } from './kinds'
import { RELIEF, TOKEN } from './shaders'

/**
 * Свет на листах и кнопках, как в APK (ui/relief): рисунок с картой высот под той же лампой, с боками и мягкой тенью.
 * Разметка остаётся прежней: под содержимое предмета подкладывается холст (data-lit="live").
 * У прокручиваемых листов и полей ввода холста внутри быть не может, им кадр ставится фоном (data-lit="baked").
 */
interface Lit { el: HTMLElement; kind: Kind; canvas: HTMLCanvasElement; baked: boolean; seen: boolean; url?: string }

/** Насколько низко может опуститься лампа, когда телефон кладут на стол. */
const LOW = 0.82
const SOFT = 0.7
const clamp = (v: number, a: number, b: number) => Math.max(a, Math.min(b, v))

/** Лампа над верхом окна в точках самого предмета и куда склонился взгляд. */
export function lampOver(left: number, top: number, w: number, h: number, tx: number, ty: number) {
  const y = clamp(-ty, -0.4, LOW) // покой — телефон в руке, наклон ноль
  return { lamp: [w * (0.5 + tx * 0.24) - left, h * (-0.05 + y * 0.1) - top, w * 0.9] as const, lean: [tx * 0.36, y * 0.25] as const }
}

export const marginOf = (k: Kind) => Math.ceil(isArt(k) ? k.depth * (1.4 + k.lift) : Math.max(0, k.high) * 3.4 + 1)

type Pictures = { art: WebGLTexture; map: WebGLTexture; size: readonly [number, number] }
const pictures = new Map<string, Promise<Pictures | null>>()
const ready = new Map<string, Pictures>()

function load(shade: Shade, k: Art) {
  let p = pictures.get(k.art)
  if (!p) {
    const one = async (src: string) => {
      const img = new Image()
      img.src = src
      await img.decode()
      return img
    }
    p = Promise.all([one(k.art), one(k.map)]).then(([a, m]) => {
      const made = { art: shade.texture(a), map: shade.texture(m), size: [a.naturalWidth, a.naturalHeight] as const }
      ready.set(k.art, made)
      return made
    }).catch(() => null)
    pictures.set(k.art, p)
  }
  return p
}

/** Рисует предмет [w]×[h] точек в [canvas] с полем [margin]; false — картинки ещё не пришли. */
export function paintRelief(k: Kind, canvas: HTMLCanvasElement, w: number, h: number, margin: number, dots: number, at: { left: number; top: number; scale: number }, tilt = [tiltX.get(), tiltY.get()]): boolean {
  const shade = Shade.get()
  if (!shade) return false
  const pics = isArt(k) ? ready.get(k.art) : null
  if (isArt(k) && !pics) return false
  const cw = Math.round((w + 2 * margin) * dots)
  const ch = Math.round((h + 2 * margin) * dots)
  if (canvas.width !== cw || canvas.height !== ch) { canvas.width = cw; canvas.height = ch }
  const { lamp, lean } = lampOver(at.left / at.scale, at.top / at.scale, innerWidth / at.scale, innerHeight / at.scale, tilt[0], tilt[1])
  if (isArt(k))
    return shade.draw(RELIEF, canvas, -margin, -margin, dots, {
      art: pics!.art, heights: pics!.map, size: [w, h], artSize: pics!.size, slice: k.slice ?? [0, 0, 0, 0],
      depth: k.depth, rest: k.rest, lean, lamp, drop: [k.lift, k.shadow * SOFT], calm: k.calm ? 1 : 0, dye: k.dye ?? [0, 0, 0],
    })
  return shade.draw(TOKEN, canvas, -margin, -margin, dots, {
    size: [w, h], radius: Math.min(k.radius, w / 2, h / 2), high: k.high, rim: k.rim, lean, lamp,
    dark: k.dark, metal: k.metal, grain: k.grain, above: k.above, below: k.below, brass: k.brass,
  })
}

const things = new Map<HTMLElement, Lit>()
const stale = new Set<Lit>()
let frame = 0

function mark(t: Lit) {
  stale.add(t)
  if (!frame) frame = requestAnimationFrame(flush)
}
function flush() {
  frame = 0
  const now = [...stale]
  stale.clear()
  now.forEach(paint)
}

function paint(t: Lit) {
  const { el, kind } = t
  const shade = Shade.get()
  if (!shade || !el.isConnected || !t.seen) return
  if (isArt(kind) && !ready.has(kind.art)) {
    void load(shade, kind).then((p) => p && mark(t))
    return
  }
  const box = t.baked
  const w = box ? el.offsetWidth : el.clientWidth
  const h = box ? el.offsetHeight : el.clientHeight
  if (w < 2 || h < 2) return
  const r = el.getBoundingClientRect()
  // Пока лист вылетает, он уменьшен: меряем плотность не меньше той, что будет на месте.
  const scale = Math.max(1, r.width / el.offsetWidth)
  const dots = Math.min(w * h > 120_000 ? 2 : 3, Math.max(1, window.devicePixelRatio || 1) * scale)
  const margin = t.baked ? 0 : marginOf(kind)
  if (!paintRelief(kind, t.canvas, w, h, margin, dots, { left: r.left, top: r.top, scale })) return
  if (!t.baked) {
    t.canvas.style.cssText = `inset:${-margin}px;width:${w + 2 * margin}px;height:${h + 2 * margin}px`
    if (t.canvas.parentElement !== el) el.prepend(t.canvas)
    el.dataset.lit = 'live'
    return
  }
  t.canvas.toBlob((b) => {
    if (!b || things.get(el) !== t) return
    const old = t.url
    t.url = URL.createObjectURL(b)
    el.style.backgroundImage = `url(${t.url})`
    el.dataset.lit = 'baked'
    if (old) window.setTimeout(() => URL.revokeObjectURL(old), 500)
  })
}

/** Готовые рисунки для того, чего на листе сотни: ключ — вещь и её размер. */
const prints = new Map<string, Promise<string | null>>()
let queue: Promise<unknown> = Promise.resolve()

/** Освещает вещь один раз, как если бы она лежала посреди экрана. По одной за кадр, чтобы открытие не запиналось. */
function print(k: Art, w: number, h: number, dots: number, scale: number): Promise<string | null> {
  const key = [k.art, k.dye, Math.round(w / 40), Math.round(h / 8), dots.toFixed(2)].join()
  let p = prints.get(key)
  if (!p) {
    p = queue.then(async () => {
      const shade = Shade.get()
      if (!shade || !(await load(shade, k))) return null
      await new Promise(requestAnimationFrame)
      const canvas = document.createElement('canvas')
      if (!paintRelief(k, canvas, w, h, marginOf(k), dots, { left: (innerWidth - w * scale) / 2, top: innerHeight * 0.4, scale }, [0, 0])) return null
      const blob = await new Promise<Blob | null>((done) => canvas.toBlob(done))
      if (!blob) return null
      const img = new Image()
      img.src = URL.createObjectURL(blob)
      await img.decode()
      return img.src
    }).catch(() => null)
    queue = p
    prints.set(key, p)
  }
  return p
}

function dress(el: HTMLElement, k: Art) {
  if (el.querySelector(':scope > .lit')) return
  const img = new Image()
  img.className = 'lit'
  img.alt = ''
  img.setAttribute('aria-hidden', 'true')
  el.prepend(img)
  many.push([el, img, k])
  if (many.length === 1) requestAnimationFrame(dressAll)
}
let many: [HTMLElement, HTMLImageElement, Art][] = []

/** Меряем один раз на вид вещи, а не каждую карточку. */
function dressAll() {
  const all = many
  many = []
  const sizes = new Map<Art, readonly [number, number]>()
  for (const [el, , k] of all) {
    if (sizes.has(k) || !el.offsetHeight) continue
    sizes.set(k, [el.offsetWidth, el.offsetHeight])
  }
  const stage = Math.max(1, document.querySelector<HTMLElement>('#stage')?.getBoundingClientRect().width ?? 390) / 390
  for (const [k, [w, h]] of sizes) {
    const margin = marginOf(k)
    void print(k, w, h, Math.min(3, Math.max(1, window.devicePixelRatio || 1) * stage), stage).then((url) => {
      if (!url) return
      for (const [el, img, kind] of all) {
        if (kind !== k || !el.isConnected) continue
        img.style.cssText = `left:${-margin}px;top:${-margin}px;width:calc(100% + ${2 * margin}px);height:calc(100% + ${2 * margin}px)`
        img.src = url
        el.dataset.lit = 'live'
      }
    })
  }
}

const kindOf = (el: HTMLElement) => RULES.find(([where]) => el.matches(where))?.[1]
const ALL = RULES.map(([where]) => where).join(', ')

let on = false
export const reliefOn = () => on

/** Включает свет для всего, что есть и появится на странице. Без WebGL 2 ничего не меняет. */
export function startRelief(): void {
  if (!Shade.get()) return
  on = true
  const sizes = new ResizeObserver((list) => list.forEach((e) => { const t = things.get(e.target as HTMLElement); if (t) mark(t) }))
  const sight = new IntersectionObserver((list) => list.forEach((e) => {
    const t = things.get(e.target as HTMLElement)
    if (!t) return
    t.seen = e.isIntersecting
    if (t.seen) mark(t)
    else if (!t.baked) { t.canvas.width = 0; t.canvas.height = 0 }
  }), { rootMargin: '120px' })

  const drop = (t: Lit) => {
    things.delete(t.el)
    stale.delete(t)
    sizes.unobserve(t.el)
    sight.unobserve(t.el)
    if (t.url) URL.revokeObjectURL(t.url)
  }
  const take = (el: HTMLElement) => {
    const kind = kindOf(el)
    if (kind && isArt(kind) && kind.many) return dress(el, kind)
    const known = things.get(el)
    if (!kind) {
      // Вкладку отжали: на ней больше ничего не лежит.
      if (known) {
        drop(known)
        known.canvas.remove()
        delete el.dataset.lit
        if (known.baked) el.style.backgroundImage = ''
      }
      return
    }
    if (known) {
      if (known.kind !== kind) { known.kind = kind; mark(known) } else if (!known.baked && known.canvas.parentElement !== el && known.canvas.width) el.prepend(known.canvas)
      return
    }
    const baked = /^(INPUT|TEXTAREA)$/.test(el.tagName) || /auto|scroll/.test(getComputedStyle(el).overflowY)
    const canvas = document.createElement('canvas')
    canvas.className = 'lit'
    canvas.setAttribute('aria-hidden', 'true')
    const t: Lit = { el, kind, canvas, baked, seen: false }
    things.set(el, t)
    if (getComputedStyle(el).position === 'static') el.dataset.still = ''
    window.setTimeout(() => things.get(el) === t && mark(t), 760) // лист долетел: лампа теперь над ним
    sizes.observe(el)
    sight.observe(el)
  }
  const look = (root: Element) => {
    if (root instanceof HTMLElement && root.matches(ALL)) take(root)
    root.querySelectorAll<HTMLElement>(ALL).forEach(take)
  }
  look(document.body)
  new MutationObserver((list) => {
    let gone = false
    for (const m of list) {
      if (m.type === 'attributes') {
        const el = m.target as HTMLElement
        if (things.has(el) || el.matches(ALL)) take(el)
        continue
      }
      m.addedNodes.forEach((n) => n instanceof Element && !(n instanceof HTMLCanvasElement) && look(n))
      if (m.removedNodes.length) {
        gone = true
        // React меняет одну строку текста целиком и уносит наш холст вместе с ней.
        if (things.has(m.target as HTMLElement)) take(m.target as HTMLElement)
      }
    }
    if (gone) for (const t of [...things.values()]) if (!t.el.isConnected) drop(t)
  }).observe(document.body, { childList: true, subtree: true, attributes: true, attributeFilter: ['class', 'aria-pressed', 'aria-selected'] })

  // Предмет приехал на место или его прокрутили: лампа от него теперь в другой стороне.
  let rest = 0
  const relight = () => {
    // Под открытым листом света не видно: перерисовываем только то, что на самом листе.
    const sheet = document.querySelector('.sheet')
    things.forEach((t) => { if (t.seen && !t.baked && (!sheet || sheet.contains(t.el))) mark(t) })
  }
  const settle = () => {
    window.clearTimeout(rest)
    rest = window.setTimeout(relight, 160)
  }
  document.addEventListener('scroll', settle, { capture: true, passive: true })
  document.addEventListener('animationend', settle, true)
  window.addEventListener('resize', settle)

  let last = [9, 9]
  let then = 0
  const lean = () => {
    const now = performance.now()
    const at = [tiltX.get(), tiltY.get()]
    if (now - then < 30 || Math.abs(at[0] - last[0]) + Math.abs(at[1] - last[1]) < 0.012) return
    then = now
    last = at
    relight()
  }
  tiltX.on('change', lean)
  tiltY.on('change', lean)
}

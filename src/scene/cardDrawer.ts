import { useEffect, useLayoutEffect, useRef, useState, type RefObject } from 'react'

/** Выдвинутый ящик картотеки, вид сверху из-за передней стенки (CardDrawer.kt): стенки уходят от нас, поэтому у задней всё чуть уже. */
export interface DrawerShape { w: number; h: number; u: number; front: number; lip: number; left: number; box: number; cards: number; cardsLeft: number; wall: number; wallLeft: number; shift: number }

const TAPER = 0.035
const HOLE = [0.035, 0.885] as const
const FAR = 1 - (2 * TAPER) / (HOLE[1] - HOLE[0])
/** Настолько список уходит за переднюю стенку: вкладка выезжает из-за неё целиком. */
export const BEHIND = 44
export const STRIP = 54
export const TAB_ROOM = 23

export function drawerShape(w: number, h: number): DrawerShape {
  const u = w / 384
  const front = Math.min((w * 546) / 1280, h * 0.24)
  const box = 364 * u
  const left = 10 * u
  return {
    w, h, u, front, box, left, lip: h - front,
    cards: box * (HOLE[1] - HOLE[0]) - 4 * u, cardsLeft: left + box * HOLE[0] + 2 * u,
    wall: box * (1 - HOLE[1]), wallLeft: left + box * HOLE[1], shift: box * TAPER,
  }
}

/** Ширина предмета на пути от задней стенки (0) к передней (1). */
export const shrink = (way: number) => FAR + (1 - FAR) * Math.max(0, Math.min(1, way))

/** Углы ящика и его нутра; низ прячется за переднюю стенку. */
export function drawerWalls(s: DrawerShape): { outer: [number, number][]; inner: [number, number][] } {
  const foot = s.lip + s.front * 0.3
  const x = (near: number, far: number, y: number) => s.left + s.box * (far + ((near - far) * y) / s.lip)
  const ring = (l: number, r: number, top: number): [number, number][] =>
    [[x(l, l + TAPER, top), top], [x(r, r - TAPER, top), top], [x(r, r - TAPER, foot), foot], [x(l, l + TAPER, foot), foot]]
  return { outer: ring(0, 1, 0), inner: ring(HOLE[0], HOLE[1], 13 * s.u) }
}

export function useDrawerShape(root: RefObject<HTMLElement | null>): DrawerShape {
  const [shape, setShape] = useState(() => drawerShape(382, 780))
  useLayoutEffect(() => {
    const el = root.current!
    const measure = () => setShape((was) => (was.w === el.clientWidth && was.h === el.clientHeight ? was : drawerShape(el.clientWidth, el.clientHeight)))
    measure()
    const watch = new ResizeObserver(measure)
    watch.observe(el)
    return () => watch.disconnect()
  }, [root])
  return shape
}

/** Чем глубже карточка стоит в ящике, тем она уже. Буквы не сжимаются, а только сдвигаются вместе с краем. */
export function useCardDepth(box: RefObject<HTMLElement | null>, shape: DrawerShape, content: unknown): RefObject<HTMLElement[]> {
  const seen = useRef<HTMLElement[]>([])
  useEffect(() => {
    const el = box.current
    if (!el) return
    let cards: { el: HTMLElement; top: number; aside: number; paper: HTMLElement; name: HTMLElement; facts: HTMLElement | null }[] = []
    let frame = 0
    const place = () => {
      frame = 0
      const from = el.scrollTop - 200
      const to = el.scrollTop + el.clientHeight
      let i = 0
      for (let j = cards.length; i < j;) {
        const m = (i + j) >> 1
        if (cards[m].top < from) i = m + 1
        else j = m
      }
      const head = shape.lip + BEHIND - el.clientHeight - el.scrollTop
      const was = seen.current
      seen.current = []
      // Прямо в transform: переменная CSS на прокрутке заставляла бы пересчитывать стили всех карточек.
      for (; i < cards.length && cards[i].top < to; i++) {
        const c = cards[i]
        const s = shrink((head + c.top) / shape.lip)
        const aside = ((1 - s) * shape.cards) / 2
        seen.current.push(c.el)
        if (Math.abs(aside - c.aside) < 0.3) continue // меньше точки экрана: карточку не перерисовываем
        c.aside = aside
        c.paper.style.transform = `scaleX(${s.toFixed(4)})`
        c.name.style.transform = `translateX(${aside.toFixed(2)}px)`
        if (c.facts) c.facts.style.transform = `translateX(${(-aside).toFixed(2)}px)`
      }
      // Видимые карточки — отдельные слои: на прокрутке они едут готовыми, а не рисуются заново.
      const now = new Set(seen.current)
      for (const c of was) if (!now.has(c)) c.style.willChange = ''
      for (const c of now) if (!c.style.willChange) c.style.willChange = 'transform'
    }
    const measure = () => {
      // Всё чтение разом и до записи, иначе браузер пересчитывал бы раскладку на каждой карточке.
      cards = [...el.querySelectorAll<HTMLElement>('.kgroup')].flatMap((g) => {
        const at = g.offsetTop
        return [...g.querySelectorAll<HTMLElement>('.kc')].map((c) => ({
          el: c, top: at + c.offsetTop, aside: -1, paper: c.querySelector<HTMLElement>('.kfit')!, name: c.querySelector('b')!, facts: c.querySelector<HTMLElement>('.km'),
        }))
      })
      place()
    }
    const move = () => { frame ||= requestAnimationFrame(place) }
    measure()
    const watch = new ResizeObserver(measure)
    watch.observe(el)
    el.addEventListener('scroll', move, { passive: true })
    return () => {
      watch.disconnect()
      cancelAnimationFrame(frame)
      el.removeEventListener('scroll', move)
    }
  }, [box, shape, content])
  return seen
}

/** Карточки куплены в разные годы: бумага то белее, то желтее. Оттенок у игры всегда один и тот же. */
export function dye(id: string): string {
  let h = 0
  for (let i = 0; i < id.length; i++) h = (Math.imul(h, 31) + id.charCodeAt(i)) | 0
  return `kd${((h % 5) + 5) % 5}`
}

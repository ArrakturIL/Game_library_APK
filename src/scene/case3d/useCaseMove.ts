import { type RefObject, useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { animate, type AnimationPlaybackControls } from 'motion/react'
import { caseMode } from '../playDrag'
import { roomSnapshot } from '../roomSnapshot'
import { playCues } from './caseSounds'
import { tiltX, tiltY } from '../tilt'
import type { CaseScene } from './CaseScene'
import type { Frame, Item, Spot } from './timeline'

type SpotOf = (item: Item | 'cover', aspect: number, f: Frame) => Spot

// Те же секунды, что в timeline.ts; сам он приезжает вместе с 3D, позже.
const START = 0.5
const END = 4.1

const clamp = (v: number) => Math.min(1, Math.max(0, v))

const ITEMS: Item[] = ['first', 'score', 'journal', 'dice', 'glass']

/** Кейс встаёт на своё место в вёрстке; сама вёрстка над ним не видна и ловит только касания. */
function fit(s: CaseScene, u: HTMLElement, spotOf: SpotOf) {
  const k = Math.min(2.5, window.devicePixelRatio || 1)
  const W = window.innerWidth, H = window.innerHeight
  s.resize(Math.round(W * k), Math.round(H * k))
  const home = u.querySelector('.case-in')!
  const box = home.getBoundingClientRect()
  const root = u.parentElement!.getBoundingClientRect()
  s.frame = { height: box.height / H, x: (box.left - root.left + box.width / 2) / W, y: (box.top - root.top + box.height / 2) / H }
  for (const item of ITEMS) {
    const el = home.querySelector<HTMLElement>(`[data-item=${item}]`)
    const at = spotOf(item, W / H, s.frame)
    if (el) Object.assign(el.style, { left: `${at.x * W - (box.left - root.left)}px`, top: `${at.y * H - (box.top - root.top)}px`, width: `${at.w * W}px`, height: `${at.h * H}px` })
  }
}
function unfit(u: HTMLElement) {
  for (const el of u.querySelectorAll<HTMLElement>('[data-item]')) el.style.left = el.style.top = el.style.width = el.style.height = ''
}

/** Поле вокруг слов: хвосты рукописных букв выходят за строку. */
const MARGIN = 8

/** Табличка, кнопка и слова — на модели: слова ложатся на сукно картинкой. */
function furnish(s: CaseScene, u: HTMLElement) {
  const root = u.parentElement!.getBoundingClientRect()
  const W = window.innerWidth, H = window.innerHeight
  const spot = (el: Element, m = 0) => {
    const r = el.getBoundingClientRect()
    return { x: (r.left - root.left - m) / W, y: (r.top - root.top - m) / H, w: (r.width + 2 * m) / W, h: (r.height + 2 * m) / H }
  }
  const words = (el: HTMLElement, lines: HTMLElement[]) => {
    const k = Math.min(3, window.devicePixelRatio || 1) * 1.5
    const r = el.getBoundingClientRect()
    const c = document.createElement('canvas')
    c.width = Math.ceil((r.width + 2 * MARGIN) * k)
    c.height = Math.ceil((r.height + 2 * MARGIN) * k)
    const g = c.getContext('2d')!
    g.scale(k, k)
    g.textBaseline = 'alphabetic'
    for (const line of lines) {
      const css = getComputedStyle(line)
      const walk = document.createTreeWalker(line, NodeFilter.SHOW_TEXT)
      g.font = `${css.fontSize} ${css.fontFamily}`
      const m = g.measureText('х')
      for (let n = walk.nextNode(); n; n = walk.nextNode()) {
        // Каждое слово — там, где его поставила вёрстка: так совпадают и переносы.
        const color = getComputedStyle(n.parentElement!).color
        for (const w of (n.textContent ?? '').matchAll(/\S+/g)) {
          const range = document.createRange()
          range.setStart(n, w.index)
          range.setEnd(n, w.index + w[0].length)
          const at = range.getClientRects()[0]
          if (!at) continue
          const y = at.top - r.top + MARGIN + (at.height + m.fontBoundingBoxAscent - m.fontBoundingBoxDescent) / 2
          g.fillStyle = 'rgba(8,4,1,.75)'
          g.fillText(w[0], at.left - r.left + MARGIN, y + 1)
          g.fillStyle = color
          g.fillText(w[0], at.left - r.left + MARGIN, y)
        }
      }
    }
    return c
  }
  const sum = u.querySelector<HTMLElement>('.sum')!
  const back = u.querySelector<HTMLElement>('.back em')!
  s.put('plate', spot(u.querySelector('.plate')!))
  s.put('words', spot(sum, MARGIN), words(sum, [...sum.querySelectorAll<HTMLElement>(':scope > span')]))
  s.put('back', spot(u.querySelector('.back .i')!))
  s.put('backWords', spot(back, MARGIN), words(back, [back]))
}

/** Кадр поездки: сцена проступает поверх комнаты; кнопки кейса до конца пути не нажимаются. */
function show(s: CaseScene, c: HTMLCanvasElement, u: HTMLElement, at: number, closing: boolean) {
  s.render(at, closing)
  c.style.opacity = `${clamp((at - START) / 0.18)}`
  u.style.pointerEvents = at >= END ? '' : 'none'
}

/** Снимок комнаты размером с окно: по краям широкого экрана — та же темнота, что и на странице. */
function wallPicture(): HTMLCanvasElement | undefined {
  const room = roomSnapshot()
  const at = document.getElementById('stage')?.getBoundingClientRect()
  if (!room || !at) return undefined
  const k = room.width / at.width
  const c = document.createElement('canvas')
  c.width = Math.round(window.innerWidth * k)
  c.height = Math.round(window.innerHeight * k)
  const g = c.getContext('2d')!
  g.fillStyle = '#070403'
  g.fillRect(0, 0, c.width, c.height)
  g.drawImage(room, at.left * k, at.top * k)
  return c
}

/**
 * Поездка к столу с кейсом и обратно. Сцена готовится заранее, пока человек смотрит на полки; пока она не готова
 * (или телефон без 3D), инструментарий по-старому выезжает сбоку.
 */
export function useCaseMove(canvas: RefObject<HTMLCanvasElement | null>, ui: RefObject<HTMLDivElement | null>, enabled: boolean) {
  const scene = useRef<CaseScene>(undefined)
  const spotOf = useRef<SpotOf>(undefined)
  const t = useRef(START)
  const run = useRef<AnimationPlaybackControls>(undefined)
  /** Кейс нарисован в 3D: рисованный фон и картинка не нужны. */
  const [on, setOn] = useState(false)

  useEffect(() => {
    if (!enabled || scene.current) return
    let alive = true
    const wait = window.setTimeout(() => {
      void Promise.all([import('./CaseScene'), import('./timeline')])
        .then(([{ CaseScene }, line]) => {
          spotOf.current = line.spotOf
          const el = canvas.current
          if (!alive || !el) return
          return CaseScene.create(el, () => { scene.current = undefined; caseMode.ready = false; setOn(false) })
        })
        .then((s) => { if (s) { scene.current = s; caseMode.ready = true } })
        .catch((e: unknown) => console.warn('3D-кейс не открылся, остаётся рисованный', e))
    }, 1500)
    return () => { alive = false; window.clearTimeout(wait) }
  }, [enabled, canvas])
  useEffect(() => () => { scene.current?.dispose(); scene.current = undefined }, [])

  useEffect(() => {
    const lean = () => { if (t.current > START) scene.current?.lean(tiltX.get(), tiltY.get()) }
    const off = [tiltX.on('change', lean), tiltY.on('change', lean)]
    return () => off.forEach((f) => f())
  }, [])

  const settle = useCallback(() => {
    if (!scene.current || !ui.current || !spotOf.current) return
    fit(scene.current, ui.current, spotOf.current)
    furnish(scene.current, ui.current)
  }, [ui])

  const draw = useCallback((at: number, closing: boolean) => {
    if (scene.current && canvas.current && ui.current) show(scene.current, canvas.current, ui.current, at, closing)
  }, [canvas, ui])

  return useMemo(() => ({
    on,
    /** false — 3D ещё не готово, пусть экран выедет сбоку */
    go(jump: boolean): boolean {
      const s = scene.current
      caseMode.on = false
      if (!s) return false
      const room = wallPicture()
      if (!room) return false
      caseMode.on = true
      run.current?.stop()
      if (t.current <= START) s.setShelves(room)
      setOn(true)
      settle()
      s.resting = false
      const to = (v: number) => { playCues(t.current, v); t.current = v; draw(v, false) }
      if (jump) { t.current = END; draw(END, false) }
      else run.current = animate(t.current, END, { duration: END - t.current, ease: 'linear', onUpdate: to })
      return true
    },
    back(): Promise<void> {
      run.current?.stop()
      const to = (v: number) => { playCues(t.current, v); t.current = v; draw(v, true) }
      return new Promise((done) => {
        run.current = animate(t.current, START, { duration: Math.max(0.05, (t.current - START) / 1.15), ease: 'linear', onUpdate: to, onComplete: () => { setOn(false); if (ui.current) unfit(ui.current); done() } })
      })
    },
    /** Окно или вёрстка изменились: кейс должен остаться ровно под своими кнопками. */
    settle() {
      if (t.current <= START) return
      settle()
      if (t.current >= END) draw(END, false)
    },
    /** Вещь под пальцем приподнимается в гнезде. */
    press: (item: Item, down: boolean) => scene.current?.press(item, down),
    /** Инструмент закрыл кейс целиком — рисовать его незачем. */
    rest(covered: boolean) {
      const s = scene.current
      if (!s || s.resting === covered) return
      s.resting = covered
      if (!covered && t.current >= END) draw(END, false)
    },
    /** Где на экране лежит вещь (или обложка журнала), в пикселях; без 3D — неизвестно. */
    spot(item: Item | 'cover') {
      if (!scene.current || !spotOf.current || t.current < END) return undefined
      const W = window.innerWidth, H = window.innerHeight
      const at = spotOf.current(item, W / H, scene.current.frame)
      return { x: at.x * W, y: at.y * H, w: at.w * W, h: at.h * H }
    },
  }), [on, draw, settle, ui])
}

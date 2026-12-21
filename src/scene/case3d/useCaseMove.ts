import { type RefObject, useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { animate, type AnimationPlaybackControls } from 'motion/react'
import { caseMode } from '../playDrag'
import { roomSnapshot } from '../roomSnapshot'
import { playCues } from './caseSounds'
import type { CaseScene } from './CaseScene'

// Те же секунды, что в timeline.ts; сам он приезжает вместе с 3D, позже.
const START = 0.5
const END = 4.1

const clamp = (v: number) => Math.min(1, Math.max(0, v))

/** Кадр поездки: сцена, проступающие поверх неё кнопки и само окно. */
function show(s: CaseScene, c: HTMLCanvasElement, u: HTMLElement, at: number, closing: boolean) {
  const k = Math.min(2.5, window.devicePixelRatio || 1)
  s.resize(Math.round(window.innerWidth * k), Math.round(window.innerHeight * k))
  const box = u.querySelector('.case-in')!.getBoundingClientRect()
  const root = c.getBoundingClientRect()
  s.frame = { height: box.height / root.height, x: (box.left - root.left + box.width / 2) / root.width, y: (box.top - root.top + box.height / 2) / root.height }
  s.render(at, closing)
  c.style.opacity = `${clamp((at - START) / 0.18)}`
  u.style.opacity = `${clamp((at - 3.75) / 0.35)}`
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
  const t = useRef(START)
  const run = useRef<AnimationPlaybackControls>(undefined)
  /** Кейс нарисован в 3D: рисованный фон и картинка не нужны. */
  const [on, setOn] = useState(false)

  useEffect(() => {
    if (!enabled || scene.current) return
    let alive = true
    const wait = window.setTimeout(() => {
      void import('./CaseScene')
        .then(({ CaseScene }) => {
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
      const to = (v: number) => { playCues(t.current, v); t.current = v; draw(v, false) }
      if (jump) { t.current = END; draw(END, false) }
      else run.current = animate(t.current, END, { duration: END - t.current, ease: 'linear', onUpdate: to })
      return true
    },
    back(): Promise<void> {
      run.current?.stop()
      const to = (v: number) => { playCues(t.current, v); t.current = v; draw(v, true) }
      return new Promise((done) => {
        run.current = animate(t.current, START, { duration: Math.max(0.05, (t.current - START) / 1.15), ease: 'linear', onUpdate: to, onComplete: () => { setOn(false); done() } })
      })
    },
    /** Окно или вёрстка изменились: кейс должен остаться ровно под своими кнопками. */
    settle() { if (t.current >= END) draw(END, false) },
  }), [on, draw])
}

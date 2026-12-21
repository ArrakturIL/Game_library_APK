import { animate, motionValue } from 'motion/react'

/**
 * Положение экрана «Инструментарий»: 1 — спрятан справа, 0 — открыт. Общий для главного экрана
 * (тянем влево — он выезжает за пальцем) и для самого инструментария (тянем вправо — уезжает).
 */
export const playX = motionValue(1)

/** 3D-кейс: ready — сцена готова (экран не выезжает сбоку, к столу поворачивает камера), on — сейчас открыт в 3D. */
export const caseMode = { ready: false, on: false }

const spring = { type: 'spring', stiffness: 260, damping: 30, mass: 0.9 } as const

export const slideTo = (to: 0 | 1, velocity = 0) => animate(playX, to, { ...spring, velocity })

/** Подсказка при первом запуске: экран чуть выглядывает и прячется обратно. */
export function peek() {
  // экран уже открыт или его тянут — не мешаем
  if (caseMode.ready || playX.get() !== 1 || playX.isAnimating()) return
  return animate(playX, [1, 0.86, 1], { duration: 1.4, times: [0, 0.45, 1], ease: ['easeOut', 'easeInOut'] })
}

/** Перетаскивание по горизонтали: отличаем от вертикальной прокрутки шкафа. */
export function horizontalDrag(opts: { dir: -1 | 1; onMove: (dx: number) => void; onEnd: (dx: number, v: number) => void }) {
  let s: { x: number; y: number; t: number; drag: boolean; lx: number; lt: number; v: number } | null = null
  return {
    down(e: { clientX: number; clientY: number }) {
      s = { x: e.clientX, y: e.clientY, t: Date.now(), drag: false, lx: e.clientX, lt: Date.now(), v: 0 }
    },
    move(e: { clientX: number; clientY: number }) {
      if (!s) return
      const dx = e.clientX - s.x
      const dy = e.clientY - s.y
      if (!s.drag) {
        if (Math.abs(dy) > 14 && Math.abs(dy) > Math.abs(dx)) return void (s = null)
        if (Math.abs(dx) < 12 || Math.sign(dx) !== opts.dir) return
        s.drag = true
      }
      const now = Date.now()
      if (now > s.lt) s.v = (e.clientX - s.lx) / (now - s.lt)
      s.lx = e.clientX
      s.lt = now
      opts.onMove(dx)
    },
    up(e: { clientX: number }) {
      const cur = s
      s = null
      if (cur?.drag) opts.onEnd(e.clientX - cur.x, cur.v)
    },
    get dragging() {
      return !!s?.drag
    },
  }
}

import { useEffect, useMemo, useRef, type PointerEvent, type ReactNode } from 'react'
import { animate, cubicBezier, useMotionValue, useMotionValueEvent } from 'motion/react'
import { buzz, play } from '../sound'
import { PageTurn } from './PageTurn'
import type { Sheet } from './pageFold'

/** Где на кожаной папке лежит лист «Я» (рисунок 754×940). */
const LEAF: Sheet = { left: 67 / 754, right: 708 / 754, top: 46 / 940, bottom: 886 / 940 }
const slow = cubicBezier(0.45, 0, 0.2, 1)

/** Профиль — одна книга (ProfilePanel.kt): «Я» — лист, который переворачивается через корешок, под ним общие библиотеки. */
export function FolderBook({ page, onPage, peek, me, circles }: { page: number; onPage: (n: number) => void; peek: boolean; me: ReactNode; circles: ReactNode }) {
  const turn = useMotionValue(page)
  const drag = useRef<{ id: number; x: number; y: number; from: number; at: number; v: number; on: boolean } | null>(null)
  const seen = useRef(page)
  useEffect(() => {
    if (seen.current !== page) { play('PAGE', 0.3); buzz(7) }
    seen.current = page
    if (drag.current?.on) return
    const run = animate(turn, page, { duration: 0.9 * Math.max(0.35, Math.abs(page - turn.get())), ease: slow })
    return () => run.stop()
  }, [page, turn])
  // Первый раз уголок сам приподнимается: видно, что её можно листать.
  useEffect(() => {
    if (!peek || matchMedia('(prefers-reduced-motion: reduce)').matches) return
    const run = animate(turn, [0, 0.16, 0], { duration: 1.4, delay: 0.9, ease: 'easeInOut' })
    return () => run.stop()
  }, [peek, turn])
  const under = useRef<HTMLElement>(null)
  useMotionValueEvent(turn, 'change', (t) => { if (under.current) under.current.style.visibility = t > 0 ? '' : 'hidden' })
  const on = useMemo(() => ({
    down: (e: PointerEvent) => { drag.current = { id: e.pointerId, x: e.clientX, y: e.clientY, from: turn.get(), at: e.timeStamp, v: 0, on: false } },
    move: (e: PointerEvent<HTMLElement>) => {
      const d = drag.current
      if (!d || d.id !== e.pointerId) return
      const dx = e.clientX - d.x
      if (!d.on) {
        if (Math.abs(dx) < 12 || Math.abs(dx) < Math.abs(e.clientY - d.y) * 1.2 || (e.target as Element).closest('input,textarea')) return
        d.on = true
        turn.stop()
        e.currentTarget.setPointerCapture(e.pointerId)
      }
      const t = Math.min(1, Math.max(0, d.from - dx / e.currentTarget.offsetWidth))
      d.v = (t - turn.get()) / Math.max(1, e.timeStamp - d.at)
      d.at = e.timeStamp
      turn.set(t)
    },
  }), [turn])
  const up = () => {
    const d = drag.current
    drag.current = null
    if (!d?.on) return
    const to = Math.abs(d.v) > 0.0008 ? (d.v > 0 ? 1 : 0) : Math.round(turn.get())
    if (to !== page) onPage(to)
    else void animate(turn, to, { duration: 0.4, ease: slow })
  }
  return (
    <div className="fbook" onPointerDown={on.down} onPointerMove={on.move} onPointerUp={up} onPointerCancel={up}>
      <section className="fpage r" ref={under} style={{ visibility: page ? undefined : 'hidden' }} inert={page === 0} aria-label="Общие библиотеки">{circles}</section>
      <PageTurn turn={turn} sheet={LEAF}><section className="fpage l" inert={page === 1} aria-label="Мой профиль"><div className="fleaf">{me}</div></section></PageTurn>
    </div>
  )
}

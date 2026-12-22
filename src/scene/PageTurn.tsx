import { useEffect, useRef, type ReactNode } from 'react'
import type { MotionValue } from 'motion/react'
import { drawTurn, foldAt, rising, spot, type Sheet } from './pageFold'

/**
 * Лист, который переворачивают: [children] — его лицо, размером с весь предмет. [turn] 0 — лежит, 1 — перевёрнут.
 */
export function PageTurn({ turn, sheet, children }: { turn: MotionValue<number>; sheet: Sheet; children?: ReactNode }) {
  const face = useRef<HTMLDivElement>(null)
  const canvas = useRef<HTMLCanvasElement>(null)
  useEffect(() => {
    const draw = () => {
      const el = face.current, c = canvas.current
      const w = el?.offsetWidth ?? 0, h = el?.offsetHeight ?? 0
      if (!el || !c || !w || !h) return
      const t = Math.min(1, Math.max(0, turn.get()))
      const f = foldAt(t, w, h, sheet)
      if (t <= 0) el.style.clipPath = ''
      else {
        const up = rising(f, w * sheet.left, w * sheet.right, h * sheet.top, h * sheet.bottom)
        const p = [spot(f, 0, -h * 2), ...up, spot(f, 0, h * 2), spot(f, -w * 3, h * 2), spot(f, -w * 3, -h * 2)].map(([x, y]) => `${x.toFixed(1)}px ${y.toFixed(1)}px`)
        el.style.clipPath = `polygon(${p.join(',')})`
      }
      el.style.visibility = t >= 1 ? 'hidden' : ''
      const dots = Math.min(2, window.devicePixelRatio || 1)
      const left = Math.round(w * (sheet.right - sheet.left))
      const cw = Math.round((w + left) * dots), ch = Math.round(h * dots)
      if (c.width !== cw || c.height !== ch) {
        c.width = cw
        c.height = ch
        c.style.cssText = `left:${-left}px;width:${w + left}px;height:${h}px`
      }
      drawTurn(c.getContext('2d')!, t, w, h, sheet, left, dots)
    }
    draw()
    const size = new ResizeObserver(draw)
    if (face.current) size.observe(face.current)
    const off = turn.on('change', draw)
    return () => { off(); size.disconnect() }
  }, [turn, sheet])
  return (
    <>
      <div className="turnface" ref={face}>{children}</div>
      <canvas className="turnback" ref={canvas} aria-hidden="true" />
    </>
  )
}

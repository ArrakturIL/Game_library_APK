import { useEffect, type RefObject } from 'react'
import { animate, motionValue } from 'motion/react'

/** Градусов на пиксель прокрутки за кадр: в APK .035 на точку экрана, в сцене 390 их примерно 3,7. */
const GIVE = 0.13
const MOST = 11

/** Карточки стоят в ящике на нижнем крае: протянул мимо, они отклоняются и качаются обратно (CardSway.kt). */
export function useCardSway(box: RefObject<HTMLElement | null>, seen: RefObject<HTMLElement[]>) {
  useEffect(() => {
    const el = box.current
    if (!el || matchMedia('(prefers-reduced-motion: reduce)').matches) return
    const lean = motionValue(0)
    const leaning = new Set<HTMLElement>()
    const off = lean.on('change', (v) => {
      for (const c of seen.current) {
        leaning.add(c)
        c.style.transform = `perspective(1000px) rotateX(${v.toFixed(2)}deg)`
      }
    })
    const upright = () => {
      for (const c of leaning) c.style.transform = ''
      leaning.clear()
    }
    let was = el.scrollTop
    let run: { stop: () => void } | undefined
    const sway = () => {
      const way = was - el.scrollTop
      was = el.scrollTop
      if (!way) return
      run?.stop()
      lean.jump(Math.max(-MOST, Math.min(MOST, lean.get() + way * GIVE)))
      // Упругость та же: доля затухания .45 при жёсткости 210.
      run = animate(lean, 0, { type: 'spring', stiffness: 210, damping: 13, restDelta: 0.02, onComplete: upright })
    }
    el.addEventListener('scroll', sway, { passive: true })
    return () => {
      el.removeEventListener('scroll', sway)
      run?.stop()
      off()
      upright()
    }
  }, [box, seen])
}

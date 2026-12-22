import { useEffect, type RefObject } from 'react'
import { animate, motionValue } from 'motion/react'

/** Градусов на пиксель прокрутки за кадр: в APK .035 на точку экрана, в сцене 390 их примерно 3,7. */
const GIVE = 0.13
const MOST = 11

/** Карточки стоят в ящике на нижнем крае: протянул мимо, они отклоняются и качаются обратно (CardSway.kt). */
export function useCardSway(box: RefObject<HTMLElement | null>) {
  useEffect(() => {
    const el = box.current
    if (!el || matchMedia('(prefers-reduced-motion: reduce)').matches) return
    const lean = motionValue(0)
    const off = lean.on('change', (v) => el.style.setProperty('--lean', `${v.toFixed(2)}deg`))
    let was = el.scrollTop
    let run: { stop: () => void } | undefined
    const sway = () => {
      const way = was - el.scrollTop
      was = el.scrollTop
      if (!way) return
      run?.stop()
      lean.jump(Math.max(-MOST, Math.min(MOST, lean.get() + way * GIVE)))
      el.classList.add('sway')
      // Упругость та же: доля затухания .45 при жёсткости 210.
      run = animate(lean, 0, { type: 'spring', stiffness: 210, damping: 13, restDelta: 0.02, onComplete: () => el.classList.remove('sway') })
    }
    el.addEventListener('scroll', sway, { passive: true })
    return () => {
      el.removeEventListener('scroll', sway)
      run?.stop()
      off()
      el.classList.remove('sway')
    }
  }, [box])
}

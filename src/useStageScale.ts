import { useEffect, useState } from 'react'

export const STAGE_W = 390
export const STAGE_H = 844

/** Отступы «безопасной зоны» iPhone (чёлка / Dynamic Island сверху, полоска «домой» снизу) в пикселях. */
function safeInsets(): { top: number; bottom: number } {
  // для проверки на компьютере: localStorage 'nastolki:fakeSafe' = '59,34'
  const fake = localStorage.getItem('nastolki:fakeSafe')?.split(',').map(Number)
  if (fake?.length === 2) return { top: fake[0], bottom: fake[1] }
  const probe = document.createElement('div')
  probe.style.cssText = 'position:fixed;visibility:hidden;padding-top:env(safe-area-inset-top);padding-bottom:env(safe-area-inset-bottom)'
  document.body.appendChild(probe)
  const cs = getComputedStyle(probe)
  const r = { top: parseFloat(cs.paddingTop) || 0, bottom: parseFloat(cs.paddingBottom) || 0 }
  probe.remove()
  return r
}

export interface StageFit {
  scale: number
  /** сдвиг центра сцены по вертикали, чтобы она стояла между чёлкой и полоской «домой» */
  shiftY: number
}

/**
 * Сцена рисуется в кадре 390×844 и масштабируется под экран целиком, как в играх (см. docs/DESIGN.md).
 * На iPhone кадр вписывается в безопасную зону: ничего не уходит под Dynamic Island и полоску «домой».
 */
export function useStageScale(): StageFit {
  const calc = (): StageFit => {
    const { top, bottom } = safeInsets()
    const h = window.innerHeight - top - bottom
    return { scale: Math.min(window.innerWidth / STAGE_W, h / STAGE_H), shiftY: (top - bottom) / 2 }
  }
  const [fit, setFit] = useState(calc)
  useEffect(() => {
    const onResize = () => setFit(calc())
    window.addEventListener('resize', onResize)
    window.addEventListener('orientationchange', onResize)
    return () => {
      window.removeEventListener('resize', onResize)
      window.removeEventListener('orientationchange', onResize)
    }
  }, [])
  return fit
}

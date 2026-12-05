import { useEffect, useState } from 'react'

export const STAGE_W = 390
export const STAGE_H = 844

/** Сцена рисуется в кадре 390×844 и масштабируется под экран целиком, как в играх (см. docs/DESIGN.md). */
export function useStageScale(): number {
  const calc = () => Math.min(window.innerWidth / STAGE_W, window.innerHeight / STAGE_H)
  const [scale, setScale] = useState(calc)
  useEffect(() => {
    const onResize = () => setScale(calc())
    window.addEventListener('resize', onResize)
    return () => window.removeEventListener('resize', onResize)
  }, [])
  return scale
}

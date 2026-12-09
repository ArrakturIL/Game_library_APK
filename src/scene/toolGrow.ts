import { createContext, useContext } from 'react'

/** Откуда открыли инструмент (центр предмета в кейсе): экран инструмента вырастает оттуда и туда же ложится. */
export const ToolOrigin = createContext<{ x: number; y: number } | null>(null)

/** Экран инструмента вырастает из своего предмета в кейсе и ложится обратно (пружиной). */
export function useGrow() {
  const o = useContext(ToolOrigin)
  const from = o
    ? { opacity: 0, scale: 0.22, x: o.x - window.innerWidth / 2, y: o.y - window.innerHeight / 2, borderRadius: 60 }
    : { opacity: 0, scale: 0.92 }
  return {
    initial: from,
    animate: { opacity: 1, scale: 1, x: 0, y: 0, borderRadius: 0 },
    exit: { ...from, transition: { duration: 0.28, ease: [0.4, 0, 0.6, 1] } },
    transition: { type: 'spring', stiffness: 230, damping: 26, mass: 0.8 },
  } as const
}

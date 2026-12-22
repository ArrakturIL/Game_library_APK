import { createContext, useContext, useEffect } from 'react'
import { animate, cubicBezier, usePresence, useMotionValue, useMotionValueEvent, useTransform, type MotionValue } from 'motion/react'

/*
 * Экраны и листы сменяются медленно и мягко, как в APK (ui/Passage.kt): у каждого путь 0…1 туда и 1…0 обратно,
 * закрытый остаётся на месте, пока не скроется из виду. Внутри AnimatePresence.
 */
export const SHEET_IN = 0.62
export const SHEET_OUT = 0.42
export const TOOL_IN = 0.7
export const TOOL_OUT = 0.48
export const JOURNAL_IN = 1.9
export const JOURNAL_OUT = 1.15

/** Сначала быстро, ложится мягко; назад — мягко поднимается и быстро уходит. */
export const softEase = cubicBezier(0.25, 0.7, 0.2, 1)
export const SOFT = [0.25, 0.7, 0.2, 1] as const
export const SOFT_BACK = [0.8, 0, 0.75, 0.3] as const

const still = () => matchMedia('(prefers-reduced-motion: reduce)').matches

/** Путь этого экрана: [at] идёт ровно, рисующий гнёт его сам. */
export function usePassage(enter: number, leave: number): { at: MotionValue<number>; leaving: boolean } {
  const at = useMotionValue(0)
  const [present, gone] = usePresence()
  useEffect(() => {
    const whole = still() ? 0.01 : present ? enter : leave
    const run = animate(at, present ? 1 : 0, { duration: whole * Math.abs((present ? 1 : 0) - at.get()), ease: 'linear', onComplete: () => { if (!present) gone?.() } })
    return () => run.stop()
  }, [present, gone, at, enter, leave])
  return { at, leaving: !present }
}

export interface Box { x: number; y: number; w: number; h: number }
/** Откуда вышел инструмент: гнездо в кейсе и закрытый журнал; covered — экран закрыл кейс целиком. */
export interface Way { nest?: Box; book?: Box; covered: (on: boolean) => void }
export const ToolWay = createContext<Way>({ covered: () => undefined })

/** Кейс под инструментом стоит, пока тот не закрыл его целиком. */
export function useCovering(at: MotionValue<number>, leaving: boolean) {
  const { covered } = useContext(ToolWay)
  useMotionValueEvent(at, 'change', (v) => { if (v >= 1) covered(true) })
  useEffect(() => { if (leaving) covered(false) }, [leaving, covered])
}

/** Инструмент вырастает из своего гнезда в кейсе и уходит обратно в него. */
export function useGrow() {
  const { nest } = useContext(ToolWay)
  const { at, leaving } = usePassage(TOOL_IN, TOOL_OUT)
  useCovering(at, leaving)
  const scale = useTransform(at, (v) => 0.8 + 0.2 * softEase(v))
  const opacity = useTransform(at, (v) => Math.min(1, v * 1.8))
  const transform = useTransform(scale, (s) => (s >= 1 ? 'none' : `scale(${s})`))
  return {
    style: { opacity, transform, transformOrigin: nest ? `${nest.x + nest.w / 2}px ${nest.y + nest.h / 2}px` : '50% 50%', pointerEvents: leaving ? 'none' as const : undefined },
  }
}

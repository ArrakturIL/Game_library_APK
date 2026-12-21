import { animate, motionValue } from 'motion/react'

/** Открытие игры 0…1: по одному числу едут комната, стол и коробка (в APK — flightProgress). */
export const openP = motionValue(0)
/** Оборот кубика 0…1. */
export const diceSpin = motionValue(0)

const calm = () => matchMedia('(prefers-reduced-motion: reduce)').matches
const EASE = [0.42, 0, 0.2, 1] as const

export const openMove = () => animate(openP, 1, { duration: calm() ? 0.01 : 1.05, ease: EASE })
export const closeMove = () => animate(openP, 0, { duration: calm() ? 0.01 : 0.9, ease: EASE })
export function spinDie() {
  diceSpin.set(0)
  return animate(diceSpin, 1, { duration: calm() ? 0.01 : 0.6, ease: [0, 0, 0.58, 1] })
}

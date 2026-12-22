import { cubicBezier } from 'motion/react'

export const slow = cubicBezier(0.45, 0, 0.2, 1)
const fall = cubicBezier(0.4, 0, 0.2, 1)
export const part = (k: number, from: number, to: number) => Math.min(1, Math.max(0, (k - from) / (to - from)))

/** Что когда происходит, пока экран идёт от 0 (книга лежит в кейсе) до 1 (раскрыта на столе). */
export const opening = {
  felt: (k: number, fromCase: boolean) => (fromCase ? part(k, 0.02, 0.26) : part(k, 0, 0.12)),
  flight: (k: number) => slow(part(k, 0, 0.36)),
  cover: (k: number) => slow(part(k, 0.3, 0.8)),
  /** Пустой первый лист уходит вслед за обложкой. */
  leaf: (k: number) => fall(part(k, 0.52, 0.97)),
  /** Табличка, закладки и кнопка. */
  words: (k: number) => part(k, 0.66, 0.94),
}

/** Звуки пути к кейсу и обратно, по секундам (CaseSounds.kt). */
import { play, type Sfx } from '../../sound'

const LANDS = 3.53
const THERE: [number, Sfx, number][] = [
  [0.55, 'CASE_CLOTH', 0.7], [1.05, 'CLOTH', 0.4], [1.6, 'STEP_A', 0.55], [1.98, 'STEP_B', 0.5], [2.34, 'STEP_C', 0.45],
  [2.73, 'LATCH', 0.9], [2.97, 'CLOTH', 0.3], [LANDS, 'KNOCK', 0.75],
]
const BACK: [number, Sfx, number][] = [
  [LANDS - 0.05, 'CLOTH', 0.25], [2.97, 'SET_DOWN', 0.85], [2.78, 'LATCH', 0.8], [2.36, 'STEP_C', 0.5], [1.98, 'STEP_B', 0.5],
  [1.6, 'STEP_A', 0.5], [1.1, 'CLOTH', 0.45], [0.6, 'CASE_CLOTH', 0.55],
]

/** Всё, что прозвучало между двумя кадрами, в любую сторону. */
export const cuesBetween = (last: number, t: number) =>
  t > last ? THERE.filter(([at]) => at > last && at <= t) : BACK.filter(([at]) => at < last && at >= t)

export const playCues = (last: number, t: number) => cuesBetween(last, t).forEach(([, name, volume]) => play(name, volume))

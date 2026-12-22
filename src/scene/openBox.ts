import type { OpenBox } from './home3d/opened'

/** Коробка открытой игры для 3D-комнаты: место, размеры и картинки крышки, корешка и боков. */
export interface FlyingSkin extends OpenBox { cover?: HTMLCanvasElement; spine?: HTMLCanvasElement; body?: HTMLCanvasElement }

let now: FlyingSkin | undefined
let listener: (() => void) | undefined
export const openBox = {
  get: () => now,
  set(next: FlyingSkin | undefined) {
    now = next
    listener?.()
  },
  patch(next: Partial<FlyingSkin>) {
    if (!now) return
    now = { ...now, ...next }
    listener?.()
  },
  listen(f: (() => void) | undefined) {
    listener = f
  },
}

import { motionValue } from 'motion/react'

/**
 * Наклон телефона, −1…1 по каждой оси, как в APK (rememberRoomTilt). Android отдаёт датчик сразу;
 * iPhone просит разрешение по нажатию, поэтому там наклон включается галочкой в профиле.
 */
export const tiltX = motionValue(0)
export const tiltY = motionValue(0)

type AskFn = () => Promise<'granted' | 'denied'>
// Метод есть и в новом Chrome, но там датчик открыт и так; спрашивает только iPhone (iPad представляется Маком).
const isApple = typeof navigator !== 'undefined' && (/iP(hone|ad|od)/.test(navigator.userAgent) || (/Mac/.test(navigator.userAgent) && navigator.maxTouchPoints > 1))
const ask = (): AskFn | undefined =>
  !isApple || typeof DeviceOrientationEvent === 'undefined' ? undefined : (DeviceOrientationEvent as unknown as { requestPermission?: AskFn }).requestPermission?.bind(DeviceOrientationEvent)

/** Нужна ли галочка «Наклон»: только там, где датчик открывают по разрешению. */
export const tiltNeedsAsk = () => !!ask()
const KEY = 'nastolki:tilt'
export const tiltOn = () => localStorage.getItem(KEY) === '1'

let listening = false
let last = 0
const clamp = (v: number) => Math.max(-1, Math.min(1, v))

function onTurn(e: DeviceOrientationEvent) {
  if (e.beta === null || e.gamma === null) return
  const now = performance.now()
  const k = 1 - Math.exp(-Math.min(200, now - last) / 320)
  last = now
  const rad = Math.PI / 180
  // За вертикалью gamma прыгает через край: такой кадр просто пропускаем.
  if (Math.abs(e.beta) > 80) return
  tiltX.set(tiltX.get() + (clamp((e.gamma * rad) / 0.48) - tiltX.get()) * k)
  tiltY.set(tiltY.get() + (clamp((e.beta * rad) / 0.65) - tiltY.get()) * k)
}

function listen() {
  if (listening || matchMedia('(prefers-reduced-motion: reduce)').matches) return
  listening = true
  last = performance.now()
  window.addEventListener('deviceorientation', onTurn)
}

/** При запуске: на Android сразу, на iPhone — после разрешения (его спрашивает первое касание, если галочка стоит). */
export function startTilt() {
  const permission = ask()
  if (!permission) return listen()
  if (!tiltOn()) return
  const go = () => void permission().then((r) => r === 'granted' && listen()).catch(() => undefined)
  window.addEventListener('click', go, { once: true })
}

/** Галочка в профиле. Вернёт, включён ли наклон. */
export async function setTilt(on: boolean): Promise<boolean> {
  if (on) {
    const ok = (await ask()?.().catch(() => 'denied' as const)) === 'granted'
    localStorage.setItem(KEY, ok ? '1' : '0')
    if (ok) listen()
    return ok
  }
  localStorage.setItem(KEY, '0')
  window.removeEventListener('deviceorientation', onTurn)
  listening = false
  tiltX.set(0)
  tiltY.set(0)
  return false
}

import { motionValue } from 'motion/react'

/**
 * Наклон телефона, −1…1 по каждой оси, как в APK (rememberRoomTilt), но считая от того, как телефон держат. Android отдаёт датчик сразу;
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

const RAD = Math.PI / 180
/** Так телефон обычно держат в руке: в этом положении комната стоит прямо, а не упирается в край наклона. */
const REST = 45 * RAD
/** Рука дрожит: такие сдвиги (треть градуса) комнату не трогают. */
const PLAY = 0.012

/** Мягкий предел: к единице подходим плавно, без стенки, у которой свет и тени замирали (softLean в APK). */
export const softLean = (v: number) => v / Math.cbrt(1 + Math.abs(v) ** 3)

/** Углы датчика → наклон. Считаем по направлению тяжести: у вертикали gamma прыгает через край, а она нет. */
export function leanOf(beta: number, gamma: number): [x: number, y: number] {
  const side = Math.asin(Math.cos(beta * RAD) * Math.sin(gamma * RAD))
  const up = Math.asin(Math.sin(beta * RAD))
  return [softLean(side / 0.28), softLean((up - REST) / 0.5)]
}

const aim = [0, 0]
const loose = (from: number, to: number) => Math.min(to + PLAY, Math.max(to - PLAY, from))

function onTurn(e: DeviceOrientationEvent) {
  if (e.beta === null || e.gamma === null) return
  const now = performance.now()
  const k = 1 - Math.exp(-Math.min(200, now - last) / 320)
  last = now
  const [x, y] = leanOf(e.beta, e.gamma)
  aim[0] = loose(aim[0], x)
  aim[1] = loose(aim[1], y)
  tiltX.set(tiltX.get() + (aim[0] - tiltX.get()) * k)
  tiltY.set(tiltY.get() + (aim[1] - tiltY.get()) * k)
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
  aim[0] = aim[1] = 0
  tiltX.set(0)
  tiltY.set(0)
  return false
}

import { useEffect, useState } from 'react'

export const STAGE_W = 390
export const STAGE_H = 844
/** высота одного ряда шкафа в кадре: на «коротких» экранах шкаф показывает на ряд меньше */
export const ROW_H = 91.93
/** сколько места по высоте нужно открытой игре вместе с кнопками под ней */
const SEL_H = 690

/** Отступы «безопасной зоны» iPhone (чёлка / Dynamic Island сверху, полоска «домой» снизу) в пикселях экрана. */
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
  /** высота сцены в пикселях кадра (ширина всегда 390) */
  h: number
  /** где начинается шапка: вывеска висит сразу под строкой статуса */
  top: number
  /** сдвиг шкафа и стола вниз */
  mid: number
  /** сдвиг открытой игры на столе: на низких экранах выше, чтобы жанр не налезал на кнопки */
  midSel: number
  /** подъём нижних кнопок над полоской «домой» */
  bot: number
  /** сколько рядов шкафа убрано (0 или 1): только на совсем низких экранах вроде iPhone SE */
  cutRows: number
}

/** Высота от верха шапки до низа сукна (шапка 84 + шкаф 417 + стол до края сукна), кнопки внизу ~100. */
const TOP_TO_FELT = 650
const BAR = 100

/**
 * Чистый расчёт (экспортирован для теста).
 * Сцена всегда на всю ширину. Шкаф не ужимается: если высоты мало, стол уезжает вниз под кнопки
 * (его деревянный край прячется за ними), и только на совсем низких экранах шкаф показывает на ряд меньше.
 */
export function fitStage(w: number, hScr: number, safeTop: number, safeBottom: number): StageFit {
  const tpS = Math.max(0, safeTop - 2)
  const bpS = Math.max(0, safeBottom - 10)
  const byWidth = w / STAGE_W
  const need = (cut: number) => TOP_TO_FELT - cut * ROW_H + BAR
  const fits = (cut: number) => (hScr - tpS - bpS) / need(cut)
  const cutRows = fits(0) >= byWidth ? 0 : 1
  const scale = Math.min(byWidth, fits(cutRows))
  const h = hScr / scale
  const top = tpS / scale
  const bot = bpS / scale
  const extra = Math.max(0, h - top - need(cutRows) - bot)
  // Лишнее место: немного между вывеской и шкафом, остальное — столу (видно больше дерева под сукном).
  const mid = top + Math.min(extra * 0.35, 24)
  const midSel = Math.min(mid, h - bot - SEL_H)
  return { scale, h, top, mid, midSel, bot, cutRows }
}

/**
 * Сцена рисуется в кадре шириной 390 и растягивается на весь экран (см. docs/DESIGN.md).
 * Фон уходит под чёлку и полоску «домой», а шапка и кнопки остаются в безопасной зоне.
 * Шкаф не ужимается: при нехватке высоты стол уезжает вниз под кнопки.
 */
export function useStageScale(): StageFit {
  const calc = (): StageFit => {
    const { top, bottom } = safeInsets()
    return fitStage(window.innerWidth, window.innerHeight, top, bottom)
  }
  const [fit, setFit] = useState(calc)
  useEffect(() => {
    const onResize = () => setFit(calc())
    window.addEventListener('resize', onResize)
    window.addEventListener('orientationchange', onResize)
    window.addEventListener('pageshow', onResize)
    document.addEventListener('visibilitychange', onResize)
    // iPhone с экрана «Домой» сообщает размеры безопасной зоны не сразу и без события resize — перемеряем
    const timers = [100, 400, 1200, 3000].map((ms) => window.setTimeout(onResize, ms))
    return () => {
      window.removeEventListener('resize', onResize)
      window.removeEventListener('orientationchange', onResize)
      window.removeEventListener('pageshow', onResize)
      document.removeEventListener('visibilitychange', onResize)
      timers.forEach((t) => window.clearTimeout(t))
    }
  }, [])
  return fit
}

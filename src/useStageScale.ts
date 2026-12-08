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
  /** сдвиг шапки вниз (под чёлку / Dynamic Island) */
  top: number
  /** сдвиг шкафа и стола вниз */
  mid: number
  /** сдвиг открытой игры на столе: на низких экранах выше, чтобы жанр не налезал на кнопки */
  midSel: number
  /** подъём нижних кнопок над полоской «домой» */
  bot: number
  /** сколько рядов шкафа убрано, чтобы всё влезло без полей по бокам (0–2) */
  cutRows: number
}

/** Чистый расчёт (экспортирован для теста). */
export function fitStage(w: number, hScr: number, safeTop: number, safeBottom: number): StageFit {
  // Шапка в кадре и так начинается на 6px, кнопки внизу — на 14px от края: из «безопасной зоны» вычитаем этот запас.
  const tp = Math.max(0, safeTop - 4)
  const bp = Math.max(0, safeBottom - 10)
  const byWidth = w / STAGE_W
  const fits = (cut: number) => (hScr - tp - bp) / (STAGE_H - cut * ROW_H)
  // Сначала — на всю ширину. Если по высоте не влезает заметно (больше 3%), шкаф показывает на ряд меньше (до двух).
  let cutRows = 0
  while (cutRows < 2 && fits(cutRows) < byWidth * 0.97) cutRows++
  const scale = Math.min(byWidth, fits(cutRows))
  const h = hScr / scale
  const top = tp / scale, bot = bp / scale
  const extra = Math.max(0, h - (STAGE_H - cutRows * ROW_H) - top - bot)
  // Лишнее место делим поровну: над шапкой, между шапкой и шкафом, между столом и кнопками.
  const mid = top + (extra * 2) / 3
  const botAll = bot + extra / 3
  // Открытая игра: табличка, коробка, медали и жанр занимают ~600 от сдвига, ниже кнопки (~90).
  const midSel = Math.min(mid, h - botAll - SEL_H)
  return { scale, h, top: top + extra / 3, mid, midSel, bot: botAll, cutRows }
}

/**
 * Сцена рисуется в кадре шириной 390 и растягивается на весь экран (см. docs/DESIGN.md).
 * Фон уходит под чёлку и полоску «домой», а шапка и кнопки остаются в безопасной зоне.
 * Если экран ниже кадра, шкаф показывает на ряд меньше, а не сжимается целиком с полями по бокам.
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
    return () => {
      window.removeEventListener('resize', onResize)
      window.removeEventListener('orientationchange', onResize)
    }
  }, [])
  return fit
}

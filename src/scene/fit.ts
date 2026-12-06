interface FitOpts {
  /** Своя предельная ширина вместо ширины рамки (например, внутренний круг медали). */
  maxW?: number
  /** Проверять и высоту. У рукописных шрифтов хвосты букв вылезают за строку — там смотрим только ширину. */
  height?: boolean
}

/** Ужать шрифт элемента шагами по 0.5px, пока текст не влезет в свою рамку (или не дойдёт до min). */
export function fitFont(el: HTMLElement | null, min: number, box: HTMLElement | null = el, start?: number, opts: FitOpts = {}) {
  if (!el || !box) return
  const { maxW, height = true } = opts
  el.style.fontSize = start ? `${start}px` : ''
  let fs = parseFloat(getComputedStyle(el).fontSize)
  const over = () => el.scrollWidth > (maxW ?? box.clientWidth) || (height && el.scrollHeight > box.clientHeight)
  while (over() && fs > min) {
    fs -= 0.5
    el.style.fontSize = `${fs}px`
  }
}

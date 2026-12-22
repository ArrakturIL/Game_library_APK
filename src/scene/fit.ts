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

/**
 * Названия для корешка, от длинного к короткому: целиком, потом без подзаголовка («Метро 2033. 2-е издание» →
 * «Метро 2033»). Короткое — только если целое не влезает целыми словами даже самым мелким кеглем:
 * у дополнений одно основное название, так что это крайний случай, а не способ сделать буквы крупнее.
 */
export function spineTitles(title: string): string[] {
  const full = title.trim().replace(/\s+/g, ' ')
  const cut = full.search(/[:.,;]\s|\s[—–-]\s|\s\(/)
  const main = cut > 0 ? full.slice(0, cut).trim() : ''
  return main.length >= 3 && main !== full ? [full, main] : [full]
}

/** Текст вылезает за свою рамку. */
export function overflows(el: HTMLElement): boolean {
  return el.scrollWidth > el.clientWidth || el.scrollHeight > el.clientHeight
}

/** Light ink means a dark box: pale gold foil; a light box gets deep gold (black print was «не то», owner 18.12). */
export function foilInk(ink: string): boolean {
  const n = parseInt(ink.replace('#', '').slice(0, 6), 16)
  const lum = (0.2126 * (n >> 16) + 0.7152 * ((n >> 8) & 255) + 0.0722 * (n & 255)) / 255
  return lum > 0.5
}

/** Кегль надписи на корешке: самое длинное слово должно влезть в высоту корешка целиком, без переноса посреди слова. */
export function spineFont(title: string): number {
  const longest = Math.max(...title.split(/\s+|(?<=-)/).map((w) => w.length))
  return Math.max(6, Math.min(12.5, 47 / (longest * 0.56)))
}

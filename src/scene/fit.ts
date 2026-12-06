/** Ужать шрифт элемента шагами по 0.5px, пока текст не влезет в свою рамку (или не дойдёт до min). */
export function fitFont(el: HTMLElement | null, min: number, box: HTMLElement | null = el, start?: number) {
  if (!el || !box) return
  el.style.fontSize = start ? `${start}px` : ''
  let fs = parseFloat(getComputedStyle(el).fontSize)
  const over = () => el.scrollWidth > box.clientWidth || el.scrollHeight > box.clientHeight
  while (over() && fs > min) {
    fs -= 0.5
    el.style.fontSize = `${fs}px`
  }
}

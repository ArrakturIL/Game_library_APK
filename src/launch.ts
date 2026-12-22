/** Комната не должна остаться спрятанной из-за того, что в ней что-то не загрузилось. */
const LONGEST_MS = 4000

/** Комната стоит целиком (или объёмной не будет): заставка из index.html растворяется. */
export function liftLaunch() {
  const cover = document.getElementById('launch')
  if (!cover || cover.classList.contains('up')) return
  cover.classList.add('up')
  window.setTimeout(() => cover.remove(), 300)
}

window.setTimeout(liftLaunch, LONGEST_MS)

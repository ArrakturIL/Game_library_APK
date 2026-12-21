/** Тянет ли телефон объёмную комнату. Не тянет или просят плоскую (?flat) — остаётся рисованная. */
export function supports3d(): boolean {
  if (new URLSearchParams(location.search).has('flat')) return false
  const mem = (navigator as { deviceMemory?: number }).deviceMemory
  if (mem !== undefined && mem < 3) return false
  try {
    const gl = document.createElement('canvas').getContext('webgl2')
    gl?.getExtension('WEBGL_lose_context')?.loseContext()
    return !!gl
  } catch {
    return false
  }
}

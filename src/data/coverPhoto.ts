/**
 * Фото коробки → обложка: квадрат из центра кадра, 360×360, JPEG до ~45 КБ.
 * Хранится прямо в карточке игры (data:-ссылка), поэтому расходится по телефонам вместе с игрой.
 */
export const COVER_SIZE = 360
export const MAX_COVER_CHARS = 60_000

/** Можно ли считать строку обложкой: ссылка https или наш снимок. */
export function isCoverUrl(v: unknown): v is string {
  if (typeof v !== 'string') return false
  if (/^https:\/\//.test(v)) return v.length < 2000
  return /^data:image\/(jpeg|webp|png);base64,[A-Za-z0-9+/=]+$/.test(v) && v.length <= MAX_COVER_CHARS
}

/** Квадрат из центра: какую часть исходника брать. */
export function centerSquare(w: number, h: number): { sx: number; sy: number; side: number } {
  const side = Math.min(w, h)
  return { sx: Math.round((w - side) / 2), sy: Math.round((h - side) / 2), side }
}

function loadImage(file: Blob): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file)
    const img = new Image()
    img.onload = () => {
      URL.revokeObjectURL(url)
      resolve(img)
    }
    img.onerror = () => {
      URL.revokeObjectURL(url)
      reject(new Error('Не получилось открыть фото'))
    }
    img.src = url
  })
}

export async function photoToCover(file: Blob): Promise<string> {
  const img = await loadImage(file)
  const { sx, sy, side } = centerSquare(img.naturalWidth, img.naturalHeight)
  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = COVER_SIZE
  const ctx = canvas.getContext('2d')
  if (!ctx) throw new Error('Не получилось обработать фото')
  ctx.imageSmoothingQuality = 'high'
  ctx.drawImage(img, sx, sy, side, side, 0, 0, COVER_SIZE, COVER_SIZE)
  for (const q of [0.78, 0.68, 0.58, 0.48, 0.38]) {
    const url = canvas.toDataURL('image/jpeg', q)
    if (url.length <= MAX_COVER_CHARS) return url
  }
  throw new Error('Фото получилось слишком тяжёлым')
}

/** Открывается ли картинка по ссылке (ИИ иногда выдумывает адреса). */
export function imageLoads(url: string, timeoutMs = 10_000): Promise<boolean> {
  if (url.startsWith('data:')) return Promise.resolve(true)
  return new Promise((resolve) => {
    const img = new Image()
    const t = setTimeout(() => done(false), timeoutMs)
    const done = (ok: boolean) => {
      clearTimeout(t)
      img.onload = img.onerror = null
      resolve(ok)
    }
    img.onload = () => done(img.naturalWidth > 1)
    img.onerror = () => done(false)
    img.src = url
  })
}

/** Проверить обложки пачкой (по 6 одновременно); вернуть ссылки, которые не открылись. */
export async function brokenCovers(urls: string[], check: (u: string) => Promise<boolean> = imageLoads): Promise<Set<string>> {
  const bad = new Set<string>()
  const queue = [...new Set(urls)]
  await Promise.all(
    Array.from({ length: Math.min(6, queue.length) }, async () => {
      for (let u = queue.shift(); u !== undefined; u = queue.shift()) if (!(await check(u))) bad.add(u)
    }),
  )
  return bad
}

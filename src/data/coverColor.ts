/**
 * Цвет корешка по обложке игры: берём «характерный» цвет картинки (насыщенные пиксели весят больше,
 * почти белое и почти чёрное не считаем). Считается один раз на телефоне и запоминается по адресу обложки.
 * Если картинку нельзя прочитать (чужой сайт не разрешает) — остаётся цвет из палитры.
 */
// coverColors2: прежние «не прочитать» (BGG без разрешения) пересчитываем через наш сервер
import { thumbFromImage } from './coverThumb'

const KEY = 'nastolki:coverColors2'
let cache: Record<string, string> = {}
try {
  localStorage.removeItem('nastolki:coverColors')
  cache = JSON.parse(localStorage.getItem(KEY) ?? '{}')
} catch {
  cache = {}
}
let version = 0
const subs = new Set<() => void>()
const pending = new Set<string>()

export const coverColorVersion = () => version
export function subscribeCoverColors(f: () => void) {
  subs.add(f)
  return () => void subs.delete(f)
}

/** Цвет обложки, если уже посчитан; '' — посчитать нельзя. */
export function cachedCoverColor(url?: string): string | undefined {
  if (!url) return undefined
  const c = cache[url]
  return c || undefined
}

/** Выбрать характерный цвет из RGBA-пикселей. Экспортировано для теста. */
export function pickColor(px: Uint8ClampedArray): string | undefined {
  let r = 0, g = 0, b = 0, w = 0
  for (let i = 0; i < px.length; i += 4) {
    if (px[i + 3] < 128) continue
    const R = px[i], G = px[i + 1], B = px[i + 2]
    const max = Math.max(R, G, B), min = Math.min(R, G, B)
    const l = (max + min) / 2
    if (l > 235 || l < 20) continue
    const s = max === 0 ? 0 : (max - min) / max
    const k = 0.15 + s * s * 3
    r += R * k; g += G * k; b += B * k; w += k
  }
  if (!w) return undefined
  const hex = (x: number) => Math.round(x / w).toString(16).padStart(2, '0')
  return `#${hex(r)}${hex(g)}${hex(b)}`
}

/** Цвет надписи для фона: тёмные чернила на светлом, светлая бумага на тёмном. */
export function inkFor(bg: string): string {
  const n = parseInt(bg.slice(1), 16)
  const [r, g, b] = [n >> 16, (n >> 8) & 255, n & 255].map((v) => {
    const c = v / 255
    return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4
  })
  const lum = 0.2126 * r + 0.7152 * g + 0.0722 * b
  return lum > 0.32 ? '#2A1A0A' : '#F7E8C8'
}

function save() {
  try {
    localStorage.setItem(KEY, JSON.stringify(cache))
  } catch {
    /* место кончилось — посчитаем в следующий раз */
  }
  version++
  subs.forEach((f) => f())
}

/** Посчитать цвета для обложек, которых ещё нет в памяти (по одной, в фоне). */
export async function fillCoverColors(urls: (string | undefined)[]): Promise<void> {
  const todo = [...new Set(urls.filter((u): u is string => !!u && !(u in cache) && !pending.has(u)))]
  for (const url of todo) {
    pending.add(url)
    cache[url] = (await colorOf(url).catch(() => undefined)) ?? ''
    pending.delete(url)
    save()
  }
}

function colorOf(url: string): Promise<string | undefined> {
  return new Promise((resolve) => {
    const img = new Image()
    img.crossOrigin = 'anonymous'
    img.onload = () => {
      try {
        const c = document.createElement('canvas')
        c.width = c.height = 24
        const ctx = c.getContext('2d', { willReadFrequently: true })
        if (!ctx) return resolve(undefined)
        ctx.drawImage(img, 0, 0, 24, 24)
        resolve(pickColor(ctx.getImageData(0, 0, 24, 24).data))
        // Картинка уже загружена — заодно сохраним её маленькую копию для полок и стола.
        void thumbFromImage(url, img).catch(() => undefined)
      } catch {
        resolve(undefined) // картинка с чужого сайта без разрешения — читать нельзя
      }
    }
    img.onerror = () => resolve(undefined)
    setTimeout(() => resolve(undefined), 8000)
    img.src = readableUrl(url)
  })
}

/** Картинку с чужого сайта читаем через /api/img (там разрешено), data: и свои — как есть. */
export function readableUrl(url: string): string {
  return /^https?:/i.test(url) && !url.startsWith(location.origin) ? `/api/img?u=${encodeURIComponent(url)}` : url
}

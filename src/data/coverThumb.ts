/**
 * Маленькие копии обложек для экрана.
 * Обложки из BGG — оригиналы по 0,1–4 МБ (у одной библиотеки из 37 игр — 27 МБ). На полке коробка 42 точки,
 * на столе 140, поэтому каждый запуск грузить и раскодировать оригиналы незачем: один раз уменьшаем
 * на телефоне (короткая сторона 480 пикселей — с запасом для экрана с плотностью ×3) и храним в Cache Storage.
 * Дальше картинка берётся с телефона мгновенно и без сети.
 */
import { readableUrl } from './coverColor'

const CACHE = 'nastolki-thumbs-v1'
/** Короткая сторона уменьшенной обложки, пикселей */
export const THUMB_SIDE = 480

const ready = new Map<string, string>() // адрес обложки → blob: маленькой копии
const failed = new Set<string>() // уменьшить нельзя (чужой сайт, ошибка) — показываем оригинал
const checked = new Set<string>() // уже смотрели в Cache Storage
const busy = new Set<string>()
let version = 0
const subs = new Set<() => void>()

export const thumbVersion = () => version
export function subscribeThumbs(f: () => void) {
  subs.add(f)
  return () => void subs.delete(f)
}
const bump = () => {
  version++
  subs.forEach((f) => f())
}

/** Нужна ли обложке маленькая копия: только картинки с чужих сайтов (свои фото — data:, они и так маленькие). */
export const needsThumb = (url?: string): url is string => !!url && /^https?:/i.test(url)

/**
 * Что показать вместо обложки:
 * - маленькая копия, если готова;
 * - оригинал, если уменьшить нельзя или если просили «без ожидания» (стол — там важнее сразу);
 * - undefined, пока копия готовится (коробка остаётся своего цвета, оригинал не качаем дважды).
 */
export function coverSrc(url: string | undefined, waitForThumb = true): string | undefined {
  if (!needsThumb(url)) return url
  const t = ready.get(url)
  if (t) return t
  if (failed.has(url) || !waitForThumb || typeof caches === 'undefined') return url
  return undefined
}

let cachePromise: Promise<Cache> | undefined
const openCache = () => (cachePromise ??= caches.open(CACHE))
const keyOf = (url: string) => `/thumb?u=${encodeURIComponent(url)}`

/** Уменьшить картинку (короткая сторона THUMB_SIDE). Прозрачные остаются PNG, остальные — JPEG. Экспортировано для теста. */
export function thumbSize(w: number, h: number, side = THUMB_SIDE): [number, number] {
  const k = Math.min(1, side / Math.min(w, h))
  return [Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k))]
}

async function shrink(img: HTMLImageElement): Promise<Blob | null> {
  const [w, h] = thumbSize(img.naturalWidth, img.naturalHeight)
  const c = document.createElement('canvas')
  c.width = w
  c.height = h
  const ctx = c.getContext('2d', { willReadFrequently: true })
  if (!ctx) return null
  ctx.drawImage(img, 0, 0, w, h)
  const px = ctx.getImageData(0, 0, w, h).data // бросит, если картинку читать нельзя
  let alpha = false
  for (let i = 3; i < px.length; i += 4 * 7) if (px[i] < 250) { alpha = true; break }
  return new Promise((res) => c.toBlob(res, alpha ? 'image/png' : 'image/jpeg', 0.86))
}

function loadImage(url: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const img = new Image()
    img.crossOrigin = 'anonymous'
    img.decoding = 'async'
    img.onload = () => resolve(img)
    img.onerror = () => reject(new Error('img'))
    setTimeout(() => reject(new Error('timeout')), 20000)
    img.src = readableUrl(url)
  })
}

/** Сохранить маленькую копию из уже загруженной картинки (цвет корешка считается из той же загрузки). */
export async function thumbFromImage(url: string, img: HTMLImageElement): Promise<void> {
  if (!needsThumb(url) || ready.has(url) || typeof caches === 'undefined') return
  const blob = await shrink(img)
  if (!blob) throw new Error('canvas')
  await (await openCache()).put(keyOf(url), new Response(blob, { headers: { 'content-type': blob.type } }))
  ready.set(url, URL.createObjectURL(blob))
  failed.delete(url)
  bump()
}

/**
 * Подготовить обложки: сначала смотрим, что уже лежит на телефоне (быстро, все сразу),
 * потом по одной уменьшаем недостающие (make = false — только посмотреть). Первыми — те, что видны на экране.
 */
export async function ensureThumbs(urls: (string | undefined)[], make = true): Promise<void> {
  if (typeof caches === 'undefined') return
  const list = [...new Set(urls.filter(needsThumb))]
  const fresh = list.filter((u) => !checked.has(u))
  if (fresh.length) {
    fresh.forEach((u) => checked.add(u))
    const cache = await openCache().catch(() => undefined)
    if (!cache) {
      fresh.forEach((u) => failed.add(u))
      return bump()
    }
    const hits = await Promise.all(fresh.map((u) => cache.match(keyOf(u)).then((r) => r?.blob()).catch(() => undefined)))
    hits.forEach((b, i) => b && ready.set(fresh[i], URL.createObjectURL(b)))
    bump()
  }
  if (!make) return
  for (const url of list) {
    if (ready.has(url) || failed.has(url) || busy.has(url)) continue
    busy.add(url)
    try {
      await thumbFromImage(url, await loadImage(url))
    } catch {
      failed.add(url) // не вышло — показываем оригинал, попробуем при следующем запуске
      bump()
    } finally {
      busy.delete(url)
    }
  }
}

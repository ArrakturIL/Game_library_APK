/**
 * /api/img?u=<адрес> — обложка с чужого сайта через наш сервер, чтобы телефон мог прочитать её цвет
 * (BGG не разрешает браузеру читать пиксели своих картинок). Только картинки с известных сайтов обложек.
 */
const HOSTS = [/(^|\.)geekdo-images\.com$/, /(^|\.)wikimedia\.org$/, /(^|\.)gameupc\.com$/]
const MAX = 12 * 1024 * 1024

export function allowedImage(u: string): boolean {
  try {
    const url = new URL(u)
    return url.protocol === 'https:' && HOSTS.some((h) => h.test(url.hostname))
  } catch {
    return false
  }
}

export async function handleImg(request: Request): Promise<Response> {
  const u = new URL(request.url).searchParams.get('u') ?? ''
  if (request.method !== 'GET' || !allowedImage(u)) return new Response('bad url', { status: 400 })
  const r = await fetch(u, {
    headers: { 'User-Agent': 'Nastolki/1.0 (board game library)' },
    cf: { cacheEverything: true, cacheTtl: 30 * 86400 },
  } as RequestInit)
  const type = r.headers.get('content-type') ?? ''
  const len = Number(r.headers.get('content-length') ?? 0)
  if (!r.ok || !type.startsWith('image/') || len > MAX) return new Response('no image', { status: 502 })
  return new Response(r.body, {
    headers: {
      'content-type': type,
      'cache-control': 'public, max-age=2592000, immutable',
      'access-control-allow-origin': '*',
    },
  })
}

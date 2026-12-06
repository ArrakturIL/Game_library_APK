import { type Db, handle } from '../../src/server/api'
import { handleLookup } from '../../src/server/lookup'
import { type Ai, handleTitles } from '../../src/server/titles'
import { handleGameInfo } from '../../src/server/gameInfo'
import { handleCover } from '../../src/server/covers'
import { handleImg } from '../../src/server/img'

interface Ctx {
  request: Request
  env: { DB: Db; AI?: Ai; BGG_TOKEN?: string; GAMEUPC_URL?: string; GAMEUPC_KEY?: string }
}

/**
 * Cloudflare Pages Function: все /api/* идут сюда, база — привязка D1 «DB».
 * /api/bgg/* и /api/barcode — поиск игр снаружи (токен BGG — секрет проекта Pages), остальное — облако библиотек.
 */
export const onRequest = async ({ request, env }: Ctx): Promise<Response> => {
  const ip = request.headers.get('CF-Connecting-IP') ?? 'unknown'
  try {
    const path = new URL(request.url).pathname
    if (path === '/api/gameinfo') return await handleGameInfo(request, env, ip)
    if (path === '/api/cover') return await handleCover(request, env, ip)
    if (path === '/api/img') return await handleImg(request)
    if (path === '/api/titles') return await handleTitles(request, env, ip)
    if (path.startsWith('/api/bgg/') || path === '/api/barcode') return await handleLookup(request, env, ip)
    return await handle(request, env.DB, ip)
  } catch (e) {
    console.error(e)
    return new Response(JSON.stringify({ error: 'Ошибка сервера' }), {
      status: 500,
      headers: { 'content-type': 'application/json; charset=utf-8' },
    })
  }
}

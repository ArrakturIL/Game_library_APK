import { type Db, handle } from '../../src/server/api'

interface Ctx {
  request: Request
  env: { DB: Db }
}

/** Cloudflare Pages Function: все /api/* идут в общий обработчик, база — привязка D1 «DB». */
export const onRequest = async ({ request, env }: Ctx): Promise<Response> => {
  try {
    return await handle(request, env.DB, request.headers.get('CF-Connecting-IP') ?? 'unknown')
  } catch (e) {
    console.error(e)
    return new Response(JSON.stringify({ error: 'Ошибка сервера' }), {
      status: 500,
      headers: { 'content-type': 'application/json; charset=utf-8' },
    })
  }
}

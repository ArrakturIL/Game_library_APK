import type { NastolkiDB } from './db'

/**
 * Сторож базы на телефоне. В Safari на iPhone (особенно в приложении с экрана «Домой») IndexedDB иногда
 * «засыпает»: после сворачивания или перезагрузки запросы к ней просто не отвечают — полки пустые, имени нет.
 * Раз в момент запуска и при каждом возврате в приложение делаем короткий запрос; не ответил за 2,5 с —
 * переоткрываем соединение, а если и это не помогло — один раз перезагружаем страницу.
 */
export function watchDb(db: NastolkiDB, opts: { timeout?: number; reload?: () => void } = {}) {
  const timeout = opts.timeout ?? 2500
  const reload = opts.reload ?? (() => location.reload())
  const ping = () =>
    Promise.race([
      db.libraries.count().then(() => true),
      new Promise<boolean>((res) => setTimeout(() => res(false), timeout)),
    ]).catch(() => false)

  let checking = false
  const check = async () => {
    if (checking) return
    checking = true
    try {
      if (await ping()) return sessionStorage.removeItem('nastolki:dbReload')
      db.close()
      await db.open().catch(() => undefined)
      if (await ping()) return
      // Перезагрузка — не чаще раза в минуту, чтобы не уйти в петлю.
      const last = Number(sessionStorage.getItem('nastolki:dbReload') ?? 0)
      if (Date.now() - last > 60_000) {
        sessionStorage.setItem('nastolki:dbReload', String(Date.now()))
        reload()
      }
    } finally {
      checking = false
    }
  }
  // Соединение закрылось само (iOS убил его в фоне) — открыть снова.
  db.on('close', () => void db.open().catch(() => undefined))
  void check()
  const onVisible = () => document.visibilityState === 'visible' && void check()
  document.addEventListener('visibilitychange', onVisible)
  window.addEventListener('pageshow', onVisible)
  return () => {
    document.removeEventListener('visibilitychange', onVisible)
    window.removeEventListener('pageshow', onVisible)
  }
}

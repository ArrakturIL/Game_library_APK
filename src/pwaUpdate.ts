import { registerSW } from 'virtual:pwa-register'

/**
 * Обновление установленного приложения без ручных перезапусков.
 * Новую версию проверяем при запуске, при возврате в приложение и раз в полчаса.
 * Перезагружаемся, только когда это незаметно: в первые секунды после запуска
 * или когда приложение свёрнуто, — чтобы не сбить человека посреди правки игры.
 */
export function setupPwaUpdate(): void {
  const started = performance.now()
  let pending = false
  const reloadIfQuiet = () => {
    if (!pending) return
    if (document.visibilityState === 'hidden' || performance.now() - started < 8000) window.location.reload()
  }
  registerSW({
    immediate: true,
    onNeedReload: () => {
      pending = true
      reloadIfQuiet()
    },
    onRegisteredSW: (_url, reg) => {
      if (!reg) return
      const check = () => void reg.update().catch(() => undefined)
      window.setInterval(check, 30 * 60_000)
      document.addEventListener('visibilitychange', () => {
        if (document.visibilityState === 'visible') check()
        else reloadIfQuiet()
      })
    },
  })
}

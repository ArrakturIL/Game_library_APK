import { useCallback, useEffect, useRef, useState } from 'react'
import { useLiveQuery } from 'dexie-react-hooks'
import { db } from './data/db'
import { httpApi, syncAll } from './data/sync'
import type { Library } from './data/types'

export const cloud = httpApi()

export interface SyncState {
  busy: boolean
  error?: string
}

/**
 * Фоновая синхронизация (свои игры профиля и общие библиотеки): при запуске, при возврате в приложение,
 * при появлении сети, вскоре после любой правки и для подстраховки раз в 5 минут, пока приложение на экране.
 * Ещё — по просьбе: тап по медали со счётом, «Обновить» в профиле, открытие списка полок.
 * Фоновая идёт молча; медаль мерцает только после тапа по ней или по «Обновить».
 */
export function useSync(library: Library | undefined): SyncState & { run: (manual?: boolean) => void } {
  const [state, setState] = useState<SyncState>({ busy: false })
  const running = useRef(false)
  const again = useRef(false)
  const signedIn = library?.token

  // busy (мерцание медали, «обновляю…») — только когда обновить попросил человек; фоновая синхронизация идёт тихо.
  const run = useCallback(async (manual = false) => {
    if (manual) setState((s) => ({ ...s, busy: true }))
    if (running.current) {
      again.current = true
      return
    }
    running.current = true
    try {
      do {
        again.current = false
        await syncAll(db, cloud)
      } while (again.current)
      setState({ busy: false })
    } catch (e) {
      setState({ busy: false, error: (e as Error).message })
    } finally {
      running.current = false
    }
  }, [])

  useEffect(() => {
    if (!signedIn) return
    const visible = () => document.visibilityState === 'visible'
    const onVisible = () => visible() && void run()
    const onOnline = () => void run()
    document.addEventListener('visibilitychange', onVisible)
    window.addEventListener('online', onOnline)
    const timer = window.setInterval(onVisible, 5 * 60_000)
    const first = window.setTimeout(onOnline, 0)
    return () => {
      window.clearTimeout(first)
      document.removeEventListener('visibilitychange', onVisible)
      window.removeEventListener('online', onOnline)
      window.clearInterval(timer)
    }
  }, [signedIn, run])

  const pending = useLiveQuery(() => db.games.where('dirty').equals(1).count(), [])
  useEffect(() => {
    if (!signedIn || !pending) return
    const t = window.setTimeout(() => void run(), 1500)
    return () => window.clearTimeout(t)
  }, [signedIn, pending, run])

  return { ...state, run }
}

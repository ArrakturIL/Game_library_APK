import { useCallback, useEffect, useRef, useState } from 'react'
import { useLiveQuery } from 'dexie-react-hooks'
import { db } from './data/db'
import { claimOrphans, httpApi, syncOnce } from './data/sync'
import type { Library } from './data/types'

export const cloud = httpApi()

export interface SyncState {
  busy: boolean
  error?: string
}

/**
 * Фоновая синхронизация общей библиотеки: при запуске, при возврате в приложение,
 * при появлении сети, раз в минуту, пока приложение открыто, и вскоре после любой правки.
 */
export function useSync(library: Library | undefined): SyncState & { run: () => void } {
  const [state, setState] = useState<SyncState>({ busy: false })
  const running = useRef(false)
  const again = useRef(false)
  const code = library?.code

  const run = useCallback(async () => {
    if (running.current) {
      again.current = true
      return
    }
    running.current = true
    setState((s) => ({ ...s, busy: true }))
    try {
      await claimOrphans(db)
      do {
        again.current = false
        await syncOnce(db, cloud)
      } while (again.current)
      setState({ busy: false })
    } catch (e) {
      setState({ busy: false, error: (e as Error).message })
    } finally {
      running.current = false
    }
  }, [])

  useEffect(() => {
    if (!code) return
    const visible = () => document.visibilityState === 'visible'
    const onVisible = () => visible() && void run()
    const onOnline = () => void run()
    document.addEventListener('visibilitychange', onVisible)
    window.addEventListener('online', onOnline)
    const timer = window.setInterval(onVisible, 60_000)
    const first = window.setTimeout(onOnline, 0)
    return () => {
      window.clearTimeout(first)
      document.removeEventListener('visibilitychange', onVisible)
      window.removeEventListener('online', onOnline)
      window.clearInterval(timer)
    }
  }, [code, run])

  const pending = useLiveQuery(() => db.games.where('dirty').equals(1).count(), [])
  useEffect(() => {
    if (!code || !pending) return
    const t = window.setTimeout(() => void run(), 1500)
    return () => window.clearTimeout(t)
  }, [code, pending, run])

  return { ...state, run }
}

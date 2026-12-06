import 'fake-indexeddb/auto'
import { describe, expect, it, vi } from 'vitest'
import { NastolkiDB } from './db'
import { watchDb } from './dbWatch'

const store = new Map<string, string>()
vi.stubGlobal('document', { visibilityState: 'visible', addEventListener: () => {}, removeEventListener: () => {} })
vi.stubGlobal('window', { addEventListener: () => {}, removeEventListener: () => {} })
vi.stubGlobal('sessionStorage', { getItem: (k: string) => store.get(k) ?? null, setItem: (k: string, v: string) => store.set(k, v), removeItem: (k: string) => store.delete(k) })

describe('сторож базы', () => {
  it('живая база: ничего не трогает', async () => {
    const db = new NastolkiDB('w1')
    const reload = vi.fn()
    const stop = watchDb(db, { timeout: 200, reload })
    await new Promise((r) => setTimeout(r, 400))
    expect(reload).not.toHaveBeenCalled()
    stop()
  })
  it('зависшая база: переоткрывает, а если не помогло — перезагружает один раз', async () => {
    const db = new NastolkiDB('w2')
    const hang = vi.spyOn(db.libraries, 'count').mockImplementation(() => new Promise(() => {}) as never)
    const reload = vi.fn()
    const stop = watchDb(db, { timeout: 50, reload })
    await new Promise((r) => setTimeout(r, 400))
    expect(reload).toHaveBeenCalledTimes(1)
    hang.mockRestore()
    stop()
  })
})

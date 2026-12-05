import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { CameraError, beep, canonicalCode, closeCamera, getDetector, openCamera, validCheckDigit } from '../scan'
import { resolveCode, type Resolved } from '../data/resolveCode'
import { addLater, loadLater, type LaterItem } from '../data/scanLater'
import type { Game, NewGame } from '../data/types'
import { plural } from '../plural'
import { BggCredit } from './BggSearchSheet'

type Mode = 'one' | 'row'

interface LogItem {
  code: string
  state: 'wait' | 'added' | 'have' | 'later' | 'error'
  title?: string
}

interface Props {
  existing: Game[]
  /** одна игра: что нашлось по коду (дальше решает приложение — форма, поиск или открыть игру) */
  onResolved: (r: Resolved) => void
  /** подряд: поставить найденную игру на полку без вопросов */
  onAdd: (draft: NewGame) => Promise<void>
  /** разобрать отложенный код */
  onLater: (item: LaterItem) => void
  /** коробка уже на полке: привязать код и подставить обложку, если её не было */
  onHave: (game: Game, code: string, cover?: string) => void
  onClose: () => void
}

/** Скан штрихкода камерой: одной коробки или подряд. */
export function ScanSheet({ existing, onResolved, onAdd, onLater, onHave, onClose }: Props) {
  const [mode, setMode] = useState<Mode>('one')
  const [camError, setCamError] = useState('')
  const [ready, setReady] = useState(false)
  const [busy, setBusy] = useState(false)
  const [typed, setTyped] = useState('')
  const [log, setLog] = useState<LogItem[]>([])
  const [later, setLater] = useState<LaterItem[]>(() => loadLater())
  const video = useRef<HTMLVideoElement>(null)
  // Свежие значения для цикла распознавания (он живёт вне рендера).
  const live = useRef({ mode, existing, busy, seen: new Map<string, number>(), queue: Promise.resolve() })
  const handleRef = useRef<(code: string) => void>(() => {})
  const handle = (raw: string) => {
    const code = canonicalCode(raw)
    const l = live.current
    const t = Date.now()
    if ((l.seen.get(code) ?? 0) > t - 3000) return
    l.seen.set(code, t)
    if (l.mode === 'one') {
      if (l.busy) return
      beep()
      setBusy(true)
      resolveCode(code, l.existing)
        .then(onResolved)
        .catch(() => onResolved({ kind: 'none', code }))
      return
    }
    // Подряд: каждую коробку один раз за заход, дальше — в очередь, камера не останавливается.
    if (log.some((x) => x.code === code)) return
    beep()
    setLog((xs) => [{ code, state: 'wait' }, ...xs])
    const set = (patch: Partial<LogItem>) => setLog((xs) => xs.map((x) => (x.code === code ? { ...x, ...patch } : x)))
    l.queue = l.queue.then(async () => {
      try {
        const r = await resolveCode(code, live.current.existing)
        if (r.kind === 'have') {
          onHave(r.game, code, r.cover)
          set({ state: 'have', title: r.game.title })
        }
        else if (r.kind === 'found' && r.sure) {
          await onAdd(r.draft)
          set({ state: 'added', title: r.draft.title })
        } else {
          const name = r.kind === 'found' || r.kind === 'similar' ? r.draft.title : r.kind === 'name' ? r.name : undefined
          setLater(addLater({ code, name, at: Date.now() }))
          set({ state: 'later', title: name })
        }
      } catch {
        setLater(addLater({ code, at: Date.now() }))
        set({ state: 'later' })
      }
    })
  }

  useLayoutEffect(() => {
    live.current.mode = mode
    live.current.existing = existing
    live.current.busy = busy
    handleRef.current = handle
  })

  // Камера и цикл распознавания.
  useEffect(() => {
    let stream: MediaStream | undefined
    let stop = false
    let timer = 0
    ;(async () => {
      try {
        const [s, detector] = await Promise.all([openCamera(video.current!), getDetector()])
        stream = s
        if (stop) return closeCamera(s)
        setReady(true)
        const tick = async () => {
          if (stop) return
          const v = video.current
          if (v && v.readyState >= 2 && !(live.current.mode === 'one' && live.current.busy)) {
            try {
              const found = await detector.detect(v)
              const hit = found.map((b) => b.rawValue).find(validCheckDigit)
              if (hit) handleRef.current(hit)
            } catch {
              // кадр не прочитался — следующий
            }
          }
          timer = window.setTimeout(tick, 150)
        }
        tick()
      } catch (e) {
        setCamError(e instanceof CameraError ? e.message : 'Не получилось включить сканер')
      }
    })()
    return () => {
      stop = true
      window.clearTimeout(timer)
      closeCamera(stream)
    }
  }, [])

  const submitTyped = () => {
    const code = typed.replace(/\D/g, '')
    if (code.length < 8) return
    setTyped('')
    live.current.seen.delete(canonicalCode(code))
    handleRef.current(code)
  }

  const added = log.filter((x) => x.state === 'added').length
  const stateText: Record<LogItem['state'], string> = { wait: 'ищу…', added: 'на полке ✓', have: 'уже есть', later: 'потом', error: 'ошибка' }

  return (
    <div className="sheet scan" role="dialog" aria-label="Скан штрихкода">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <h2>Штрихкод</h2>
      <div className="chips modes">
        <button type="button" className={`chip${mode === 'one' ? ' on' : ''}`} aria-pressed={mode === 'one'} onClick={() => setMode('one')}>Одна игра</button>
        <button type="button" className={`chip${mode === 'row' ? ' on' : ''}`} aria-pressed={mode === 'row'} onClick={() => setMode('row')}>Подряд</button>
      </div>
      <div className={`viewfinder${busy && mode === 'one' ? ' paused' : ''}`}>
        <video ref={video} playsInline muted />
        {ready && !camError && <i className="aim" />}
        {!ready && !camError && <p>Включаю камеру…</p>}
        {camError && <p>{camError}</p>}
        {busy && mode === 'one' && <p>Ищу игру…</p>}
      </div>
      <p className="hint">
        {mode === 'one'
          ? 'Наведи на штрихкод на дне или боку коробки.'
          : 'Води камерой по коробкам одну за другой. Найденные встанут на полки сами, остальные отложатся.'}
      </p>
      <div className="typed">
        <input inputMode="numeric" placeholder="или введи цифры кода" value={typed} onChange={(e) => setTyped(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && submitTyped()} aria-label="Цифры штрихкода" />
        <button type="button" className="btn" onClick={submitTyped} disabled={typed.replace(/\D/g, '').length < 8}>Найти</button>
      </div>
      <div className="scroll">
        {mode === 'row' && log.length > 0 && (
          <>
            <p className="sum">
              За этот заход: <b>{log.length}</b> {plural(log.length, ['коробка', 'коробки', 'коробок'])}, на полки встало {added}.
            </p>
            <ul className="preview">
              {log.map((x) => (
                <li key={x.code} className={x.state === 'have' ? 'dup' : ''}>
                  <span>{x.title ?? x.code}</span>
                  <small>{stateText[x.state]}</small>
                </li>
              ))}
            </ul>
          </>
        )}
        {later.length > 0 && (
          <>
            <p className="sum">Разобрать потом: <b>{later.length}</b>. Нажми — найдём по названию, код запомнится.</p>
            <ul className="preview hits">
              {later.map((x) => (
                <li key={x.code}>
                  <button type="button" onClick={() => onLater(x)}>
                    <span>{x.name ?? 'Неизвестная коробка'}</span>
                    <small>{x.code}</small>
                  </button>
                </li>
              ))}
            </ul>
          </>
        )}
      </div>
      <BggCredit />
    </div>
  )
}

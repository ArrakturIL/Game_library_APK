import { useEffect, useRef, useState } from 'react'
import bggLogo from '../assets/powered-by-bgg.png'
import { LookupError, aiGameInfo, findExisting, searchBgg, thingsBgg, toNewGame, type BggHit } from '../data/bgg'
import type { Game, NewGame } from '../data/types'

interface Props {
  /** с чего начать поиск (название из базы штрихкодов) */
  initialQuery?: string
  /** код с коробки: привяжется к игре, которую выберут */
  barcode?: string
  /** пояснение сверху: например, «код не нашёлся» */
  note?: string
  existing: Game[]
  /** выбрали игру из BGG — открыть форму с заполненными полями */
  onPick: (draft: NewGame) => void
  /** выбрали игру, которая уже на полке, а с собой есть код — привязать код к ней */
  onAttach: (game: Game, barcode: string) => void
  onManual: (draft: Partial<NewGame>) => void
  onClose: () => void
}

export function BggCredit() {
  return (
    <a className="bggcredit" href="https://boardgamegeek.com" target="_blank" rel="noreferrer">
      <img src={bggLogo} alt="Powered by BGG" width={152} height={38} />
    </a>
  )
}

/** Поиск одной игры по названию в BoardGameGeek. */
export function BggSearchSheet({ initialQuery = '', barcode, note, existing, onPick, onAttach, onManual, onClose }: Props) {
  const [q, setQ] = useState(initialQuery)
  const [found, setHits] = useState<BggHit[]>()
  const [error, setError] = useState('')
  const [off, setOff] = useState(false)
  const [busy, setBusy] = useState(false)
  const [loadingId, setLoadingId] = useState<number>()
  const ctrl = useRef<AbortController>(undefined)

  // Ищем по мере набора, с паузой, чтобы не стрелять запросом на каждую букву.
  useEffect(() => {
    const query = q.trim()
    if (query.length < 2) return
    const t = window.setTimeout(async () => {
      ctrl.current?.abort()
      const c = new AbortController()
      ctrl.current = c
      setBusy(true)
      try {
        const found = await searchBgg(query, c.signal)
        if (c.signal.aborted) return
        // Сначала сами игры, дополнения — ниже; внутри — как отдал BGG.
        setHits([...found.filter((h) => !h.isExpansion), ...found.filter((h) => h.isExpansion)].slice(0, 40))
        setError('')
      } catch (e) {
        if (c.signal.aborted) return
        setError(e instanceof Error ? e.message : 'Что-то пошло не так')
        setOff(e instanceof LookupError && e.off)
      } finally {
        if (!c.signal.aborted) setBusy(false)
      }
    }, 450)
    return () => window.clearTimeout(t)
  }, [q])

  useEffect(() => () => ctrl.current?.abort(), [])

  const pick = async (h: BggHit) => {
    const have = findExisting(existing, { bggId: h.id, title: h.name })
    if (have && barcode) {
      onAttach(have, barcode)
      return
    }
    setLoadingId(h.id)
    try {
      const [t] = await thingsBgg([h.id])
      if (!t) throw new LookupError('BGG не отдал эту игру')
      onPick(toNewGame(t, { barcode, source: barcode ? 'barcode' : 'bgg' }))
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Что-то пошло не так')
      setLoadingId(undefined)
    }
  }

  const hits = q.trim().length >= 2 ? found : undefined
  // BGG не подключён: заполняем карточку по названию встроенным ИИ, чтобы не вбивать всё руками.
  const [aiBusy, setAiBusy] = useState(false)
  const fillByAi = async () => {
    const title = q.trim()
    if (title.length < 2) return
    setAiBusy(true)
    setError('')
    try {
      const info = await aiGameInfo({ title })
      const { ruTitle, ...fields } = info ?? {}
      onPick({ ...fields, title: ruTitle ?? title, categories: fields.categories ?? [], barcodes: barcode ? [barcode] : [], source: barcode ? 'barcode' : 'manual' })
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Что-то пошло не так')
      setAiBusy(false)
    }
  }

  const manualDraft = (): Partial<NewGame> => ({ title: q.trim(), barcodes: barcode ? [barcode] : [], source: barcode ? 'barcode' : 'manual' })

  return (
    <div className="sheet" role="dialog" aria-label="Найти в BoardGameGeek">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <h2>Найти игру</h2>
      {note && <p className="sum">{note}</p>}
      <label className="fld">
        <span>Название{barcode ? ` · код ${barcode}` : ''}</span>
        <input value={q} onChange={(e) => setQ(e.target.value)} autoFocus placeholder="Например, Каркассон или Carcassonne" enterKeyHint="search" />
      </label>
      <div className="scroll">
        {off ? (
          <>
            <p className="sum">Поиск в BoardGameGeek пока не подключён. Проверь название сверху — параметры игры заполню по нему, дальше можно поправить.</p>
            <button type="button" className="btn" onClick={fillByAi} disabled={aiBusy || q.trim().length < 2}>
              {aiBusy ? 'Заполняю…' : 'Заполнить по названию'}
            </button>
          </>
        ) : error ? (
          <p className="err" role="alert">{error}</p>
        ) : busy && !hits ? (
          <p className="sum">Ищу…</p>
        ) : hits && !hits.length ? (
          <p className="sum">Ничего не нашлось. Попробуй по-английски или введи вручную.</p>
        ) : !hits ? (
          <p className="sum">BGG знает почти все игры. Русские издания часто проще найти по английскому названию.</p>
        ) : null}
        {hits && hits.length > 0 && !off && (
          <ul className="preview hits">
            {hits.map((h) => {
              const have = findExisting(existing, { bggId: h.id, title: h.name })
              return (
                <li key={h.id}>
                  <button type="button" onClick={() => pick(h)} disabled={loadingId !== undefined}>
                    <span>{h.name}</span>
                    <small>
                      {loadingId === h.id ? 'загружаю…' : [h.year, h.isExpansion && 'дополнение', have && (barcode ? 'на полке: привязать код' : 'уже на полке')].filter(Boolean).join(' · ')}
                    </small>
                  </button>
                </li>
              )
            })}
          </ul>
        )}
      </div>
      <button type="button" className="btn ghost" onClick={() => onManual(manualDraft())}>Нет в списке — ввести вручную</button>
      <BggCredit />
    </div>
  )
}

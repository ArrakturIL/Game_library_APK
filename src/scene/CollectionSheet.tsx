import { useRef, useState } from 'react'
import { LookupError, collectionBgg, findExisting, thingsBgg, toNewGame } from '../data/bgg'
import type { Game, NewGame } from '../data/types'
import { plural } from '../plural'
import { BggCredit } from './BggSearchSheet'

interface Props {
  existing: Game[]
  onImport: (games: NewGame[]) => Promise<void>
  onClose: () => void
}

interface Item {
  game: NewGame
  duplicate: boolean
}

const NICK_KEY = 'nastolki:bgg-nick'

/** Импорт коллекции BoardGameGeek по нику: всё, что отмечено «есть у меня», кроме дополнений. */
export function CollectionSheet({ existing, onImport, onClose }: Props) {
  const [nick, setNick] = useState(() => localStorage.getItem(NICK_KEY) ?? '')
  const [stage, setStage] = useState('')
  const [error, setError] = useState('')
  const [off, setOff] = useState(false)
  const [items, setItems] = useState<Item[]>()
  const [busy, setBusy] = useState(false)
  const ctrl = useRef<AbortController>(undefined)

  const load = async () => {
    const user = nick.trim()
    if (!user) return
    localStorage.setItem(NICK_KEY, user)
    ctrl.current?.abort()
    const c = new AbortController()
    ctrl.current = c
    setError('')
    setItems(undefined)
    setStage('Спрашиваю BGG…')
    try {
      const owned = await collectionBgg(user, () => setStage('BGG собирает коллекцию, это бывает до минуты…'), c.signal)
      if (!owned.length) {
        setStage('')
        setError('В коллекции нет игр с отметкой «Own». Проверь ник, и что коллекция не скрыта в настройках BGG.')
        return
      }
      setStage(`Загружаю подробности: 0 из ${owned.length}`)
      const things = await thingsBgg(owned.map((o) => o.id), (n) => setStage(`Загружаю подробности: ${n} из ${owned.length}`), c.signal)
      const byId = new Map(things.map((t) => [t.id, t]))
      const list = owned.map((o) => {
        const t = byId.get(o.id)
        const game: NewGame = t
          ? { ...toNewGame(t, { source: 'bgg-collection' }), coverUrl: t.image ?? o.image ?? t.thumbnail }
          : { title: o.name, year: o.year, bggId: o.id, coverUrl: o.image ?? o.thumbnail, source: 'bgg-collection', categories: [], barcodes: [] }
        return { game, duplicate: !!findExisting(existing, { bggId: o.id, title: game.title, altTitles: [o.name, ...(t?.altNames ?? [])] }) }
      })
      // Внутри одной коллекции одинаковые игры тоже не дублируем.
      const seen = new Set<number>()
      const unique: Item[] = []
      for (const i of list) {
        if (i.game.bggId && seen.has(i.game.bggId)) continue
        if (i.game.bggId) seen.add(i.game.bggId)
        unique.push(i)
      }
      setItems(unique)
      setStage('')
    } catch (e) {
      if (c.signal.aborted) return
      setStage('')
      setError(e instanceof Error ? e.message : 'Что-то пошло не так')
      setOff(e instanceof LookupError && e.off)
    }
  }

  const fresh = items?.filter((i) => !i.duplicate) ?? []
  const dupes = items ? items.length - fresh.length : 0

  return (
    <div className="sheet" role="dialog" aria-label="Коллекция BoardGameGeek">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={() => { ctrl.current?.abort(); onClose() }}>×</button>
      <h2>Коллекция BGG</h2>
      <div className="scroll">
        {off ? (
          <p className="sum">Связь с BoardGameGeek ещё не подключена. Как только подключим, здесь можно будет забрать всю коллекцию по нику.</p>
        ) : !items ? (
          <>
            <p className="sum">Если твои игры уже отмечены на BoardGameGeek, напиши ник — заберу всё, что отмечено «есть у меня». Дополнения не беру.</p>
            <div className="typed">
              <input value={nick} onChange={(e) => setNick(e.target.value)} placeholder="Ник на BGG" autoCapitalize="off" autoCorrect="off" spellCheck={false} onKeyDown={(e) => e.key === 'Enter' && load()} aria-label="Ник на BGG" />
              <button type="button" className="btn" onClick={load} disabled={!nick.trim() || !!stage}>Забрать</button>
            </div>
            {stage && <p className="sum">{stage}</p>}
            {error && <p className="err" role="alert">{error}</p>}
          </>
        ) : (
          <>
            <p className="sum">
              У <b>{nick.trim()}</b> {items.length} {plural(items.length, ['игра', 'игры', 'игр'])}
              {dupes > 0 && <>, из них {dupes} уже на полках</>}.
            </p>
            <ul className="preview">
              {items.map((it, i) => (
                <li key={i} className={it.duplicate ? 'dup' : ''}>
                  <span>{it.game.title}</span>
                  <small>
                    {it.duplicate
                      ? 'уже есть'
                      : [
                          it.game.minPlayers && `${it.game.minPlayers}${it.game.maxPlayers && it.game.maxPlayers !== it.game.minPlayers ? `–${it.game.maxPlayers}` : ''} игр.`,
                          it.game.minMinutes && `${it.game.minMinutes} мин`,
                        ].filter(Boolean).join(' · ')}
                  </small>
                </li>
              ))}
            </ul>
            <button type="button" className="btn ghost" onClick={() => setItems(undefined)}>Другой ник</button>
          </>
        )}
      </div>
      {items && (
        <button
          type="button"
          className="save"
          disabled={!fresh.length || busy}
          onClick={async () => {
            setBusy(true)
            await onImport(fresh.map((i) => i.game))
          }}
        >
          {fresh.length ? `Поставить ${fresh.length} на полки` : 'Новых игр нет'}
        </button>
      )}
      <BggCredit />
    </div>
  )
}

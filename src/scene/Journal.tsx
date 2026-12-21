import { play } from '../sound'
import { useMemo, useState } from 'react'
import { useLiveQuery } from 'dexie-react-hooks'
import { AnimatePresence, motion } from 'motion/react'
import { db } from '../data/db'
import { MEEPLE_COLORS } from '../data/firstPlayer'
import { addPlay, dayLabel, dustyIds, gameStats, listPlayers, listPlays, personStats, removePlay, removePlayer, updatePlayer, type Play, type PlaySeat, type Player } from '../data/plays'
import type { Game, Library } from '../data/types'
import { sharedPlays } from '../data/journalStore'
import { GamePicker, Meeple, PlayerPicker, ToolShell } from './ToolShell'
import laurel from '../assets/scene/laurel.webp'
import quill from '../assets/scene/quill.webp'

type VisiblePlay = Play & { ownerName?: string }
type Tab = 'plays' | 'people' | 'games'
const TABS: [Tab, string][] = [['plays', 'Партии'], ['people', 'Игроки'], ['games', 'Игры']]

/** Журнал партий: лента партий, игроки со счётом побед, игры по частоте и «давно не доставали». */
export function Journal({ games, onClose, focus, circle }: { games: Game[]; circle?: Library; onClose: () => void; focus?: string }) {
  const [tab, setTabRaw] = useState<Tab>('plays')
  const [dir, setDir] = useState(1)
  const idx = (t: Tab) => TABS.findIndex(([x]) => x === t)
  const setTab = (t: Tab) => {
    if (t !== tab) play('PAGE', 0.32, 0.95 + idx(t) * 0.05)
    setDir(idx(t) >= idx(tab) ? 1 : -1)
    setTabRaw(t)
  }
  const [open, setOpen] = useState<string | undefined>(focus)
  const [writing, setWriting] = useState(false)
  const plays = useLiveQuery(async () =>
    [...await listPlays(db), ...await sharedPlays(db, circle)].sort((a, b) => b.at - a.at), [circle]) ?? []
  const players = useLiveQuery(() => listPlayers(db), []) ?? []

  return (
    <ToolShell title="Журнал партий" onClose={onClose} className="t-journal">
      <div className="ribbons" role="tablist">
        {TABS.map(([t, label]) => (
          <button key={t} type="button" role="tab" data-quiet aria-selected={tab === t} onClick={() => setTab(t)}>{label}</button>
        ))}
      </div>
      <div className="jbook">
        {/* листаем страницы: вперёд — лист уходит влево вокруг корешка, назад — возвращается */}
        <AnimatePresence mode="wait" initial={false} custom={dir}>
          <motion.div
            key={tab}
            className="jpage"
            custom={dir}
            variants={{
              in: (d: number) => ({ rotateY: d > 0 ? 70 : -70, opacity: 0.2, transformOrigin: d > 0 ? '0% 50%' : '100% 50%' }),
              show: { rotateY: 0, opacity: 1, transition: { type: 'spring', stiffness: 240, damping: 26 } },
              out: (d: number) => ({ rotateY: d > 0 ? -70 : 70, opacity: 0, transformOrigin: d > 0 ? '0% 50%' : '100% 50%', transition: { duration: 0.2, ease: 'easeIn' } }),
            }}
            initial="in"
            animate="show"
            exit="out"
          >
            {tab === 'plays' && <PlaysPage plays={plays} open={open} setOpen={setOpen} />}
            {tab === 'people' && <PeoplePage plays={plays} players={players} />}
            {tab === 'games' && <GamesPage plays={plays} games={games} />}
          </motion.div>
        </AnimatePresence>
      </div>
      <button type="button" className="quill" onClick={() => setWriting(true)}>
        <img src={quill} alt="" />
        <em>Записать партию</em>
      </button>
      {writing && <WriteForm games={games} onClose={() => setWriting(false)} onSaved={(p) => { play('CLOSE', 0.5); setWriting(false); setTab('plays'); setOpen(p.id) }} />}
    </ToolShell>
  )
}

function Seats({ seats }: { seats: PlaySeat[] }) {
  return (
    <span className="seats">
      {seats.map((s, i) => (
        <span key={i} className={s.win ? 'win' : undefined}>
          <Meeple color={s.color} size={14} />
          {s.name}
          {s.score !== undefined && <small> {s.score}</small>}
          {s.win && <img src={laurel} alt="победа" />}
        </span>
      ))}
    </span>
  )
}

function PlaysPage({ plays, open, setOpen }: { plays: VisiblePlay[]; open?: string; setOpen: (id?: string) => void }) {
  if (!plays.length) return <p className="empty">Журнал пуст. Сыграй партию с блокнотом счёта или запиши её пером внизу.</p>
  return (
    <ul className="jlist">
      {plays.map((p) => (
        <li key={p.id} className={open === p.id ? 'open' : undefined} onClick={() => setOpen(open === p.id ? undefined : p.id)}>
          <div className="jl1"><span className="d">{dayLabel(p.at)}</span><b>{p.gameTitle}</b>{p.minutes ? <span className="m">{p.minutes} мин</span> : null}</div>
          {p.ownerName && <small>{p.ownerName}</small>}
          <Seats seats={p.seats} />
          {open === p.id && (
            <div className="jmore" onClick={(e) => e.stopPropagation()}>
              {p.note && <p>{p.note}</p>}
              {!p.ownerName && <button type="button" className="btn ghost" onClick={() => void removePlay(db, p.id)}>Вычеркнуть партию</button>}
            </div>
          )}
        </li>
      ))}
    </ul>
  )
}

function PeoplePage({ plays, players }: { plays: Play[]; players: Player[] }) {
  const stats = useMemo(() => personStats(plays, players), [plays, players])
  const [edit, setEdit] = useState<string | null>(null)
  const [adding, setAdding] = useState(false)
  const byName = new Map(stats.map((s) => [s.name.toLowerCase(), s]))
  return (
    <>
      <ul className="jlist people">
        {players.map((p) => {
          const s = byName.get(p.name.toLowerCase())
          return (
            <li key={p.id} onClick={() => setEdit(edit === p.id ? null : p.id)}>
              <div className="jl1">
                <Meeple color={p.color} size={20} />
                <b>{p.name}</b>
                <span className="m">{s ? `${s.wins} ${s.wins === 1 ? 'победа' : s.wins > 1 && s.wins < 5 ? 'победы' : 'побед'} из ${s.plays}` : 'ещё не играл'}</span>
              </div>
              {edit === p.id && (
                <div className="jmore" onClick={(e) => e.stopPropagation()}>
                  <input defaultValue={p.name} maxLength={40} onBlur={(e) => e.target.value.trim() && void updatePlayer(db, p.id, { name: e.target.value.trim() })} />
                  <div className="colors">
                    {MEEPLE_COLORS.map((c) => (
                      <button key={c} type="button" aria-label="Цвет" className={c === p.color ? 'on' : undefined} style={{ background: c }} onClick={() => void updatePlayer(db, p.id, { color: c })} />
                    ))}
                  </div>
                  <button type="button" className="btn ghost" onClick={() => void removePlayer(db, p.id)}>Убрать из списка</button>
                </div>
              )}
            </li>
          )
        })}
        {stats.filter((s) => !players.some((p) => p.name.toLowerCase() === s.name.toLowerCase())).map((s) => (
          <li key={s.name}><div className="jl1"><Meeple color={s.color} size={20} /><b>{s.name}</b><span className="m">гость · {s.wins} из {s.plays}</span></div></li>
        ))}
      </ul>
      {!players.length && !stats.length && <p className="empty">Игроки появятся, когда добавишь их в блокнот счёта или в запись партии.</p>}
      <button type="button" className="btn" onClick={() => setAdding(true)}>Добавить игрока</button>
      {adding && <PlayerPicker chosen={players.map((p) => p.id)} onToggle={() => {}} onClose={() => setAdding(false)} />}
    </>
  )
}

function GamesPage({ plays, games }: { plays: Play[]; games: Game[] }) {
  const stats = useMemo(() => gameStats(plays), [plays])
  const dusty = useMemo(() => {
    const ids = dustyIds(games, plays)
    return games.filter((g) => ids.has(g.id))
  }, [games, plays])
  return (
    <>
      {stats.length ? (
        <ul className="jlist">
          {stats.map((g) => (
            <li key={g.key}><div className="jl1"><b>{g.title}</b><span className="m">{g.plays} × · {dayLabel(g.last)}</span></div></li>
          ))}
        </ul>
      ) : <p className="empty">Здесь будет, во что играете чаще всего.</p>}
      {dusty.length > 0 && (
        <>
          <h4>Давно не доставали</h4>
          <p className="dust">{dusty.slice(0, 40).map((g) => g.title).join(' · ')}</p>
        </>
      )}
    </>
  )
}

function WriteForm({ games, onClose, onSaved }: { games: Game[]; onClose: () => void; onSaved: (p: Play) => void }) {
  const [game, setGame] = useState<{ id?: string; title: string }>()
  const [date, setDate] = useState(() => new Date().toISOString().slice(0, 10))
  const [seats, setSeats] = useState<PlaySeat[]>([])
  const [minutes, setMinutes] = useState('')
  const [note, setNote] = useState('')
  const [pick, setPick] = useState<'game' | 'players' | null>(null)
  const save = async () => {
    if (!game) return setPick('game')
    const today = new Date().toISOString().slice(0, 10)
    const at = date === today ? Date.now() : new Date(`${date}T20:00`).getTime()
    const p = await addPlay(db, { gameId: game.id, gameTitle: game.title, at, minutes: Number(minutes) || undefined, seats, note: note.trim() || undefined })
    onSaved(p)
  }
  return (
    <div className="tsheet" onClick={onClose}>
      <div className="paper tall" onClick={(e) => e.stopPropagation()}>
        <h3>Новая партия</h3>
        <button type="button" className="field" onClick={() => setPick('game')}>{game?.title ?? 'Во что играли?'}</button>
        <label className="frow">Когда <input type="date" value={date} onChange={(e) => setDate(e.target.value)} /></label>
        <button type="button" className="field" onClick={() => setPick('players')}>{seats.length ? 'Кто играл — изменить' : 'Кто играл?'}</button>
        {seats.length > 0 && (
          <div className="chips">
            {seats.map((s, i) => (
              <button key={i} type="button" className={`chip${s.win ? ' on' : ''}`} onClick={() => setSeats((ss) => ss.map((x, j) => (j === i ? { ...x, win: !x.win || undefined } : x)))}>
                <Meeple color={s.color} size={16} />{s.name}{s.win && <img src={laurel} alt="" />}
              </button>
            ))}
            <p className="muted">Тап по игроку — отметить победителя</p>
          </div>
        )}
        <label className="frow">Минут <input inputMode="numeric" value={minutes} onChange={(e) => setMinutes(e.target.value.replace(/\D/g, '').slice(0, 3))} placeholder="—" /></label>
        <textarea value={note} onChange={(e) => setNote(e.target.value)} placeholder="Заметка (необязательно)" maxLength={500} />
        <div className="kpb">
          <button type="button" className="btn ghost" onClick={onClose}>Отмена</button>
          <button type="button" className="btn" onClick={() => void save()}>Записать</button>
        </div>
        {pick === 'game' && <GamePicker games={games} onPick={(g) => { setGame(g); setPick(null) }} onClose={() => setPick(null)} />}
        {pick === 'players' && (
          <PlayerPicker
            chosen={seats.map((s) => s.pid ?? '')}
            onToggle={(p) => setSeats((ss) => (ss.some((s) => s.pid === p.id) ? ss.filter((s) => s.pid !== p.id) : [...ss, { pid: p.id, name: p.name, color: p.color }]))}
            onClose={() => setPick(null)}
          />
        )}
      </div>
    </div>
  )
}

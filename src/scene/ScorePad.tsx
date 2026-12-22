import { AnimatePresence } from 'motion/react'
import { play as playSound } from '../sound'
import { useEffect, useState } from 'react'
import { db } from '../data/db'
import { addPlay, winnersByScore, type Play } from '../data/plays'
import type { Game } from '../data/types'
import { GamePicker, Meeple, PlayerPicker, ToolShell } from './ToolShell'
import laurel from '../assets/scene/laurel.webp'

interface Seat { pid?: string; name: string; color: string }
interface Pad { game?: { id?: string; title: string }; seats: Seat[]; rounds: (number | null)[][]; low: boolean; startedAt: number }

const KEY = 'nastolki:pad'
const minutesSince = (t: number) => Math.min(600, Math.max(1, Math.round((Date.now() - t) / 60000)))
const stamp = () => Date.now()
const fresh = (game?: Pad['game']): Pad => ({ game, seats: [], rounds: [[]], low: false, startedAt: Date.now() })
function load(): Pad {
  try {
    const p = JSON.parse(localStorage.getItem(KEY) ?? '') as Pad
    if (Array.isArray(p.seats) && Array.isArray(p.rounds)) return p
  } catch { /* нет сохранённого */ }
  return fresh()
}

const total = (pad: Pad, i: number) => {
  const xs = pad.rounds.map((r) => r[i]).filter((x): x is number => typeof x === 'number')
  return xs.length ? xs.reduce((a, b) => a + b, 0) : undefined
}

/**
 * Блокнот счёта: планшет с листом, столбцы — игроки (мипл своего цвета), строки — раунды.
 * Лист живёт на телефоне, пока не нажали «Конец партии»: тогда партия уходит в журнал.
 */
export function ScorePad({ games, preset, onClose, onSaved }: { games: Game[]; preset?: { id?: string; title: string }; onClose: () => void; onSaved: (p: Play) => void }) {
  const [pad, setPad] = useState<Pad>(() => {
    const p = load()
    // игра пришла с коробки: если на листе другая и он пуст — берём её
    if (preset && p.game?.title !== preset.title) return p.seats.length ? p : fresh(preset)
    return p
  })
  const [picker, setPicker] = useState<'players' | 'game' | null>(null)
  const [cell, setCell] = useState<{ r: number; c: number } | null>(null)
  const [buf, setBuf] = useState('')
  const [warn, setWarn] = useState('')
  useEffect(() => localStorage.setItem(KEY, JSON.stringify(pad)), [pad])

  const n = pad.seats.length
  const totals = pad.seats.map((_, i) => total(pad, i))
  const wins = winnersByScore(totals, pad.low)

  const toggleSeat = (p: { id: string; name: string; color: string }) =>
    setPad((cur) => {
      const at = cur.seats.findIndex((s) => s.pid === p.id)
      if (at >= 0) return { ...cur, seats: cur.seats.filter((_, i) => i !== at), rounds: cur.rounds.map((r) => r.filter((_, i) => i !== at)) }
      return { ...cur, seats: [...cur.seats, { pid: p.id, name: p.name, color: p.color }], rounds: cur.rounds.map((r) => [...r, null]) }
    })

  const openCell = (r: number, c: number) => {
    const v = pad.rounds[r]?.[c]
    setBuf(v === null || v === undefined ? '' : String(v))
    setCell({ r, c })
  }
  const commit = (r: number, c: number, s: string) =>
    setPad((cur) => {
      const rounds = cur.rounds.map((row) => [...row])
      while (rounds.length <= r) rounds.push(new Array(cur.seats.length).fill(null))
      const v = s === '' || s === '-' ? null : Number(s)
      rounds[r][c] = Number.isFinite(v) ? v : null
      return { ...cur, rounds }
    })
  const press = (k: string) => {
    if (k === '⌫') setBuf((b) => b.slice(0, -1))
    else if (k === '±') setBuf((b) => (b.startsWith('-') ? b.slice(1) : `-${b}`))
    else setBuf((b) => (b.replace('-', '').length >= 5 ? b : b === '0' ? k : b + k))
  }
  const next = () => {
    if (!cell) return
    commit(cell.r, cell.c, buf)
    const c = cell.c + 1 < n ? cell.c + 1 : 0
    const r = cell.c + 1 < n ? cell.r : cell.r + 1
    setBuf(pad.rounds[r]?.[c] != null ? String(pad.rounds[r][c]) : '')
    setCell({ r, c })
  }
  const done = () => {
    if (cell) commit(cell.r, cell.c, buf)
    setCell(null)
  }

  const finish = async () => {
    if (!pad.game) return setPicker('game')
    if (!n) return setWarn('Добавь игроков')
    const play = await addPlay(db, {
      gameId: pad.game.id,
      gameTitle: pad.game.title,
      at: stamp(),
      minutes: minutesSince(pad.startedAt),
      seats: pad.seats.map((s, i) => ({ ...s, score: totals[i], win: wins.has(i) || undefined })),
    })
    // лист чистим сразу: экран блокнота сейчас закроется, и эффект сохранения может не успеть
    localStorage.removeItem(KEY)
    setPad(fresh())
    playSound('CLOSE', 0.5)
    onSaved(play)
  }

  const rows = pad.rounds.length

  return (
    <ToolShell title="Счёт" onClose={onClose} className="t-score">
      <div className="padwrap">
        <div className="pad">
          <div className="paper">
            <button type="button" className="pgame" onClick={() => setPicker('game')}>
              {pad.game?.title ?? 'Во что играем?'}
            </button>
            {!n && (
              <button type="button" className="who" onClick={() => setPicker('players')}>
                <span>+</span>Кто играет?
              </button>
            )}
            {n > 0 && <div className="grid" style={{ gridTemplateColumns: `30px repeat(${n}, minmax(56px, 1fr)) 40px` }}>
              <span className="h" />
              {pad.seats.map((s, i) => (
                <span key={s.pid ?? i} className="h seat">
                  <Meeple color={s.color} size={20} />
                  <b>{s.name}</b>
                </span>
              ))}
              <button type="button" className="h plus" aria-label="Игроки" onClick={() => setPicker('players')}>+</button>
              {Array.from({ length: rows }, (_, r) => (
                <Row key={r} r={r} n={n} vals={pad.rounds[r] ?? []} cell={cell} buf={buf} onCell={openCell} />
              ))}
              <button type="button" className="rnd add" onClick={() => setPad((p) => ({ ...p, rounds: [...p.rounds, new Array(p.seats.length).fill(null)] }))}>+</button>
              {pad.seats.map((_, i) => <span key={i} />)}
              <span />
              <span className="tl">Σ</span>
              {pad.seats.map((_, i) => (
                <span key={i} className={`tl v${wins.has(i) ? ' win' : ''}`}>
                  {wins.has(i) && <img src={laurel} alt="лидер" />}
                  {totals[i] ?? '—'}
                </span>
              ))}
              <span />
            </div>}
            <button type="button" className="low" onClick={() => setPad((p) => ({ ...p, low: !p.low }))}>
              {pad.low ? 'побеждает меньший счёт' : 'побеждает больший счёт'}
            </button>
          </div>
        </div>
      </div>
      <div className="tbar">
        <button type="button" className="rb" data-quiet onClick={() => { playSound('PAGE', 0.4); setPad(fresh()); setWarn('') }}>
          <span className="i">↺</span>
          <em>Новый лист</em>
        </button>
        <button type="button" className="red" onClick={() => void finish()}>Конец партии</button>
      </div>
      {warn && <div className="ttoast" onAnimationEnd={() => setWarn('')}>{warn}</div>}
      {cell && (
        <div className="keypad" onClick={done}>
          <div className="kp" onClick={(e) => e.stopPropagation()}>
            <div className="kpv">
              <span>{pad.seats[cell.c]?.name} · раунд {cell.r + 1}</span>
              <b>{buf || '0'}</b>
            </div>
            <div className="keys">
              {['1', '2', '3', '4', '5', '6', '7', '8', '9', '±', '0', '⌫'].map((k) => (
                <button key={k} type="button" onClick={() => press(k)}>{k}</button>
              ))}
            </div>
            <div className="kpb">
              <button type="button" className="btn ghost" onClick={done}>Готово</button>
              <button type="button" className="btn" onClick={next}>Дальше →</button>
            </div>
          </div>
        </div>
      )}
      <AnimatePresence>
      {picker === 'players' && <PlayerPicker key="players" chosen={pad.seats.map((s) => s.pid ?? '')} onToggle={toggleSeat} onClose={() => setPicker(null)} />}
      {picker === 'game' && <GamePicker key="game" games={games} onPick={(g) => { setPad((p) => ({ ...p, game: g })); setPicker(null) }} onClose={() => setPicker(null)} />}
      </AnimatePresence>
    </ToolShell>
  )
}

function Row({ r, n, vals, cell, buf, onCell }: { r: number; n: number; vals: (number | null)[]; cell: { r: number; c: number } | null; buf: string; onCell: (r: number, c: number) => void }) {
  return (
    <>
      <span className="rnd">{r + 1}</span>
      {Array.from({ length: n }, (_, c) => {
        const on = cell?.r === r && cell.c === c
        const v = on ? buf : vals[c]
        return (
          <button key={c} type="button" className={`cell${on ? ' on' : ''}`} onClick={() => onCell(r, c)}>
            {v === null || v === undefined || v === '' ? '' : v}
          </button>
        )
      })}
      <span />
    </>
  )
}

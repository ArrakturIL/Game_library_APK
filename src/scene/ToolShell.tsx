import { useState, type ReactNode } from 'react'
import { motion } from 'motion/react'
import { createPortal } from 'react-dom'
import { useLiveQuery } from 'dexie-react-hooks'
import { db } from '../data/db'
import { addPlayer, listPlayers, type Player } from '../data/plays'
import type { Game } from '../data/types'
import { useGrow } from './toolGrow'

/** Экран инструмента игрового стола: сукно на весь экран, латунная табличка сверху, крестик. */
export function ToolShell({ title, onClose, children, className }: { title: string; onClose: () => void; children: ReactNode; className?: string }) {
  const grow = useGrow()
  return createPortal(
    <motion.div {...grow} className={`tool ${className ?? ''}`} role="dialog" aria-label={title}>
      <div className="tlamp" />
      <div className="ttop">
        <div className="plate">{title}</div>
        <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      </div>
      {children}
    </motion.div>,
    document.body,
  )
}

/** Мипл цвета игрока (неокрашенный мипл, перекрашенный кодом). */
export function Meeple({ color, size = 22 }: { color: string; size?: number }) {
  return (
    <span className="mini-mp" style={{ width: size, height: size * 1.1, ['--c' as string]: color }}>
      <i />
    </span>
  )
}

/** Выбор игроков: свои из списка (тап — взять/убрать) и новое имя. */
export function PlayerPicker({ chosen, onToggle, onClose }: { chosen: string[]; onToggle: (p: Player) => void; onClose: () => void }) {
  const players = useLiveQuery(() => listPlayers(db), []) ?? []
  const [name, setName] = useState('')
  const add = async () => {
    if (!name.trim()) return
    const p = await addPlayer(db, name)
    setName('')
    if (!chosen.includes(p.id)) onToggle(p)
  }
  return (
    <div className="tsheet" onClick={onClose}>
      <div className="paper" onClick={(e) => e.stopPropagation()}>
        <h3>Кто играет</h3>
        <div className="chips">
          {players.map((p) => (
            <button key={p.id} type="button" className={`chip${chosen.includes(p.id) ? ' on' : ''}`} onClick={() => onToggle(p)}>
              <Meeple color={p.color} size={18} />
              {p.name}
            </button>
          ))}
          {!players.length && <p className="muted">Пока никого. Впиши имя — игрок запомнится со своим цветом.</p>}
        </div>
        <form className="addrow" onSubmit={(e) => { e.preventDefault(); void add() }}>
          <input value={name} onChange={(e) => setName(e.target.value)} placeholder="Новый игрок" maxLength={40} />
          <button type="submit" className="btn">Добавить</button>
        </form>
        <button type="button" className="btn ghost" onClick={onClose}>Готово</button>
      </div>
    </div>
  )
}

/** Выбор игры с полки, с поиском; можно вписать игру, которой нет на полке. */
export function GamePicker({ games, onPick, onClose }: { games: Game[]; onPick: (g: { id?: string; title: string }) => void; onClose: () => void }) {
  const [q, setQ] = useState('')
  const norm = q.trim().toLowerCase()
  const list = norm ? games.filter((g) => g.title.toLowerCase().includes(norm)) : games
  return (
    <div className="tsheet" onClick={onClose}>
      <div className="paper tall" onClick={(e) => e.stopPropagation()}>
        <h3>Во что играем</h3>
        <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Название игры…" autoFocus />
        <div className="glist">
          {list.slice(0, 200).map((g) => (
            <button key={g.id} type="button" onClick={() => onPick({ id: g.id, title: g.title })}>{g.title}</button>
          ))}
          {norm && !list.some((g) => g.title.toLowerCase() === norm) && (
            <button type="button" className="other" onClick={() => onPick({ title: q.trim() })}>«{q.trim()}» — нет на полке, записать так</button>
          )}
          {!list.length && !norm && <p className="muted">На полках пока пусто — впиши название.</p>}
        </div>
        <button type="button" className="btn ghost" onClick={onClose}>Отмена</button>
      </div>
    </div>
  )
}

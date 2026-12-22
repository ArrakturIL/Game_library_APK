import { useState, type ReactNode } from 'react'
import { motion, type MotionValue } from 'motion/react'
import { createPortal } from 'react-dom'
import { useLiveQuery } from 'dexie-react-hooks'
import { db } from '../data/db'
import { addPlayer, listPlayers, type Player } from '../data/plays'
import type { Game } from '../data/types'
import { PaperSheet } from './Laid'
import { useGrow } from './passage'

/** Сукно на весь экран, латунная табличка сверху, крестик. [felt] и [words] — как проступают сукно и табличка. */
export function ToolFrame({ title, onClose, children, className, felt, words, leaving, style }: { title: string; onClose: () => void; children: ReactNode; className?: string; felt?: MotionValue<number>; words?: MotionValue<number>; leaving?: boolean; style?: ReturnType<typeof useGrow>['style'] }) {
  return createPortal(
    <motion.div style={style ?? { pointerEvents: leaving ? 'none' : undefined }} className={`tool ${className ?? ''}`} role="dialog" aria-label={title}>
      <motion.div className="tfelt" style={{ opacity: felt }} />
      <motion.div className="ttop" style={{ opacity: words }}>
        <div className="plate">{title}</div>
        <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      </motion.div>
      {children}
    </motion.div>,
    document.body,
  )
}

/** Экран инструмента игрового стола: вырастает из своего гнезда в кейсе. */
export function ToolShell(p: { title: string; onClose: () => void; children: ReactNode; className?: string }) {
  return <ToolFrame {...p} {...useGrow()} />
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
    <PaperSheet onClose={onClose}>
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
    </PaperSheet>
  )
}

/** Выбор игры с полки, с поиском; можно вписать игру, которой нет на полке. */
export function GamePicker({ games, onPick, onClose }: { games: Game[]; onPick: (g: { id?: string; title: string }) => void; onClose: () => void }) {
  const [q, setQ] = useState('')
  const norm = q.trim().toLowerCase()
  const list = norm ? games.filter((g) => g.title.toLowerCase().includes(norm)) : games
  return (
    <PaperSheet onClose={onClose} tall>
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
    </PaperSheet>
  )
}

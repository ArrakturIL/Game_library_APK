import { useEffect, useMemo, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { useLiveQuery } from 'dexie-react-hooks'
import { db } from '../data/db'
import { dayLabel, listPlayers, listPlays, summary } from '../data/plays'
import type { Game } from '../data/types'
import { FirstPlayer } from './FirstPlayer'
import { ScorePad } from './ScorePad'
import { Journal } from './Journal'
import { Hourglass } from './Hourglass'
import { DiceTool } from './DiceTool'
import caseImg from '../assets/scene/case.webp'

export type Tool = 'first' | 'score' | 'journal' | 'dice' | 'glass'

/**
 * Игровой стол — второй экран, рядом с библиотекой (свайп вбок). Раскрытый кейс-органайзер,
 * в ячейках инструменты: кто первый, счёт, журнал, кубики, песочные часы.
 */
export function PlayRoom({ open, onClose, games, start }: { open: boolean; onClose: () => void; games: Game[]; start?: { tool: Tool; game?: { id?: string; title: string } } }) {
  const [tool, setTool] = useState<Tool | null>(null)
  const [preset, setPreset] = useState<{ id?: string; title: string }>()
  const [focus, setFocus] = useState<string>()
  const swipe = useRef<{ x: number; y: number; t: number } | null>(null)
  const plays = useLiveQuery(() => listPlays(db), [])
  const players = useLiveQuery(() => listPlayers(db), [])
  const sum = useMemo(() => summary(plays ?? [], players ?? []), [plays, players])

  // «Назад»: сначала закрывает инструмент, потом уводит к полкам. Каждый слой кладёт свою запись в историю.
  const closeRef = useRef(onClose)
  const startRef = useRef(start)
  useEffect(() => {
    closeRef.current = onClose
    startRef.current = start
  })
  useEffect(() => {
    if (!open) return
    history.pushState({ play: 1 }, '')
    const start = startRef.current
    if (start) {
      history.pushState({ play: 1, tool: 1 }, '')
      setPreset(start.game)
      setTool(start.tool)
    }
    const onPop = () => {
      if (history.state?.tool) return
      if (history.state?.play) setTool(null)
      else {
        setTool(null)
        closeRef.current()
      }
    }
    window.addEventListener('popstate', onPop)
    return () => window.removeEventListener('popstate', onPop)
  }, [open])

  const openTool = (t: Tool) => {
    history.pushState({ play: 1, tool: 1 }, '')
    setPreset(undefined)
    setFocus(undefined)
    setTool(t)
  }
  const back = () => history.back()

  // Предметы нарисованы в самом кейсе (картинка владельца); здесь — места для тапа поверх них, в процентах картинки.
  const items: { label: string; cls: string; tool: Tool }[] = [
    { label: 'Кто первый', cls: 'it-first', tool: 'first' },
    { label: 'Счёт', cls: 'it-score', tool: 'score' },
    { label: 'Журнал', cls: 'it-ledger', tool: 'journal' },
    { label: 'Кубики', cls: 'it-dice', tool: 'dice' },
    { label: 'Часы', cls: 'it-glass', tool: 'glass' },
  ]

  return createPortal(
    <>
      <div
        id="play"
        className={open ? 'on' : ''}
        aria-hidden={!open}
        onPointerDown={(e) => (swipe.current = { x: e.clientX, y: e.clientY, t: Date.now() })}
        onPointerUp={(e) => {
          const s = swipe.current
          swipe.current = null
          if (s && e.clientX - s.x > 70 && Math.abs(e.clientY - s.y) < 60 && Date.now() - s.t < 700) back()
        }}
      >
        <div className="plate">Инструментарий</div>
        <div className="sum">
          {sum.last ? (
            <>
              <span>Последняя: <b>{sum.last.gameTitle}</b>, {dayLabel(sum.last.at)}</span>
              <span>За месяц партий: <b>{sum.month}</b>{sum.champion && <> · чаще всех побеждает <b>{sum.champion.name}</b></>}</span>
            </>
          ) : (
            <span>Журнал пока пуст — запиши первую партию</span>
          )}
        </div>
        <div className="case">
          <div className="case-in">
            <img src={caseImg} alt="" draggable={false} />
            {items.map((it) => (
              <button key={it.cls} type="button" className={`it ${it.cls}`} onClick={() => openTool(it.tool)} aria-label={it.label}>
                <em>{it.label}</em>
              </button>
            ))}
          </div>
        </div>
        <button type="button" className="back" onClick={back}>
          <span className="i">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="#F6D58E" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M15 5l-7 7 7 7" /></svg>
          </span>
          <em>К полкам</em>
        </button>
      </div>
      {open && tool === 'first' && <FirstPlayer onClose={back} />}
      {open && tool === 'score' && (
        <ScorePad
          games={games}
          preset={preset}
          onClose={back}
          onSaved={(p) => {
            // из блокнота — сразу в журнал, на эту партию
            setFocus(p.id)
            setTool('journal')
          }}
        />
      )}
      {open && tool === 'journal' && <Journal games={games} focus={focus} onClose={back} />}
      {open && tool === 'dice' && <DiceTool onClose={back} />}
      {open && tool === 'glass' && <Hourglass onClose={back} />}
    </>,
    document.body,
  )
}

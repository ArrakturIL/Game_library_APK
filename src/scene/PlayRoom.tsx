import { useEffect, useMemo, useRef, useState } from 'react'
import { AnimatePresence, motion, useTransform } from 'motion/react'
import { horizontalDrag, playX, slideTo } from './playDrag'
import { createPortal } from 'react-dom'
import { useLiveQuery } from 'dexie-react-hooks'
import { db } from '../data/db'
import { dayLabel, listPlayers, listPlays, summary } from '../data/plays'
import type { Game, Library } from '../data/types'
import { FirstPlayer } from './FirstPlayer'
import { ToolOrigin } from './toolGrow'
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
export function PlayRoom({ open, onClose, games, circle, start }: { open: boolean; onClose: () => void; games: Game[]; circle?: Library; start?: { tool: Tool; game?: { id?: string; title: string } } }) {
  const [tool, setTool] = useState<Tool | null>(null)
  const [preset, setPreset] = useState<{ id?: string; title: string }>()
  const [focus, setFocus] = useState<string>()
  const [origin, setOrigin] = useState<{ x: number; y: number } | null>(null)
  const x = useTransform(playX, (v) => `${v * 100}%`)
  const drag = useMemo(
    () =>
      horizontalDrag({
        dir: 1,
        onMove: (dx) => playX.set(Math.min(1, Math.max(0, dx / window.innerWidth))),
        onEnd: (dx, v) => {
          if (dx > window.innerWidth * 0.25 || v > 0.45) history.back()
          else void slideTo(0, (v * 1000) / window.innerWidth)
        },
      }),
    [],
  )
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
    void slideTo(0)
    history.pushState({ play: 1 }, '')
    const start = startRef.current
    if (start) {
      history.pushState({ play: 1, tool: 1 }, '')
      setPreset(start.game)
      setOrigin(null)
      setTool(start.tool)
    }
    const onPop = () => {
      if (history.state?.tool) return
      if (history.state?.play) setTool(null)
      else {
        setTool(null)
        void slideTo(1).then(() => closeRef.current())
      }
    }
    window.addEventListener('popstate', onPop)
    return () => window.removeEventListener('popstate', onPop)
  }, [open])

  const openTool = (t: Tool, el?: HTMLElement) => {
    const r = el?.getBoundingClientRect()
    setOrigin(r ? { x: r.left + r.width / 2, y: r.top + r.height / 2 } : null)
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
      <motion.div
        id="play"
        style={{ x }}
        aria-hidden={!open}
        onPointerDown={(e) => open && !tool && drag.down(e)}
        onPointerMove={(e) => drag.move(e)}
        onPointerUp={(e) => drag.up(e)}
        onPointerCancel={(e) => drag.up(e)}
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
              <button key={it.cls} type="button" className={`it ${it.cls}`} onClick={(e) => openTool(it.tool, e.currentTarget)} aria-label={it.label}>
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
      </motion.div>
      <ToolOrigin.Provider value={origin}>
        <AnimatePresence>
          {open && tool === 'first' && <FirstPlayer key="first" onClose={back} />}
          {open && tool === 'score' && (
            <ScorePad
              key="score"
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
          {open && tool === 'journal' && <Journal key="journal" games={games} circle={circle} focus={focus} onClose={back} />}
          {open && tool === 'dice' && <DiceTool key="dice" onClose={back} />}
          {open && tool === 'glass' && <Hourglass key="glass" onClose={back} />}
        </AnimatePresence>
      </ToolOrigin.Provider>
    </>,
    document.body,
  )
}

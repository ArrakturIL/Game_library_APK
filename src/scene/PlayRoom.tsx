import { useEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { FirstPlayer } from './FirstPlayer'
import caseImg from '../assets/scene/case.webp'

type Tool = 'first'

/**
 * Игровой стол — второй экран, рядом с библиотекой (свайп вбок). Инструменты на сукне под лампой,
 * чтобы не засорять полки: кто первый, счёт, песочные часы, журнал партий.
 */
export function PlayRoom({ open, onClose }: { open: boolean; onClose: () => void }) {
  const [tool, setTool] = useState<Tool | null>(null)
  const [soon, setSoon] = useState<string | null>(null)
  const swipe = useRef<{ x: number; y: number; t: number } | null>(null)

  // «Назад»: сначала закрывает инструмент, потом уводит к полкам. Каждый слой кладёт свою запись в историю.
  useEffect(() => {
    if (!open) return
    history.pushState({ play: 1 }, '')
    const onPop = () => {
      if (history.state?.tool) return
      if (history.state?.play) setTool(null)
      else onClose()
    }
    window.addEventListener('popstate', onPop)
    return () => window.removeEventListener('popstate', onPop)
  }, [open, onClose])

  const openTool = (t: Tool) => {
    history.pushState({ play: 1, tool: 1 }, '')
    setTool(t)
  }
  const later = (name: string) => {
    setSoon(name)
    window.setTimeout(() => setSoon((s) => (s === name ? null : s)), 1600)
  }

  // Предметы нарисованы в самом кейсе (картинка владельца); здесь — места для тапа поверх них, в процентах картинки.
  const items: { label: string; cls: string; act: () => void }[] = [
    { label: 'Кто первый', cls: 'it-first', act: () => openTool('first') },
    { label: 'Счёт', cls: 'it-score', act: () => later('Блокнот счёта') },
    { label: 'Журнал', cls: 'it-ledger', act: () => later('Журнал партий') },
    { label: 'Кубики', cls: 'it-dice', act: () => later('Кубики') },
    { label: 'Часы', cls: 'it-glass', act: () => later('Песочные часы') },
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
          if (s && e.clientX - s.x > 70 && Math.abs(e.clientY - s.y) < 60 && Date.now() - s.t < 700) history.back()
        }}
      >
        <div className="plate">Игровой стол</div>
        <div className="case">
          <div className="case-in">
          <img src={caseImg} alt="" draggable={false} />
          {items.map((it) => (
            <button key={it.cls} type="button" className={`it ${it.cls}`} onClick={it.act} aria-label={it.label}>
              <em>{it.label}</em>
            </button>
          ))}
          </div>
          {soon && <div className="soon">{soon} — скоро</div>}
        </div>
        <button type="button" className="back" onClick={() => history.back()}>
          <span className="i">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="#F6D58E" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M15 5l-7 7 7 7" /></svg>
          </span>
          <em>К полкам</em>
        </button>
      </div>
      {open && tool === 'first' && <FirstPlayer onClose={() => history.back()} />}
    </>,
    document.body,
  )
}

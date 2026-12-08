import { useEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { FirstPlayer } from './FirstPlayer'
import token from '../assets/scene/first_token.webp'
import scorepad from '../assets/scene/scorepad.webp'
import hourglass from '../assets/scene/hourglass_empty.webp'
import ledger from '../assets/scene/ledger.webp'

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

  const items: { img: string; label: string; cls: string; act: () => void }[] = [
    { img: token, label: 'Кто первый', cls: 'it-first', act: () => openTool('first') },
    { img: scorepad, label: 'Счёт', cls: 'it-score', act: () => later('Блокнот счёта') },
    { img: hourglass, label: 'Часы', cls: 'it-glass', act: () => later('Песочные часы') },
    { img: ledger, label: 'Журнал', cls: 'it-ledger', act: () => later('Журнал партий') },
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
        <div className="rim">
          <div className="felt">
            <div className="lamp" />
            {items.map((it) => (
              <button key={it.cls} type="button" className={`it ${it.cls}`} onClick={it.act}>
                <img src={it.img} alt="" draggable={false} />
                <em>{it.label}</em>
              </button>
            ))}
            {soon && <div className="soon">{soon} — скоро</div>}
          </div>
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

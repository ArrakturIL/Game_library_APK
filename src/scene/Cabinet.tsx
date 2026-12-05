import { useEffect, useMemo, useRef, useState } from 'react'
import type { Game } from '../data/types'
import { boxColors, layoutCubbies, rowsOf } from './layout'

interface Props {
  games: Game[]
  /** id игр, которые подходят под поиск; undefined = поиска нет */
  matches?: Set<string>
  hiddenId?: string
  onOpen: (game: Game, el: HTMLElement) => void
}

export function Cabinet({ games, matches, hiddenId, onOpen }: Props) {
  const rows = useMemo(() => rowsOf(layoutCubbies(games)), [games])
  const win = useRef<HTMLDivElement>(null)
  const [rail, setRail] = useState(0)

  // Поиск: шкаф сам доезжает до первой подходящей игры.
  useEffect(() => {
    if (!matches || !matches.size || !win.current) return
    const first = games.find((g) => matches.has(g.id))
    const el = first && win.current.querySelector<HTMLElement>(`[data-id="${first.id}"]`)
    const row = el?.closest<HTMLElement>('.row')
    if (row) win.current.scrollTo({ top: row.offsetTop, behavior: 'smooth' })
  }, [matches, games])

  const onScroll = () => {
    const w = win.current
    if (!w) return
    setRail(w.scrollTop / Math.max(1, w.scrollHeight - w.clientHeight))
  }

  return (
    <section id="cab" aria-label="Шкаф с играми">
      <div id="win" ref={win} onScroll={onScroll}>
        {rows.map((row, ri) => (
          <div className="row" key={ri}>
            {row.map((cubby, ci) => (
              <div className={`cub ${ci === 0 ? 'l' : 'r'}`} key={ci}>
                <div className={cubby.kind}>
                  {cubby.boxes.map(({ game, w, h }) => {
                    const [c, t] = boxColors(game)
                    const dim = matches !== undefined && !matches.has(game.id)
                    const hit = matches !== undefined && matches.has(game.id)
                    return (
                      <button
                        key={game.id}
                        type="button"
                        data-id={game.id}
                        className={`box${dim ? ' dim' : ''}${hit ? ' hit' : ''}`}
                        style={{ width: w, height: h, ['--c' as string]: c, ['--t' as string]: t, visibility: game.id === hiddenId ? 'hidden' : undefined }}
                        onClick={(e) => onOpen(game, e.currentTarget)}
                      >
                        {game.title}
                      </button>
                    )
                  })}
                </div>
              </div>
            ))}
          </div>
        ))}
      </div>
      <div id="shade" />
      {games.length > 0 && <div id="rail" style={{ top: 52 + rail * 268 }} />}
      {games.length === 0 && (
        <div id="empty">
          <p>Полки пока пусты.</p>
          <p>Нажми «Добавить», чтобы поставить первую игру.</p>
        </div>
      )}
    </section>
  )
}

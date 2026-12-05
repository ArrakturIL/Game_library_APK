import { useEffect, useMemo, useRef, useState } from 'react'
import { type Game, normTitle } from '../data/types'
import { boxColors, layoutCubbies, rowsOf } from './layout'

interface Props {
  games: Game[]
  /** id подходящих игр (поиск и фильтры); undefined = всё подходит */
  matches?: Set<string>
  /** подсвечивать подходящие рамкой (при поиске) */
  highlight?: boolean
  /** доехать до этой игры и подсветить её (кубик) */
  focusId?: string
  hiddenId?: string
  /** сколько копий у игры с таким названием (общая библиотека); показываем «×2» на корешке */
  copies?: Map<string, number>
  onOpen: (game: Game, el: HTMLElement) => void
}

/** Кегль надписи на корешке: самое длинное слово должно влезть в высоту корешка целиком, без переноса посреди слова. */
function spineFont(title: string): number {
  const longest = Math.max(...title.split(/\s+/).map((w) => w.length))
  return Math.max(6, Math.min(9, 40 / (longest * 0.64)))
}

export function Cabinet({ games, matches, highlight, focusId, hiddenId, copies, onOpen }: Props) {
  const rows = useMemo(() => rowsOf(layoutCubbies(games)), [games])
  const win = useRef<HTMLDivElement>(null)
  const [rail, setRail] = useState(0)

  // Поиск и фильтры: шкаф сам доезжает до первой подходящей игры, кубик — до выпавшей.
  useEffect(() => {
    if (!win.current) return
    const target = focusId ?? (matches && games.find((g) => matches.has(g.id))?.id)
    if (!target) return
    const el = win.current.querySelector<HTMLElement>(`[data-id="${target}"]`)
    const row = el?.closest<HTMLElement>('.row')
    if (row) win.current.scrollTo({ top: row.offsetTop, behavior: 'smooth' })
  }, [matches, games, focusId])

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
                <div className="stand">
                  {cubby.boxes.map(({ game, w, h }) => {
                    const [c, t] = boxColors(game)
                    const dim = matches !== undefined && !matches.has(game.id)
                    const hit = game.id === focusId || (!!highlight && matches !== undefined && matches.has(game.id))
                    return (
                      <button
                        key={game.id}
                        type="button"
                        data-id={game.id}
                        className={`box${dim ? ' dim' : ''}${hit ? ' hit' : ''}`}
                        style={{ width: w, height: h, ['--c' as string]: c, ['--t' as string]: t, visibility: game.id === hiddenId ? 'hidden' : undefined }}
                        onClick={(e) => onOpen(game, e.currentTarget)}
                      >
                        <span className="sp" style={{ fontSize: spineFont(game.title) }}>{game.title}</span>
                        {(copies?.get(normTitle(game.title)) ?? 1) > 1 && <i className="dup">×{copies!.get(normTitle(game.title))}</i>}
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

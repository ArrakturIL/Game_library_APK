import { useMemo, useRef } from 'react'
import type { Game } from '../data/types'
import { plural } from '../plural'
import { byLetter } from '../data/catalog'
import { gameMeta } from '../data/format'

interface Props {
  /** все игры по алфавиту */
  games: Game[]
  /** подходящие под поиск/фильтры; undefined = фильтров нет */
  matches?: Set<string>
  favs: Set<string>
  onPick: (g: Game) => void
  onResetFilters: () => void
  onClose: () => void
}


/** Картотека: быстрый список игр по алфавиту, разложенный по карточкам с буквой на вкладке. */
export function CatalogSheet({ games, matches, favs, onPick, onResetFilters, onClose }: Props) {
  const shown = useMemo(() => (matches ? games.filter((g) => matches.has(g.id)) : games), [games, matches])
  const groups = useMemo(() => byLetter(shown), [shown])
  const scroll = useRef<HTMLDivElement>(null)

  const jump = (l: string) => {
    const el = scroll.current?.querySelector<HTMLElement>(`[data-letter="${l}"]`)
    const box = scroll.current
    if (el && box) box.scrollTo({ top: box.scrollTop + el.getBoundingClientRect().top - box.getBoundingClientRect().top - 6, behavior: 'smooth' })
  }

  return (
    <div className="sheet kt" role="dialog" aria-label="Картотека">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <h2>Картотека</h2>
      <div className="kt-sub">
        {matches ? (
          <>
            Подходит {shown.length} из {games.length} ·{' '}
            <button type="button" className="lnk" onClick={onResetFilters}>показать все</button>
          </>
        ) : (
          <>{games.length} {plural(games.length, ['игра', 'игры', 'игр'])} по алфавиту</>
        )}
      </div>
      <div className="kt-body">
        <div className="scroll" ref={scroll}>
          {groups.length === 0 && (
            // Пустой ящик: разделитель и одна чистая карточка — чтобы картотека и без игр выглядела ящиком, а не листом.
            <section className="kgroup kt-empty">
              <div className="kdiv">
                <span className="tab">А</span>
              </div>
              <div className="kc">
                <b>{games.length ? 'Под фильтры ничего не подходит' : 'Пока пусто'}</b>
              </div>
              <p>{games.length ? 'Сбрось фильтры, и карточки вернутся.' : 'Добавь игры — карточки встанут сюда по алфавиту.'}</p>
            </section>
          )}
          {/* Ящик картотеки: карточки стоят друг за другом, видна верхняя кромка каждой. Перед каждой буквой — разделитель с вкладкой. */}
          {groups.map(([l, list]) => (
            <section className="kgroup" key={l}>
              <div className="kdiv" data-letter={l}>
                <span className="tab">{l}</span>
              </div>
              {list.map((g) => (
                <button type="button" key={g.id} className="kc" onClick={() => onPick(g)}>
                  <b>
                    {favs.has(g.id) && <i className="hrt" aria-label="любимая">♥</i>}
                    {g.title}
                  </b>
                  <span>{gameMeta(g)}</span>
                </button>
              ))}
            </section>
          ))}
        </div>
        {groups.length > 6 && (
          <nav className="kt-az" aria-label="Буквы">
            {groups.map(([l]) => (
              <button type="button" key={l} onClick={() => jump(l)}>{l}</button>
            ))}
          </nav>
        )}
      </div>
    </div>
  )
}

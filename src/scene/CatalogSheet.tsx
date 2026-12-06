import { useLayoutEffect, useMemo, useRef } from 'react'
import type { Game } from '../data/types'
import { plural } from '../plural'
import { byLetter, LATIN } from '../data/catalog'
import { rangeText } from '../data/format'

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


/** Вариант раскладки для показа владельцу: ?kt=a | ?kt=b (временно, до выбора). */
const variant = new URLSearchParams(location.search).get('kt') === 'b' ? 'vb' : 'va'

/** Ужать шрифт названия, пока оно не влезет в отведённые строки (не меньше min px). */
function fitTitles(root: HTMLElement | null) {
  root?.querySelectorAll<HTMLElement>('.kc b').forEach((el) => {
    const t = el.querySelector<HTMLElement>('.kt-t')
    if (!t) return
    el.style.fontSize = ''
    let fs = parseFloat(getComputedStyle(el).fontSize)
    const over = () => t.scrollWidth > el.clientWidth + 1 || t.offsetHeight > el.clientHeight + 1
    while (over() && fs > 11.5) {
      fs -= 0.5
      el.style.fontSize = `${fs}px`
    }
  })
}

/** Значение в колонке: число с единицей или прочерк, если не знаем. */
const Val = ({ v, unit }: { v: string; unit: string }) => <i>{v ? <>{v}<small>{unit}</small></> : '—'}</i>

/** Картотека: быстрый список игр по алфавиту, разложенный по карточкам с буквой на вкладке. */
export function CatalogSheet({ games, matches, favs, onPick, onResetFilters, onClose }: Props) {
  const shown = useMemo(() => (matches ? games.filter((g) => matches.has(g.id)) : games), [games, matches])
  const groups = useMemo(() => byLetter(shown), [shown])
  const scroll = useRef<HTMLDivElement>(null)
  useLayoutEffect(() => {
    fitTitles(scroll.current)
    let alive = true
    void document.fonts?.ready.then(() => alive && fitTitles(scroll.current))
    return () => { alive = false }
  }, [groups])

  const jump = (l: string) => {
    const el = scroll.current?.querySelector<HTMLElement>(`[data-letter="${l}"]`)
    const box = scroll.current
    if (el && box) box.scrollTo({ top: box.scrollTop + el.getBoundingClientRect().top - box.getBoundingClientRect().top - 6, behavior: 'smooth' })
  }

  return (
    <div className={`sheet kt ${variant}`} role="dialog" aria-label="Картотека">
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
                <span className={l === LATIN ? 'tab lat' : 'tab'}>{l}</span>
              </div>
              {list.map((g) => (
                <button type="button" key={g.id} className="kc" onClick={() => onPick(g)}>
                  <b>
                    <span className="kt-t">
                      {favs.has(g.id) && <i className="hrt" aria-label="любимая">♥</i>}
                      {g.title}
                    </span>
                  </b>
                  <span className="km">
                    <Val v={rangeText(g.minPlayers, g.maxPlayers)} unit=" игр." />
                    <Val v={rangeText(g.minMinutes, g.maxMinutes)} unit=" мин" />
                    {variant === 'va' && <i>{g.minAge ? `${g.minAge}+` : '—'}</i>}
                  </span>
                </button>
              ))}
            </section>
          ))}
        </div>
        {groups.length > 6 && (
          <nav className="kt-az" aria-label="Буквы">
            {groups.map(([l]) => (
              <button type="button" key={l} className={l === LATIN ? 'lat' : undefined} onClick={() => jump(l)}>{l}</button>
            ))}
          </nav>
        )}
      </div>
    </div>
  )
}

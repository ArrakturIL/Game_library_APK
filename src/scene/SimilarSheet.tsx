import type { Game, NewGame } from '../data/types'

interface Props {
  game: Game
  draft: NewGame
  onYes: () => void
  onNo: () => void
  onClose: () => void
}

/** Скан нашёл игру, а на полке стоит похожая по названию — спрашиваем, не она ли это. */
export function SimilarSheet({ game, draft, onYes, onNo, onClose }: Props) {
  const rename = game.title !== draft.title
  return (
    <div className="sheet small" role="dialog" aria-label="Похожая игра на полке">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <h2>Это она?</h2>
      <p className="sum">
        По коду это <b>«{draft.title}»</b>{draft.year ? `, ${draft.year}` : ''}. На полке уже стоит <b>«{game.title}»</b>.
      </p>
      <div className="choices">
        <button type="button" className="choice" onClick={onYes}>
          <b>Да, это она</b>
          <span>
            Запомню код{rename ? `, исправлю название на «${draft.title}»` : ''} и добавлю то, чего не хватало{draft.coverUrl && !game.coverUrl ? ', с обложкой' : ''}
          </span>
        </button>
        <button type="button" className="choice" onClick={onNo}>
          <b>Нет, другая игра</b>
          <span>Поставлю на полку новую</span>
        </button>
      </div>
    </div>
  )
}

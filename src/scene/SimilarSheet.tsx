import { ArtChoice } from './ArtChoice'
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
        <ArtChoice
          icon="yes"
          title="Да, это она"
          hint={`Запомню код${rename ? `, исправлю название на «${draft.title}»` : ''} и добавлю то, чего не хватало${draft.coverUrl && !game.coverUrl ? ', с обложкой' : ''}`}
          onClick={onYes}
        />
        <ArtChoice icon="no" title="Нет, другая игра" hint="Поставлю на полку новую" onClick={onNo} />
      </div>
    </div>
  )
}

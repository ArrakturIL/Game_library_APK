import { useEffect } from 'react'
import { markNewsSeen, type NewsEntry } from '../data/whatsNew'

interface Props {
  news: NewsEntry[]
  onClose: () => void
}

/** «Что нового»: приколотая записка поверх шкафа, как заметка к игре. Показывается один раз после обновления. */
export function WhatsNew({ news, onClose }: Props) {
  // Показали — больше не показываем, даже если закрыли тапом мимо или «назад».
  useEffect(() => markNewsSeen(localStorage), [])
  return (
    <div id="news" role="dialog" aria-label="Что нового">
      <div className="paper">
        <h3>{news[0].title}</h3>
        <div className="txt">
          {news.map((n, i) => (
            <ul key={n.id} className={i ? 'older' : undefined}>
              {n.items.map((t) => (
                <li key={t}>{t}</li>
              ))}
            </ul>
          ))}
        </div>
        <button type="button" className="btn" onClick={onClose}>Понятно</button>
      </div>
    </div>
  )
}

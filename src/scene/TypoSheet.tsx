import type { TitleFixOffer } from '../data/titleCheck'
import { complexityLabel, complexityLevel } from '../data/types'

interface Props {
  offers: TitleFixOffer[]
  onFix: (o: TitleFixOffer) => void
  onSkip: (o: TitleFixOffer) => void
  onClose: () => void
}

const range = (a?: number, b?: number, unit = '') => (a && b && a !== b ? `${a}–${b}${unit}` : a ? `${a}${unit}` : b ? `до ${b}${unit}` : '')

/** Что ИИ предлагает дописать, одной строкой. */
function fillText(f: TitleFixOffer['fill']): string {
  if (!f) return ''
  const lvl = complexityLevel(f.complexity)
  return [
    range(f.minPlayers, f.maxPlayers, ' игр.'),
    range(f.minMinutes, f.maxMinutes, ' мин'),
    f.minAge && `${f.minAge}+`,
    lvl && complexityLabel[lvl].toLowerCase(),
    f.categories?.join(', '),
    f.year && `${f.year} г.`,
    f.coverUrl && 'обложка',
  ].filter(Boolean).join(' · ')
}

/** Подсказки ИИ: исправить опечатку в названии и заполнить пустые поля. Ничего не меняется без нажатия. */
export function TypoSheet({ offers, onFix, onSkip, onClose }: Props) {
  return (
    <div className="sheet" role="dialog" aria-label="Подсказки ИИ">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <h2>Подсказки</h2>
      <p className="sum">ИИ проверил игры: где-то похоже на опечатку, где-то можно заполнить пустые поля. То, что вписано вручную, не трогаю. Ничего не меняю без «применить».</p>
      <div className="scroll">
        {offers.length === 0 && <p className="sum">Всё разобрано.</p>}
        <ul className="preview typos">
          {offers.map((o) => (
            <li key={o.id}>
              <div className="fix">
                {o.to ? (
                  <>
                    <s>{o.from}</s>
                    <b>{o.to}</b>
                  </>
                ) : (
                  <b>{o.from}</b>
                )}
                {o.fill && <small>+ {fillText(o.fill)}</small>}
              </div>
              <div className="acts">
                <button type="button" className="btn" onClick={() => onFix(o)}>Применить</button>
                <button type="button" className="btn ghost" onClick={() => onSkip(o)}>Нет</button>
              </div>
            </li>
          ))}
        </ul>
      </div>
      {offers.length > 1 && (
        <button type="button" className="save" onClick={() => offers.forEach(onFix)}>Применить все</button>
      )}
    </div>
  )
}

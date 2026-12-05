import type { TitleFixOffer } from '../data/titleCheck'

interface Props {
  offers: TitleFixOffer[]
  onFix: (o: TitleFixOffer) => void
  onSkip: (o: TitleFixOffer) => void
  onClose: () => void
}

/** Предложения ИИ исправить опечатки в названиях. Ничего не меняется без нажатия. */
export function TypoSheet({ offers, onFix, onSkip, onClose }: Props) {
  return (
    <div className="sheet" role="dialog" aria-label="Опечатки в названиях">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <h2>Опечатки?</h2>
      <p className="sum">ИИ проверил названия и думает, что здесь опечатки. Ничего не меняю без твоего «исправить».</p>
      <div className="scroll">
        {offers.length === 0 && <p className="sum">Всё разобрано.</p>}
        <ul className="preview typos">
          {offers.map((o) => (
            <li key={o.id}>
              <div className="fix">
                <s>{o.from}</s>
                <b>{o.to}</b>
              </div>
              <div className="acts">
                <button type="button" className="btn" onClick={() => onFix(o)}>Исправить</button>
                <button type="button" className="btn ghost" onClick={() => onSkip(o)}>Нет</button>
              </div>
            </li>
          ))}
        </ul>
      </div>
      {offers.length > 1 && (
        <button type="button" className="save" onClick={() => offers.forEach(onFix)}>Исправить все</button>
      )}
    </div>
  )
}

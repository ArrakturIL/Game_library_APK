interface Props {
  onManual: () => void
  onAi: () => void
  onFile: () => void
  onClose: () => void
}

export function AddChooser({ onManual, onAi, onFile, onClose }: Props) {
  return (
    <div className="sheet small" role="dialog" aria-label="Добавить игры">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <h2>Добавить</h2>
      <div className="choices">
        <button type="button" className="choice" onClick={onAi}>
          <b>Много игр через ИИ</b>
          <span>Сфотографируй полки, твой ИИ-помощник соберёт файл со всеми играми</span>
        </button>
        <button type="button" className="choice" onClick={onManual}>
          <b>Одну игру вручную</b>
          <span>Название и параметры, всё остальное по желанию</span>
        </button>
        <button type="button" className="choice" onClick={onFile}>
          <b>Из файла</b>
          <span>Копия библиотеки или готовый файл «Настолок»</span>
        </button>
      </div>
    </div>
  )
}

interface Props {
  onManual: () => void
  onAi: () => void
  onFile: () => void
  onScan: () => void
  onSearch: () => void
  onCollection: () => void
  onClose: () => void
}

export function AddChooser({ onManual, onAi, onFile, onScan, onSearch, onCollection, onClose }: Props) {
  return (
    <div className="sheet" role="dialog" aria-label="Добавить игры">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <h2>Добавить</h2>
      <div className="scroll">
        <p className="group">Много сразу</p>
        <div className="choices">
          <button type="button" className="choice" onClick={onAi}>
            <b>Через ИИ по фото полок</b>
            <span>Твой ИИ-помощник соберёт файл со всеми играми</span>
          </button>
          <button type="button" className="choice" onClick={onCollection}>
            <b>Коллекция с BGG</b>
            <span>Если игры уже отмечены на BoardGameGeek — по нику</span>
          </button>
          <button type="button" className="choice" onClick={onFile}>
            <b>Из файла</b>
            <span>Копия библиотеки или готовый файл «Настолок»</span>
          </button>
        </div>
        <p className="group">По одной</p>
        <div className="choices">
          <button type="button" className="choice" onClick={onScan}>
            <b>Штрихкод</b>
            <span>Камерой, одну коробку или подряд</span>
          </button>
          <button type="button" className="choice" onClick={onSearch}>
            <b>Найти по названию</b>
            <span>В BoardGameGeek, параметры и обложка подтянутся сами</span>
          </button>
          <button type="button" className="choice" onClick={onManual}>
            <b>Вручную</b>
            <span>Название и параметры, всё остальное по желанию</span>
          </button>
        </div>
      </div>
    </div>
  )
}

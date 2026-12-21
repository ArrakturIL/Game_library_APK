import { ArtChoice } from './ArtChoice'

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
          <ArtChoice icon="import" title="Через ИИ по фото полок" hint="Твой ИИ-помощник соберёт файл со всеми играми" onClick={onAi} />
          <ArtChoice icon="collection" title="Коллекция с BGG" hint="Если игры уже отмечены на BoardGameGeek — по нику" onClick={onCollection} />
          <ArtChoice icon="file" title="Из файла" hint="Копия библиотеки или готовый файл «Настолок»" onClick={onFile} />
        </div>
        <p className="group">По одной</p>
        <div className="choices">
          <ArtChoice icon="scan" title="Штрихкод" hint="Камерой, одну коробку или подряд" onClick={onScan} />
          <ArtChoice icon="bgg" title="Найти по названию" hint="В BoardGameGeek, параметры и обложка подтянутся сами" onClick={onSearch} />
          <ArtChoice icon="manual" title="Вручную" hint="Название и параметры, всё остальное по желанию" onClick={onManual} />
        </div>
      </div>
    </div>
  )
}

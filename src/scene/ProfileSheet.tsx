import { exportLibrary } from '../data/importExport'
import type { Game, Library } from '../data/types'
import { plural } from '../plural'

interface Props {
  library: Library
  games: Game[]
  onClose: () => void
  onDone: (msg: string) => void
}

export function ProfileSheet({ library, games, onClose, onDone }: Props) {
  const save = async () => {
    const name = `nastolki-${new Date().toISOString().slice(0, 10)}.json`
    const file = new File([exportLibrary(games, library.name)], name, { type: 'application/json' })
    // На телефоне удобнее «Поделиться» (сохранить в Файлы, отправить себе); иначе обычное скачивание.
    if (navigator.canShare?.({ files: [file] })) {
      try {
        await navigator.share({ files: [file], title: 'Копия библиотеки «Настолки»' })
        onDone('Копия сохранена')
        return
      } catch (e) {
        if ((e as Error).name === 'AbortError') return
      }
    }
    const url = URL.createObjectURL(file)
    const a = document.createElement('a')
    a.href = url
    a.download = name
    a.click()
    window.setTimeout(() => URL.revokeObjectURL(url), 1000)
    onDone('Файл скачан')
  }

  return (
    <div className="sheet small" role="dialog" aria-label="Профиль">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <h2>{library.name}</h2>
      <p className="sum">
        В библиотеке <b>{games.length}</b> {plural(games.length, ['игра', 'игры', 'игр'])}. Игры хранятся на этом устройстве.
      </p>
      <div className="choices">
        <button type="button" className="choice" onClick={save} disabled={!games.length}>
          <b>Сохранить копию библиотеки</b>
          <span>Файл со всеми играми: на всякий случай или чтобы перенести на другой телефон через «Добавить» → «Из файла»</span>
        </button>
      </div>
    </div>
  )
}

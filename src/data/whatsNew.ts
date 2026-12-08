/**
 * «Что нового»: записи о крупных обновлениях. Показываем один раз на каждом телефоне,
 * при первом запуске после обновления. Мелкие правки сюда не пишем — только то, что человек заметит.
 * Новая запись — в начало списка, id растёт (дата, при двух в день — с буквой: 2026-12-08b).
 */
export interface NewsEntry {
  id: string
  /** заголовок записки */
  title: string
  items: string[]
}

export const NEWS: NewsEntry[] = [
  {
    id: '2026-12-08',
    title: 'Что нового',
    items: [
      'Общие библиотеки для семьи и друзей: на коробках подписано, чья игра, а на столе есть фильтр «чьи».',
      'Профиль с логином: твои игры на всех телефонах. Табличка наверху переключает полки.',
      'Обложки находятся сами в BoardGameGeek. Там же поиск по названию и коллекция по нику.',
      'ИИ подсказывает опечатки и пустые поля, но без твоего «применить» ничего не меняет.',
      'Категории на столе можно отметить несколько сразу.',
      'На iPhone приложение во весь экран, а вывеска висит на цепочках.',
    ],
  },
]

const KEY = 'nastolki:news-seen'

type Store = Pick<Storage, 'getItem' | 'setItem'>

/**
 * Что показать сейчас (самое новое первым).
 * Отметки ещё нет: новичку ничего не показываем, у него и так всё новое (hadApp = false).
 * Кто пользовался приложением до появления «Что нового» (hadApp = true), видит последнюю запись.
 */
export function unseenNews(store: Store, hadApp: boolean, news: NewsEntry[] = NEWS): NewsEntry[] {
  const seen = store.getItem(KEY)
  if (seen === null) return hadApp ? news.slice(0, 1) : []
  return news.filter((n) => n.id > seen)
}

/** Отметить, что всё до последней записи уже видели. */
export function markNewsSeen(store: Store, news: NewsEntry[] = NEWS): void {
  if (news.length) store.setItem(KEY, news[0].id)
}

/** Сложность хранится как у BGG: число 1–5. В интерфейсе показываем три уровня. */
export type ComplexityLevel = 'easy' | 'medium' | 'hard'

export function complexityLevel(weight: number | undefined): ComplexityLevel | undefined {
  if (weight === undefined || Number.isNaN(weight)) return undefined
  if (weight < 2.2) return 'easy'
  if (weight < 3.4) return 'medium'
  return 'hard'
}

export const complexityLabel: Record<ComplexityLevel, string> = {
  easy: 'Лёгкая',
  medium: 'Средняя',
  hard: 'Сложная',
}

/** Откуда игра попала в каталог. */
export type GameSource = 'manual' | 'bgg' | 'ai-import' | 'bgg-collection' | 'barcode'

/**
 * Игра в библиотеке. Поля синхронизации (id, updatedAt, deletedAt) есть у каждой записи,
 * чтобы облако можно было подключить без переделки данных.
 */
export interface Game {
  id: string
  libraryId: string
  title: string
  year?: number
  bggId?: number
  coverUrl?: string
  autoCover?: { url: string; presentation?: 'flat' | 'box-photo' }
  minPlayers?: number
  maxPlayers?: number
  minMinutes?: number
  maxMinutes?: number
  minAge?: number
  /** 1–5, как «weight» у BGG */
  complexity?: number
  categories: string[]
  /** Необязательная отметка: undefined = не отмечали */
  played?: boolean
  note?: string
  /** Серия: игры с одним названием серии лежат в картотеке одной стопкой (на полке — каждая своей коробкой) */
  series?: string
  /** Дополнение без самостоятельной игры: id основной игры. Своей коробки нет, видно в основной игре */
  expansionOf?: string
  barcodes: string[]
  source: GameSource
  createdAt: number
  updatedAt: number
  /** Мягкое удаление: запись остаётся, чтобы удаление дошло до других устройств */
  deletedAt?: number
  /** Чья это копия в общей библиотеке: телефон, с которого игру добавили, и его подпись */
  ownerId?: string
  ownerName?: string
  /** Только на устройстве: 1 = изменение ещё не отправлено в облако */
  dirty?: 0 | 1
}

/**
 * Строка таблицы libraries. Два вида:
 * - «Мои игры» (без code): одна на телефоне, хранит профиль (вход по логину) и курсор игр профиля;
 * - общая библиотека (с code): полки участников, свои курсоры по каждому участнику.
 */
export interface Library {
  id: string
  name: string
  /** Код общей библиотеки. Пусто у «Моих игр». */
  code?: string
  /** «Мои игры»: постоянный id этого телефона (до профилей им подписывались игры) */
  deviceId?: string
  /** «Мои игры»: имя, которым подписаны игры */
  me?: string
  /** «Мои игры»: профиль — id, логин и ключ входа этого телефона */
  accountId?: string
  login?: string
  token?: string
  /** «Мои игры»: до какого номера изменений профиля этот телефон уже получил */
  seq?: number
  /** Общая: ключ управления (только у того, кто создал): сменить код, удалить для всех */
  admin?: string
  /** Общая: код перестал действовать (библиотеку удалили или сменили код) */
  gone?: boolean
  /** Общая: участники и до какого номера изменений получены игры каждого */
  members?: { id: string; name: string }[]
  cursors?: Record<string, number>
  /** Общая: телефон уже вошёл в неё профилем (у перенесённых со старой схемы — ещё нет) */
  joined?: boolean
  /** Старая схема (до профилей): до какого номера изменений облака получено */
  syncSeq?: number
  /** Когда последний раз удачно синхронизировались */
  syncedAt?: number
  createdAt: number
  updatedAt: number
}

export type NewGame = Omit<Game, 'id' | 'libraryId' | 'createdAt' | 'updatedAt' | 'deletedAt' | 'dirty' | 'autoCover' | 'ownerId' | 'ownerName' | 'categories' | 'barcodes' | 'source'> &
  Partial<Pick<Game, 'categories' | 'barcodes' | 'source'>>

/** Базовый список категорий. Тот же список пойдёт в промпт «Импорт через ИИ». */
export const BASE_CATEGORIES = [
  'Семейные',
  'Пати',
  'Стратегии',
  'Кооперативы',
  'Дуэльные',
  'Детские',
  'Карточные',
  'Абстрактные',
  'Приключения',
  'Детективы',
] as const

/** Какое число сложности сохранять, когда человек выбирает уровень руками. */
export const complexityValue: Record<ComplexityLevel, number> = { easy: 1.5, medium: 2.8, hard: 4 }

/** Название для сравнения: без регистра, ё = е, лишние пробелы не важны. */
export const normTitle = (s: string) => s.trim().toLowerCase().replace(/ё/g, 'е').replace(/\s+/g, ' ')

/** Свои игры — те, что лежат в «Моих играх». Чужие (из общих библиотек) только смотрим. */
export const isMine = (g: Pick<Game, 'libraryId'>, mine: Pick<Library, 'id'> | undefined) => !!mine && g.libraryId === mine.id

package app.nastolki.prototype.data.news

/**
 * «Что нового» в приложении (PWA: src/data/whatsNew.ts). Записи о крупных обновлениях APK; показываем один раз
 * на телефоне, при первом запуске после обновления. Мелкие правки сюда не пишем, только то, что человек заметит.
 * Новая запись — в начало списка, id растёт (дата, при двух в день — с буквой: 2026-12-16b).
 */
internal data class NewsEntry(val id: String, val title: String, val items: List<String>)

internal val NEWS = listOf(
    NewsEntry(
        "2026-12-22", "Что нового", listOf(
            "Забытый пароль теперь не беда. Выбери в «Профиле», кто поможет войти: этот человек даст код, а ты задашь новый пароль.",
            "Пароль можно сменить самому, там же в «Профиле».",
            "Текст стал крупнее и чётче: названия на коробках, подписи под предметами, картотека, формы и профиль.",
        ),
    ),
    NewsEntry(
        "2026-12-16", "Что нового", listOf(
            "Коробки на полках теперь цвета своих обложек, а длинные названия ужимаются, а не обрываются.",
            "Полка листается плавно и останавливается ровно по рядам.",
            "Журнал партий общий с сайтом: после входа те же игроки и партии на всех телефонах.",
            "Семейная полка возвращается после входа без повторного кода.",
            "«Новый лист» в блокноте счёта очищает игру и счёт одним нажатием.",
            "ИИ и BoardGameGeek дополняют только пустые поля, и ничего не меняют без твоего «Применить».",
        ),
    ),
)

/** Where the mark lives: SharedPreferences in the app, a map in tests. */
internal interface NewsMarks {
    fun seen(): String?
    fun markSeen(id: String)
}

/**
 * Что показать сейчас (самое новое первым), как unseenNews в PWA.
 * Отметки ещё нет: новичку ничего не показываем, у него и так всё новое ([hadApp] = false: нет игр и нет входа).
 * Кто пользовался приложением до появления «Что нового», видит последнюю запись.
 */
internal fun unseenNews(marks: NewsMarks, hadApp: Boolean, news: List<NewsEntry> = NEWS): List<NewsEntry> {
    val seen = marks.seen() ?: return if (hadApp) news.take(1) else emptyList()
    return news.filter { it.id > seen }
}

/** Отметить, что всё до последней записи уже видели. */
internal fun markNewsSeen(marks: NewsMarks, news: List<NewsEntry> = NEWS) {
    news.firstOrNull()?.let { marks.markSeen(it.id) }
}

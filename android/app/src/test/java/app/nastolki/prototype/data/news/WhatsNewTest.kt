package app.nastolki.prototype.data.news

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsNewTest {
    private class Marks(var value: String? = null) : NewsMarks {
        override fun seen() = value
        override fun markSeen(id: String) { value = id }
    }

    private val news = listOf(
        NewsEntry("2026-12-20", "Что нового", listOf("c")),
        NewsEntry("2026-12-16b", "Что нового", listOf("b")),
        NewsEntry("2026-12-16", "Что нового", listOf("a")),
    )

    @Test fun newcomerSeesNothing() = assertTrue(unseenNews(Marks(), hadApp = false, news).isEmpty())

    @Test fun oldUserWithoutMarkSeesOnlyLatest() =
        assertEquals(listOf("2026-12-20"), unseenNews(Marks(), hadApp = true, news).map { it.id })

    @Test fun showsEverythingNewerThanMark() =
        assertEquals(listOf("2026-12-20", "2026-12-16b"), unseenNews(Marks("2026-12-16"), hadApp = true, news).map { it.id })

    @Test fun markHidesUntilNextEntry() {
        val marks = Marks()
        markNewsSeen(marks, news)
        assertEquals("2026-12-20", marks.value)
        assertTrue(unseenNews(marks, hadApp = true, news).isEmpty())
    }

    @Test fun realListIsNewestFirst() = assertEquals(NEWS.map { it.id }.sortedDescending(), NEWS.map { it.id })
}

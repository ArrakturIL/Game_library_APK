package app.nastolki.prototype.reference

import android.provider.Settings
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import app.nastolki.prototype.data.catalog.CatalogStore
import app.nastolki.prototype.data.catalog.GameFields
import app.nastolki.prototype.data.catalog.GameDocument
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Still frames of the APK for "PWA | APK" comparisons, same screens and the same 43 games as
 * design/reference/pwa/shots.cjs. Runs only in the CI "screens" job (-Pnastolki.shots=<dir>).
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class ReferenceScreensTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val dir = System.getProperty("nastolki.shots").orEmpty()

    @Test
    fun captureReferenceScreens() {
        assumeTrue("Reference screens run only with -Pnastolki.shots", dir.isNotBlank())
        File(dir).mkdirs()
        app.nastolki.prototype.feature.shelves.chest.ChestCache.inline = true
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        // Still frame: the room's light, dust and glints stop as with "remove animations".
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)

        screen("00-пустые-полки") {}
        runBlocking { seed(CatalogStore.open(app)) }
        screen("01-главный-экран") {}
        screen("02-поиск") {
            compose.onNodeWithText("Найти").performClick()
            compose.onNodeWithContentDescription("Поиск по названию").performTextInput("ка")
        }
        screen("03-фильтр-поднос-игроки") { compose.onNodeWithContentDescription("игроки").performClick() }
        screen("04-фильтр-поднос-категории") { compose.onNodeWithContentDescription("категории").performClick() }
        screen("05-игра-на-столе") { compose.onNodeWithContentDescription("Брюгге").performClick() }
        screen("06-картотека") { compose.onNodeWithText("Картотека").performClick() }
        screen("07-добавить-выбор") { compose.onNodeWithText("Добавить").performClick() }
        screen("08-импорт-через-ИИ") {
            compose.onNodeWithText("Добавить").performClick()
            compose.onNodeWithText("Через ИИ по фото полок").performClick()
        }
        screen("08b-форма-игры") {
            compose.onNodeWithText("Добавить").performClick()
            compose.onNodeWithText("Вручную").performClick()
        }
        screen("09-профиль") { compose.onNodeWithText("Профиль").performClick() }
        screen("10-выбор-полок") { compose.onNodeWithText("Мои игры").performClick() }
        screen("11-инструментарий") { compose.onNodeWithContentDescription("Инструментарий").performClick() }
        listOf("20-кто-первый" to "Кто первый", "21-счёт" to "Счёт", "22-журнал" to "Журнал",
            "23-кубики" to "Кубики", "24-часы" to "Часы").forEach { (name, tool) ->
            screen(name) {
                compose.onNodeWithContentDescription("Инструментарий").performClick()
                compose.mainClock.advanceTimeBy(6_000)
                compose.waitForIdle()
                compose.onNodeWithContentDescription(tool).performClick()
            }
        }
        screen("21b-счёт-игра") {
            compose.onNodeWithContentDescription("Инструментарий").performClick()
            compose.mainClock.advanceTimeBy(6_000); compose.waitForIdle()
            compose.onNodeWithContentDescription("Счёт").performClick()
            compose.mainClock.advanceTimeBy(1_500); compose.waitForIdle()
            compose.onNodeWithText("Во что играем?").performClick()
        }
        screen("22b-записать-партию") {
            compose.onNodeWithContentDescription("Инструментарий").performClick()
            compose.mainClock.advanceTimeBy(6_000); compose.waitForIdle()
            compose.onNodeWithContentDescription("Журнал").performClick()
            compose.mainClock.advanceTimeBy(1_500); compose.waitForIdle()
            compose.onNodeWithText("Записать партию").performClick()
        }
        listOf("13-штрихкод" to "Штрихкод", "14-поиск-bgg" to "Найти по названию", "15-коллекция-bgg" to "Коллекция с BGG").forEach { (name, item) ->
            screen(name) {
                compose.onNodeWithText("Добавить").performClick()
                compose.onNodeWithText(item).performClick()
            }
        }
        // «Что нового»: a phone that already had games, without the seen mark, gets the latest note once.
        app.getSharedPreferences("nastolki-news", 0).edit().clear().commit()
        org.robolectric.Shadows.shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName).apply {
            firstInstallTime = 1L; lastUpdateTime = 2L
        }
        screen("16-что-нового") {}
        // Side shelves filled: favourites and most-played boxes standing face out (last, so other frames stay as before).
        app.getSharedPreferences("room_side_shelves", 0).edit().putString("favorites", "ref-0|ref-5|ref-9")
            .putInt("seen:ref-3", 5).putInt("seen:ref-12", 3).commit()
        screen("01b-любимые-и-частые") {}
        flight(app)
    }

    /** Frames of the box leaving the shelf for the table, every 50 ms, with animations at normal speed. */
    private fun flight(app: android.app.Application) {
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            runCatching { compose.onAllNodesWithContentDescription("Брюгге")[0].performClick() }
                .onFailure { File(dir, "12-полёт.error.txt").writeText(it.stackTraceToString()) }
            for (i in 0..11) {
                compose.mainClock.advanceTimeBy(50)
                captureScreenRoboImage("$dir/12-полёт-%02d.png".format(i))
            }
            compose.mainClock.autoAdvance = true
        }
    }

    private fun screen(name: String, steps: () -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForIdle()
            runCatching(steps).onFailure { error ->
                File(dir, "$name.error.txt").writeText(error.stackTraceToString())
            }
            compose.mainClock.advanceTimeBy(2_000)
            compose.waitForIdle()
            captureScreenRoboImage("$dir/$name.png")
        }
    }

    private suspend fun seed(store: CatalogStore) {
        if (store.ownSnapshot().isNotEmpty()) return
        titles.forEachIndexed { i, title ->
            val fields = GameFields(
                title = title,
                minPlayers = "${2 + i % 3}", maxPlayers = "${4 + i % 4}",
                minMinutes = "${20 + i % 5 * 15}", maxMinutes = "${45 + i % 5 * 20}",
                minAge = "${8 + i % 3 * 2}", complexity = "${1 + i % 5 * 0.8}",
                categories = categories[i % categories.size],
                played = if (i % 3 == 0) "yes" else "unset",
                note = if (i % 4 == 0) "Хорошо идёт вчетвером. Правила объяснять 10 минут." else "",
            )
            // The web reference derives its palette and widths from these exact IDs.
            val doc = GameDocument.manual(title, fields.note, 1, "ref-$i").edit(fields, 2)
            store.acceptScanned(doc)
        }
    }

    private companion object {
        val titles = listOf(
            "Агрикола", "Азул", "Бэнг!", "Билет на поезд", "Брюгге", "Взрывные котята", "Гномы-вредители", "Диксит",
            "Доминион", "Дженга", "Имаджинариум", "Каркассон", "Кодовые имена", "Колонизаторы", "Крылья", "Манчкин",
            "Мафия", "Немезида", "Пандемия", "Покорение Марса", "Рыцарь-маг", "Свинтус", "Сквозь века", "Соображарий",
            "Спящие королевы", "Тайный Санта", "Труд", "Уно", "Фиеста мёртвых", "Цитадели", "Шакал", "Эволюция",
            "Элизиум", "Activity", "Alias", "Brass", "Cascadia", "Everdell", "Gloomhaven", "Root", "Splendor",
            "Terraforming Mars", "Wingspan",
        )
        val categories = listOf("стратегия", "семейная", "вечеринка", "кооператив", "карточная", "стратегия, экономика")
    }
}

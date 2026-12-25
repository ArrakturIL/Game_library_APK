package app.nastolki.prototype.feature.profile

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import app.nastolki.prototype.data.catalog.CatalogProfileState
import app.nastolki.prototype.data.cloud.CloudLocalCircle
import app.nastolki.prototype.data.cloud.CloudLocalGame
import app.nastolki.prototype.data.cloud.CloudLocalProfile
import app.nastolki.prototype.data.cloud.CloudResponse
import app.nastolki.prototype.data.cloud.CloudStore
import app.nastolki.prototype.data.cloud.CloudSyncEngine
import app.nastolki.prototype.data.cloud.CloudTransaction
import app.nastolki.prototype.data.cloud.CloudTransport
import app.nastolki.prototype.data.cloud.JsonCloudApi
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Sign-in help in the folder: the whole way of each side against the answers of src/server/access.ts. Frames with -Pnastolki.shots. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class ProfileAccessTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val dir = System.getProperty("nastolki.shots").orEmpty()
    private val sent = mutableListOf<Pair<String, JSONObject>>()
    private var local = CloudLocalProfile("mine", accountId = "me", name = "Мама", login = "mama", token = "t")
    private var shown by mutableStateOf(CatalogProfileState("me", "Мама", "mama", signedIn = true, syncedAt = 1_765_540_800_000))

    private fun state(trusted: String = "", by: String = "", owner: Boolean = false, reset: String = "") =
        """{"owner":$owner,"trusted":[$trusted],"trustedBy":[$by],"people":[{"id":"son","name":"Артур","libraries":["Семейство"]},{"id":"anya","name":"Аня","libraries":["Семейство","Клуб по пятницам"]}]$reset}"""
    private val son = """{"id":"son","name":"Артур"}"""
    private val mom = """{"id":"mom","name":"Мама"}"""
    private val code = """{"code":"K7MPX4RTWH","expiresAt":1766430000000,"name":"Мама"}"""

    private fun open(vararg answers: Pair<String, String>) {
        val replies = answers.toMap()
        val store = object : CloudStore, CloudTransaction {
            override suspend fun <T> transaction(block: suspend CloudTransaction.() -> T) = block(this)
            override suspend fun profile() = local
            override suspend fun putProfile(profile: CloudLocalProfile) {
                local = profile
                shown = shown.copy(accountId = profile.accountId, name = profile.name, login = profile.login, signedIn = profile.token != null)
            }
            override suspend fun circles() = emptyList<CloudLocalCircle>()
            override suspend fun putCircle(circle: CloudLocalCircle) = Unit
            override suspend fun deleteCircle(id: String) = Unit
            override suspend fun game(libraryId: String, localId: String): CloudLocalGame? = null
            override suspend fun games(libraryId: String, dirtyOnly: Boolean, limit: Int) = emptyList<CloudLocalGame>()
            override suspend fun putGame(row: CloudLocalGame) = Unit
            override suspend fun deleteGame(libraryId: String, localId: String) = Unit
        }
        val engine = CloudSyncEngine(JsonCloudApi(CloudTransport { path, body ->
            sent += path to JSONObject(body)
            replies[path]?.let { CloudResponse(if ("error" in it) 401 else 200, it) } ?: error("unexpected $path")
        }), store)
        compose.runOnUiThread { compose.activity.setContent {
            ProfilePanel(engine, shown, emptyList(), 43, sound = true, onSound = {}, onExport = {}, close = {}, onView = {})
        } }
        compose.waitForIdle()
    }

    private fun tap(text: String) { compose.onNodeWithText(text).performScrollTo().performClick(); compose.waitForIdle() }
    private fun type(field: String, text: String) { compose.onNodeWithContentDescription("Поле: $field").performScrollTo().performTextInput(text); compose.waitForIdle() }
    private fun last(path: String) = sent.last { it.first == path }.second
    private fun shot(name: String) { if (dir.isNotBlank()) { File(dir).mkdirs(); captureScreenRoboImage("$dir/access-$name.png") } }

    @Test fun picksWhoHelpsAndIsRemindedOnce() {
        open("/api/access" to state(), "/api/access/trust" to state(trusted = son))
        compose.onNodeWithText("Забудешь пароль, поможет тот, кого ты выберешь").assertIsDisplayed()
        shot("1-me")
        tap("Выбрать")
        compose.onNodeWithText("Артур").performClick()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        shot("2-trust")
        tap("Сохранить")
        assertEquals("""["son"]""", last("/api/access/trust").getJSONArray("helpers").toString())
        compose.onNodeWithText("Кто поможет войти: Артур").assertIsDisplayed()
        compose.onNodeWithText("Забудешь пароль, поможет тот, кого ты выберешь").assertDoesNotExist()
    }

    @Test fun theOnlyOneWhoTrustsMeGetsACodeAtOnce() {
        open("/api/access" to state(trusted = son, by = mom), "/api/access/code" to code)
        shot("3-helper")
        tap("Дать код")
        assertEquals("mom", last("/api/access/code").getString("account"))
        compose.onNodeWithText("K7MPX-4RTWH").assertIsDisplayed()
        shot("5-code")
        tap("Готово")
        compose.onNodeWithText("K7MPX-4RTWH").assertDoesNotExist()
    }

    @Test fun ownerGivesACodeByLogin() {
        open("/api/access" to state(by = mom, owner = true), "/api/access/code" to code)
        tap("Дать код")
        shot("8-owner")
        type("Логин", "Dima")
        compose.onAllNodesWithText("Дать код").let { it[it.fetchSemanticsNodes().size - 1].performScrollTo().performClick() }
        compose.waitForIdle()
        assertEquals("dima", last("/api/access/code").getString("login"))
        compose.onNodeWithText("K7MPX-4RTWH").assertIsDisplayed()
    }

    @Test fun codeAndNewPasswordSignIn() {
        local = CloudLocalProfile("mine")
        shown = CatalogProfileState()
        open("/api/access/recover" to """{"id":"me","name":"Мама","login":"mama","token":"new"}""", "/api/access" to state(trusted = son),
            "/api/sync" to """{"name":"Мама","seq":0,"more":false,"games":[],"circles":[],"memberships":[]}""")
        tap("Войти")
        shot("4-login")
        tap("Не могу войти")
        type("Логин", "Mama")
        type("Код", "k7mpx-4rtwh")
        type("Новый пароль", "novyi12")
        shot("6-recover")
        tap("Войти")
        with(last("/api/access/recover")) {
            assertEquals("mama", getString("login")); assertEquals("K7MPX-4RTWH", getString("code")); assertEquals("novyi12", getString("password"))
        }
        assertEquals("new", local.token)
        compose.onNodeWithText("Новый пароль сохранён.").assertIsDisplayed()
    }

    @Test fun resetNoteIsAcknowledgedOrDenied() {
        val reset = ""","reset":{"at":${System.currentTimeMillis()},"by":"Артур","canDeny":true}"""
        open("/api/access" to state(trusted = son, reset = reset), "/api/access/seen" to """{"ok":true}""", "/api/access/deny" to """{"ok":true}""")
        compose.onNodeWithText("Пароль сброшен", substring = true).assertIsDisplayed()
        shot("7-reset")
        tap("Это не я")
        type("Новый пароль", "moi12345")
        shot("7b-deny")
        tap("Сохранить")
        assertEquals("moi12345", last("/api/access/deny").getString("password"))
        tap("Понятно")
        assertTrue(sent.any { it.first == "/api/access/seen" })
        compose.onNodeWithText("Пароль сброшен", substring = true).assertDoesNotExist()
    }

    @Test fun passwordNeedsTheOldOne() {
        open("/api/access" to state(), "/api/access/password" to """{"ok":true}""")
        tap("Сменить пароль")
        type("Старый пароль", "secret1")
        type("Новый пароль", "novyi12")
        shot("9-password")
        tap("Сохранить")
        assertEquals("secret1", last("/api/access/password").getString("old"))
        compose.onNodeWithText("Новый пароль сохранён").assertIsDisplayed()
    }
}

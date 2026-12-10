package app.nastolki.prototype.room

import app.nastolki.prototype.R
import app.nastolki.prototype.catalog.GameDocument
import org.json.JSONArray
import org.json.JSONObject

/** The existing design/prototype cover art. Examples are never written to Room. */
private val art = listOf(R.drawable.room_cv_village, R.drawable.room_cv_castle, R.drawable.room_cv_dragon,
    R.drawable.room_cv_astro, R.drawable.room_cv_ship, R.drawable.room_cv_tree)
private val titles = listOf(
    "Архипелаг семи ветров", "Башня на закате", "Ведьмина чаща", "Город за рекой",
    "Долина драконов", "Ёлки и драконы", "Жемчужные острова", "Звёздные картографы",
    "Караван", "Лесные тропы", "Медный флот", "Ночная ярмарка", "Остров туманов",
    "Письма издалека", "Речные города", "Северный маяк", "Тайна старого замка",
    "Хранители сада", "Чертоги облаков", "Янтарные дороги",
)
internal fun isRoomDemo(id: String) = id.startsWith("preview-demo:")
internal fun demoCover(id: String): Int? = id.removePrefix("preview-demo:").takeIf { isRoomDemo(id) }
    ?.toIntOrNull()?.let { art.getOrNull(it % art.size) }

internal val demoGames: List<GameDocument> = titles.mapIndexed { i, title ->
    GameDocument.read(JSONObject().put("id", "preview-demo:$i").put("title", title)
        .put("year", 2020 + i % 6).put("minPlayers", 1 + i % 2).put("maxPlayers", 4 + i % 2)
        .put("minMinutes", 25 + 5 * (i % 5)).put("maxMinutes", 60 + 5 * (i % 4))
        .put("minAge", 8 + 2 * (i % 4)).put("complexity", listOf(1.5, 2.8, 4.0)[i % 3])
        .put("note", "Пример карточки. Эти игры не добавлены в твою коллекцию.")
        .put("categories", JSONArray(listOf("Приключения", if (i % 2 == 0) "Семейные" else "Стратегии")))
        .put("barcodes", JSONArray()).put("createdAt", 0).put("updatedAt", 0).toString())
}

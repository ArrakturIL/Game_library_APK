package app.nastolki.prototype.data.catalog

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

internal val gameCategories = listOf(
    "Семейные", "Пати", "Стратегии", "Кооперативы", "Дуэльные", "Детские",
    "Карточные", "Абстрактные", "Приключения", "Детективы",
)

internal data class GameFields(
    val title: String = "", val note: String = "", val year: String = "",
    val minPlayers: String = "", val maxPlayers: String = "",
    val minMinutes: String = "", val maxMinutes: String = "", val minAge: String = "",
    val complexity: String = "", val categories: String = "", val played: String = "unset",
    val barcodes: String = "", val coverUrl: String = "",
) {
    fun writeDetails(data: JSONObject) {
        fun intField(label: String, key: String, text: String, range: IntRange): Int? {
            val number = text.trim().takeIf(String::isNotEmpty)?.let {
                requireNotNull(it.toIntOrNull()?.takeIf { n -> n in range }) { "$label: нужно число от ${range.first} до ${range.last}." }
            }
            if (number == null) data.remove(key) else data.put(key, number)
            return number
        }
        fun range(label: String, min: Int?, max: Int?) {
            require(min == null || max == null || min <= max) { "$label: минимум не может быть больше максимума." }
        }

        intField("Год", "year", year, 1800..2100)
        range("Игроки", intField("Игроков от", "minPlayers", minPlayers, 1..100),
            intField("Игроков до", "maxPlayers", maxPlayers, 1..100))
        range("Время", intField("Минут от", "minMinutes", minMinutes, 1..6000),
            intField("Минут до", "maxMinutes", maxMinutes, 1..6000))
        intField("Возраст", "minAge", minAge, 1..99)

        if (complexity.isBlank()) data.remove("complexity") else {
            val value = complexity.trim().replace(',', '.').toDoubleOrNull()
            require(value != null && value in 1.0..5.0) { "Сложность: нужно число от 1 до 5." }
            data.put("complexity", value)
        }
        when (played) {
            "yes" -> data.put("played", true)
            "no" -> data.put("played", false)
            else -> data.remove("played")
        }
        val tags = categories.split(',', '\n').map(String::trim).filter(String::isNotEmpty)
            .map { text -> gameCategories.firstOrNull { it.equals(text, ignoreCase = true) } ?: text }
            .distinctBy { it.lowercase(Locale.ROOT) }
        val codes = barcodes.split(Regex("[,;\\s]+")).filter(String::isNotEmpty).distinct()
        require(codes.all { c -> c.length in 8..14 && c.all { it in '0'..'9' } }) {
            "Штрихкоды: от 8 до 14 цифр каждый."
        }
        data.put("categories", JSONArray(tags))
        data.put("barcodes", JSONArray(codes))
        if (coverUrl != data.optString("coverUrl")) data.remove("autoCover")
        if (coverUrl.isBlank()) data.remove("coverUrl") else data.put("coverUrl", coverUrl)
    }

    companion object {
        fun from(json: JSONObject): GameFields {
            fun text(key: String) = if (json.isNull(key)) "" else json.optString(key)
            fun list(key: String): String {
                val values = json.optJSONArray(key) ?: return ""
                return (0 until values.length()).map(values::optString).filter(String::isNotEmpty).joinToString(", ")
            }
            return GameFields(
                title = text("title"), note = text("note"), year = text("year"),
                minPlayers = text("minPlayers"), maxPlayers = text("maxPlayers"),
                minMinutes = text("minMinutes"), maxMinutes = text("maxMinutes"), minAge = text("minAge"),
                complexity = text("complexity"), categories = list("categories"), played = when (json.opt("played")) {
                    true -> "yes"
                    false -> "no"
                    else -> "unset"
                },
                barcodes = list("barcodes"), coverUrl = text("coverUrl"),
            )
        }
    }
}

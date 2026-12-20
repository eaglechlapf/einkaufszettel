package de.einkaufszettel.app

import java.text.Normalizer

/** Same small catalog as the web UI (public/catalog.js): suggestions and tile emojis. */
object Catalog {
    val items: List<Pair<String, String>> = listOf(
        "Äpfel" to "🍎",
        "Bananen" to "🍌",
        "Birnen" to "🍐",
        "Orangen" to "🍊",
        "Zitronen" to "🍋",
        "Trauben" to "🍇",
        "Erdbeeren" to "🍓",
        "Kirschen" to "🍒",
        "Pfirsiche" to "🍑",
        "Ananas" to "🍍",
        "Melone" to "🍉",
        "Kiwi" to "🥝",
        "Avocado" to "🥑",
        "Tomaten" to "🍅",
        "Gurke" to "🥒",
        "Karotten" to "🥕",
        "Kartoffeln" to "🥔",
        "Zwiebeln" to "🧅",
        "Knoblauch" to "🧄",
        "Paprika" to "🫑",
        "Salat" to "🥬",
        "Brokkoli" to "🥦",
        "Mais" to "🌽",
        "Pilze" to "🍄",
        "Chili" to "🌶️",
        "Ingwer" to "🫚",
        "Zucchini" to "🥒",
        "Spinat" to "🥬",
        "Brot" to "🍞",
        "Brötchen" to "🥖",
        "Baguette" to "🥖",
        "Toast" to "🍞",
        "Croissants" to "🥐",
        "Brezeln" to "🥨",
        "Milch" to "🥛",
        "Butter" to "🧈",
        "Käse" to "🧀",
        "Joghurt" to "🥛",
        "Quark" to "🥛",
        "Sahne" to "🥛",
        "Eier" to "🥚",
        "Fleisch" to "🥩",
        "Hackfleisch" to "🥩",
        "Hähnchen" to "🍗",
        "Wurst" to "🌭",
        "Schinken" to "🥓",
        "Speck" to "🥓",
        "Fisch" to "🐟",
        "Lachs" to "🐟",
        "Garnelen" to "🦐",
        "Tofu" to "🧊",
        "Nudeln" to "🍝",
        "Reis" to "🍚",
        "Mehl" to "🌾",
        "Zucker" to "🧂",
        "Salz" to "🧂",
        "Pfeffer" to "🧂",
        "Öl" to "🫒",
        "Olivenöl" to "🫒",
        "Essig" to "🍶",
        "Honig" to "🍯",
        "Marmelade" to "🍓",
        "Müsli" to "🥣",
        "Haferflocken" to "🥣",
        "Cornflakes" to "🥣",
        "Ketchup" to "🍅",
        "Senf" to "🌭",
        "Mayonnaise" to "🥚",
        "Pesto" to "🌿",
        "Tomatensoße" to "🍅",
        "Kaffee" to "☕",
        "Tee" to "🍵",
        "Kakao" to "🍫",
        "Schokolade" to "🍫",
        "Kekse" to "🍪",
        "Chips" to "🥔",
        "Nüsse" to "🥜",
        "Eis" to "🍦",
        "Kuchen" to "🍰",
        "Pizza" to "🍕",
        "Tiefkühlgemüse" to "🧊",
        "Wasser" to "💧",
        "Mineralwasser" to "💧",
        "Saft" to "🧃",
        "Orangensaft" to "🧃",
        "Cola" to "🥤",
        "Limonade" to "🥤",
        "Bier" to "🍺",
        "Wein" to "🍷",
        "Sekt" to "🍾",
        "Toilettenpapier" to "🧻",
        "Küchenrolle" to "🧻",
        "Taschentücher" to "🤧",
        "Spülmittel" to "🧽",
        "Schwämme" to "🧽",
        "Waschmittel" to "🧺",
        "Müllbeutel" to "🗑️",
        "Zahnpasta" to "🪥",
        "Zahnbürste" to "🪥",
        "Shampoo" to "🧴",
        "Duschgel" to "🧴",
        "Seife" to "🧼",
        "Deo" to "🧴",
        "Windeln" to "👶",
        "Batterien" to "🔋",
        "Katzenfutter" to "🐈",
        "Hundefutter" to "🐕",
        "Blumen" to "💐",
    )

    private fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    private val index = items.map { norm(it.first) to it.second }.sortedByDescending { it.first.length }

    fun emojiFor(name: String): String {
        val n = norm(name.trim())
        index.firstOrNull { it.first == n }?.let { return it.second }
        index.firstOrNull { it.first.length >= 3 && (n.contains(it.first) || (it.first.contains(n) && n.length >= 4)) }
            ?.let { return it.second }
        return "🛒"
    }

    fun suggestions(query: String, extra: List<String>, exclude: Set<String>, limit: Int = 8): List<String> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return (extra + items.map { it.first })
            .distinctBy { it.lowercase() }
            .filter { it.lowercase().contains(q) && it.lowercase() !in exclude }
            .take(limit)
    }
}

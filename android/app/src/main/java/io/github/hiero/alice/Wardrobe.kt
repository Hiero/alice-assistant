package io.github.hiero.alice

import java.text.Normalizer

/** Asking her, on the phone, to change clothes: understood by the app itself, so both of her phone brains can do it. */
object Wardrobe {
    const val USUAL = "usual"

    /** The outfits of backend/alice/occasions.py, with the words people use for them, in English or Portuguese. */
    private val NAMES = mapOf(
        USUAL to setOf("usual", "normal", "regular", "everyday", "default", "blue", "comum", "azul", "sempre"),
        "queen" to setOf("queen", "princess", "royal", "rainha", "princesa"),
        "evil" to setOf("evil", "malvada", "ma"),
        "halloween" to setOf("halloween", "witch", "bruxa"),
        "christmas" to setOf("christmas", "xmas", "natal"),
        "new_year" to setOf("newyear", "newyears", "anonovo", "reveillon"),
        "easter" to setOf("easter", "bunny", "pascoa"),
        "sweethearts" to setOf("sweethearts", "sweetheart", "valentine", "valentines", "pink", "rosa", "namorados"),
    )
    private val CLOTHES = setOf("outfit", "outfits", "dress", "clothes", "costume", "look", "roupa", "roupas", "vestido", "fantasia", "visual")
    private val WEAR = setOf("wear", "dress", "veste", "vista", "vestir")
    private val CHANGE = setOf("change", "switch", "put", "go", "use", "usa", "usar", "coloca", "bota", "poe", "troca", "muda", "volta")
    private val SMALL = setOf("your", "the", "a", "an", "to", "into", "in", "on", "up", "as", "for", "of", "that", "yours", "back", "again", "now", "today", "s", "alice", "day",
        "sua", "seu", "suas", "o", "as", "de", "da", "do", "dos", "com", "para", "pra", "hoje", "agora", "novo", "nova", "dia", "se")

    /** The outfit [message] asks for, or null. Every word has to fit, so talking about clothes changes nothing. */
    fun asked(message: String): String? {
        val words = Normalizer.normalize(message, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()
            .replace(Regex("[^a-z0-9]+"), " ").trim().replace(Regex("\\bnew years?\\b"), "newyear").replace("ano novo", "anonovo").split(" ")
        val first = words.first()
        if (first !in WEAR && first !in CHANGE) return null
        val rest = words.drop(1)
        val names = rest.mapNotNull { word -> NAMES.entries.firstOrNull { word in it.value }?.key }.distinct()
        if (rest.any { word -> word !in SMALL && word !in CLOTHES && NAMES.values.none { word in it } }) return null
        val clothes = rest.any { it in CLOTHES }
        return when {
            names.size > 1 -> null
            names.size == 1 -> names.single().takeIf { clothes || first in WEAR || (first == "put" && "on" in rest && it != USUAL) }
            "back" in rest && (clothes || words == listOf("change", "back")) -> USUAL
            else -> null
        }
    }

    /** What she says once she has changed. [wearing] is what she has on now: asked for her usual dress on a holiday,
     * it's the holiday's, as on the PC. */
    fun reply(asked: String, wearing: String): PhoneAlice.Answer = when {
        asked == USUAL && wearing.isNotEmpty() -> PhoneAlice.Answer("My usual dress is put away today. It's a special day, so I'm dressed for it!", "happy")
        else -> when (asked) {
            USUAL -> PhoneAlice.Answer("There, back in my blue dress. It does feel like home.", "happy")
            "queen" -> PhoneAlice.Answer("Make way for the Queen! You may look at my crown, but only for a moment.", "excited")
            "evil" -> PhoneAlice.Answer("Finally, something with a little taste. Try to keep up.", "neutral")
            "halloween" -> PhoneAlice.Answer("A pointed hat and all! Shall I turn something into a teapot?", "excited")
            "christmas" -> PhoneAlice.Answer("Holly, tartan and a warm cape. Merry Christmas!", "excited")
            "new_year" -> PhoneAlice.Answer("A whole night sky to wear! Is it midnight yet?", "excited")
            "easter" -> PhoneAlice.Answer("My spring dress, little bunnies and all. I hope nobody is late.", "happy")
            else -> PhoneAlice.Answer("Pink ribbons and hearts... don't stare so, you'll make me blush.", "embarrassed")
        }
    }
}

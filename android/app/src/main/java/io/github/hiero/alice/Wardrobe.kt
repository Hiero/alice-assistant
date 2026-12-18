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
    /** Asked to be someone instead of to wear something: "become evil", "turn into the Queen", "vira a rainha". */
    private val BECOME = setOf("become", "be", "turn", "transform", "vira", "vire", "virar", "fica", "fique", "ficar", "seja", "ser", "transforma", "transforme")
    private val PEOPLE = mapOf("evil" to setOf("evil", "malvada", "ma"), "queen" to setOf("queen", "princess", "rainha", "princesa"), "halloween" to setOf("witch", "bruxa"))
    private val SELF = setOf("self", "yourself", "version", "side", "form", "mode", "persona", "versao", "lado", "forma", "modo", "voce", "mesma")
    /** Asked to bring one of them out: "I want evil Alice", "let me see your princess dress". */
    private val show = Regex("^(?:show me|let me see|(?:can|may|could) i (?:see|have|talk to|speak to|speak with)|i (?:want|would like|d like|wanna)(?: to)?(?: see| have| talk to| speak to| speak with)?|bring(?: out| back)?|quero(?: ver| falar com)?|me mostra|mostra|posso ver|deixa eu ver|chama) ")
    private val SMALL = setOf("your", "the", "a", "an", "to", "into", "in", "on", "up", "as", "for", "of", "that", "yours", "back", "again", "now", "today", "s", "alice", "day",
        "sua", "seu", "suas", "o", "as", "de", "da", "do", "dos", "com", "para", "pra", "hoje", "agora", "em", "mais", "novo", "nova", "dia", "se")

    /** The outfit [message] asks for, or null. Every word has to fit, so talking about clothes changes nothing.
     * [dressed]: she has something special on, so "go back to normal" can only mean her clothes. */
    fun asked(message: String, dressed: Boolean = false): String? {
        val said = Normalizer.normalize(message, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()
            .replace(Regex("[^a-z0-9]+"), " ").trim().replace(Regex("\\bnew years?\\b"), "newyear").replace("ano novo", "anonovo").removePrefix("i want you to ").removePrefix("quero que voce ")
        if (dressed && Regex("(?:go|change|switch|turn) back to (?:normal|usual)|(?:volta|volte) ao normal").matches(said)) return USUAL
        val shown = show.containsMatchIn(said)
        val words = said.replace(show, "").replace(Regex("^(?:se transform(?:a|e|ar)|te transforma)\\b"), "transforma").split(" ")
        val first = words.first()
        val named = PEOPLE.values.any { first in it } && words.any { it == "alice" || it in SELF || it in CLOTHES }  // "evil Alice", "evil mode"
        if (shown || first in BECOME || named) return person(if (first in BECOME) words.drop(1) else words, shown)
        if (first in setOf("go", "switch", "change")) person(words.drop(1), false)?.let { return it }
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

    /** The one of her these [words] name: "the evil queen" is nobody, "evil", "your evil self" and "evil Alice" are. */
    private fun person(words: List<String>, shown: Boolean): String? {
        val who = words.mapNotNull { word -> PEOPLE.entries.firstOrNull { word in it.value }?.key }.distinct()
        val usual = words.any { it in setOf("usual", "normal", "regular") } || "yourself" in words && "again" in words
        if (words.any { word -> word !in SMALL && word !in CLOTHES && word !in SELF && PEOPLE.values.none { word in it } && word !in setOf("usual", "normal", "regular") }) return null
        val hers = "alice" in words || "your" in words && words.any { it in CLOTHES || it in SELF } || "sua" in words && words.any { it in CLOTHES || it in SELF }
        return when {
            shown && !hers -> null  // "I want a princess dress" is about a dress
            who.size == 1 && !usual -> who.single()
            who.isEmpty() && usual && (hers || "yourself" in words || "again" in words) && "mode" !in words && "modo" !in words -> USUAL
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

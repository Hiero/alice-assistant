package io.github.hiero.alice

import org.junit.Assert.assertEquals
import org.junit.Test

class WardrobeTest {
    private fun ask(text: String) = (PhoneAlice.shortcut(text, emptyList())?.action as? PhoneAlice.Action.Tool)?.takeIf { it.tag == "outfit" }?.arg

    @Test fun understandsRequests() {
        mapOf(
            "Wear your Christmas outfit" to "christmas", "Can you put on your Christmas dress, please?" to "christmas", "wear christmas" to "christmas",
            "Change to your princess outfit" to "queen", "change into the queen dress" to "queen", "Alice, switch to your evil outfit" to "evil", "Dress up as a witch" to "halloween",
            "put on your New Year's dress" to "new_year", "wear your Valentine's Day outfit" to "sweethearts", "wear the pink dress" to "sweethearts", "put on the bunny costume" to "easter",
            "Change back to your usual dress" to "usual", "go back to your normal outfit" to "usual", "change back" to "usual", "wear your blue dress again" to "usual",
            "Veste a roupa de Natal" to "christmas", "Coloca o vestido de princesa" to "queen", "troca para a roupa de bruxa" to "halloween", "Volta para a roupa normal" to "usual",
            "coloca a roupa de Ano Novo" to "new_year", "usa a fantasia de Páscoa" to "easter",
        ).filter { (said, outfit) -> ask(said) != outfit }.let { wrong -> assertEquals("", wrong.map { (said, _) -> "$said -> ${ask(said)}" }.joinToString()) }
    }

    @Test fun understandsBecomingSomeone() {
        mapOf(
            "Can you become evil?" to "evil", "Become evil" to "evil", "become evil Alice" to "evil", "Be evil" to "evil", "can you be evil again?" to "evil", "turn evil" to "evil", "Turn into evil Alice" to "evil",
            "Go evil, Alice" to "evil", "go evil" to "evil", "switch to evil mode" to "evil", "switch to evil" to "evil", "change to evil Alice" to "evil", "transform into your evil self" to "evil", "I want you to become evil" to "evil",
            "Evil Alice, please" to "evil", "I want evil Alice" to "evil", "Can I talk to evil Alice?" to "evil", "show me your evil side" to "evil", "I want to see your evil outfit" to "evil",
            "Can you become the Queen?" to "queen", "be a princess" to "queen", "turn into a princess" to "queen", "let me see your princess dress" to "queen", "become a witch" to "halloween",
            "become your usual self again" to "usual", "be yourself again" to "usual", "turn back to normal Alice" to "usual", "become normal again" to "usual",
            "Vira malvada" to "evil", "Você pode ficar malvada?" to "evil", "fica má" to "evil", "se transforma em princesa" to "queen", "vira a rainha" to "queen", "quero ver a Alice malvada" to "evil",
        ).filter { (said, outfit) -> ask(said) != outfit }.let { wrong -> assertEquals("", wrong.map { (said, _) -> "$said -> ${ask(said)}" }.joinToString()) }
        assertEquals("usual", Wardrobe.asked("go back to normal", dressed = true))
        assertEquals("usual", Wardrobe.asked("volta ao normal", dressed = true))
    }

    @Test fun talkingAboutThemIsJustTalk() {
        listOf(
            "Are you evil?", "Is the Queen evil?", "Don't be evil", "Why did you become evil?", "be quiet", "be nice", "turn off the light", "turn on do not disturb", "be my valentine", "become a better reader",
            "I want a princess dress", "I want to be a princess", "I want to become a princess", "show me a princess dress", "evil", "evil plans for today", "Queen", "play Queen", "tell me about the evil queen", "the princess is sad",
            "Can I have a witch costume?", "go to normal mode", "switch to phone mode", "bring an umbrella", "Show me your notes", "be normal", "evil queen",
        ).filter { ask(it) != null }.let { wrong -> assertEquals("", wrong.joinToString { "$it -> ${ask(it)}" }) }
    }

    @Test fun leavesOtherThingsAlone() {
        listOf(
            "Should I wear a Christmas dress?", "What should I wear today?", "Put on some Christmas music", "wear a coat", "change the alarm", "go back to normal", "switch to normal mode",
            "Why do you wear a blue dress?", "I love your Christmas outfit", "change your outfit", "wear your evil or your queen outfit", "put my phone on silent", "go back", "dress",
            "Find a Christmas dress for my sister", "Do you like your princess dress?",
        ).filter { ask(it) != null }.let { wrong -> assertEquals("", wrong.joinToString { "$it -> ${ask(it)}" }) }
    }

    @Test fun saysWhyShesDressedUpOnAHoliday() {
        assertEquals("happy", Wardrobe.reply("usual", "").mood)
        assert("special day" in Wardrobe.reply("usual", "christmas").text)
    }
}

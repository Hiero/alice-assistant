package io.github.hiero.alice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        ).forEach { (said, outfit) -> assertEquals(said, outfit, ask(said)) }
    }

    @Test fun leavesOtherThingsAlone() {
        listOf(
            "Should I wear a Christmas dress?", "What should I wear today?", "Put on some Christmas music", "wear a coat", "change the alarm", "go back to normal", "switch to normal mode",
            "Why do you wear a blue dress?", "I love your Christmas outfit", "change your outfit", "wear your evil or your queen outfit", "put my phone on silent", "go back", "dress",
            "Find a Christmas dress for my sister", "Do you like your princess dress?",
        ).forEach { assertNull(it, ask(it)) }
    }

    @Test fun saysWhyShesDressedUpOnAHoliday() {
        assertEquals("happy", Wardrobe.reply("usual", "").mood)
        assert("special day" in Wardrobe.reply("usual", "christmas").text)
    }
}

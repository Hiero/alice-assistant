package io.github.hiero.alice

import io.github.hiero.alice.PhoneAlice.Action
import io.github.hiero.alice.PhoneAlice.App
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneAliceTest {
    private val apps = listOf(
        App("WhatsApp", "com.whatsapp"),
        App("Spotify", "com.spotify.music"),
        App("Google Maps", "com.google.android.apps.maps"),
        App("Câmera", "com.sec.android.app.camera"),
        App("Chrome", "com.android.chrome"),
        App("YouTube Music", "com.google.android.apps.youtube.music"),
        App("YouTube", "com.google.android.youtube"),
    )

    private fun opened(message: String) = when (val action = PhoneAlice.answer(message, apps).action) {
        is Action.OpenApp -> action.app.pkg
        is Action.OpenRole -> "role:${action.role}"
        else -> null
    }
    private fun searched(message: String) = (PhoneAlice.answer(message, apps).action as? Action.Search)?.query

    @Test fun opensApps() {
        assertEquals("com.whatsapp", opened("open whatsapp"))
        assertEquals("com.whatsapp", opened("Alice, can you open WhatsApp please?"))
        assertEquals("com.spotify.music", opened("launch the Spotify app"))
        assertEquals("com.google.android.apps.maps", opened("open google maps"))
        assertEquals("role:MAPS", opened("open maps"))
        assertEquals("role:CAMERA", opened("abre a camera"))
        assertEquals("role:MUSIC", opened("open music"))
        assertEquals("role:MUSIC", opened("abre o app de música".replace("o app de ", "")))
        assertEquals("role:SETTINGS", opened("abrir configurações"))
        assertEquals("com.google.android.youtube", opened("open youtube"))
        assertEquals("com.google.android.apps.youtube.music", opened("open youtube music"))
        assertEquals("com.android.chrome", opened("por favor, abrir o chrome"))
    }

    @Test fun searches() {
        assertEquals("best ramen in São Paulo", searched("search for best ramen in São Paulo"))
        assertEquals("train times", searched("can you look up train times?"))
        assertEquals("cotação do dólar", searched("pesquisa cotação do dólar"))
        assertEquals("pastel near me", searched("start a search for pastel near me"))
        assertEquals("Legião Urbana", searched("procure sobre Legião Urbana pra mim"))
    }

    @Test fun admitsWhatItCantDo() {
        assertNull(PhoneAlice.answer("how are you today?", apps).action)
        assertNull(PhoneAlice.answer("open the pod bay doors", apps).action)
        assertEquals("worried", PhoneAlice.answer("open the pod bay doors", apps).mood)
    }

    @Test fun resolvesWhatHerModelAsksFor() {
        assertEquals(Action.OpenRole(PhoneAlice.Role.MUSIC), PhoneAlice.resolve("Music", apps))
        assertEquals(Action.OpenRole(PhoneAlice.Role.MUSIC), PhoneAlice.resolve("music app", apps))
        assertEquals("com.google.android.apps.youtube.music", (PhoneAlice.resolve("YouTube Music", apps) as Action.OpenApp).app.pkg)
        assertEquals("com.whatsapp", (PhoneAlice.resolve("WhatsApp", apps) as Action.OpenApp).app.pkg)
        assertNull(PhoneAlice.resolve("Spotify Premium Deluxe", apps))
    }

    @Test fun readsTagsFromHerModel() {
        val full = PhoneAlice.parse("[happy] Oh, music! Here's Spotify for you. [open: Spotify]")
        assertEquals("happy", full.mood)
        assertEquals("Oh, music! Here's Spotify for you.", full.text)
        assertEquals("Spotify", full.open)
        assertNull(full.search)

        val search = PhoneAlice.parse("[curious] Let's look it up. [search: weather São Paulo tomorrow]")
        assertEquals("weather São Paulo tomorrow", search.search)
        assertEquals("Let's look it up.", search.text)
    }

    @Test fun hidesTagsStillBeingWritten() {
        assertEquals("", PhoneAlice.parse("[hap").text)
        assertNull(PhoneAlice.parse("[hap").mood)
        assertEquals("Here you go.", PhoneAlice.parse("[happy] Here you go. [open: Spo").text)
        assertNull(PhoneAlice.parse("[happy] Here you go. [open: Spo").open)
    }

    @Test fun ignoresMadeUpMoods() {
        val odd = PhoneAlice.parse("[disappointed] Oh, really?")
        assertNull(odd.mood)
        assertEquals("Oh, really?", odd.text)
    }

    private fun tool(text: String) = (PhoneAlice.shortcut(text, emptyList())?.action as? PhoneAlice.Action.Tool)?.let { it.tag to it.arg }

    @Test fun alarmsSomeTimeFromNowAreTimers() {
        mapOf(
            "Can you set an alarm for me for 10 minutes from now?" to 600, "set an alarm for 10 minutes from now" to 600, "Set an alarm for 10 minutes" to 600, "set an alarm in 1 hour 30 minutes" to 5400,
            "wake me up in 20 minutes" to 1200, "set an alarm in half an hour" to 1800, "alarm in an hour" to 3600, "set a timer for me for 5 minutes" to 300,
            "me acorda em 20 minutos" to 1200, "coloca um alarme para daqui a 10 minutos" to 600, "me acorda daqui a meia hora" to 1800,
        ).forEach { (said, seconds) ->
            val (tag, arg) = tool(said) ?: ("nothing" to "")
            assertEquals(said, "timer", tag)
            assertEquals(said, seconds, PhoneTools.parseTimer(arg)?.first)
        }
    }

    @Test fun alarmsAtATimeStayAlarms() {
        mapOf("set an alarm for 6:30 pm" to "18:30", "set an alarm for 7" to "07:00", "set an alarm for me for 7:30" to "07:30", "wake me up at 10 pm" to "22:00", "set my alarm for 6:45 am" to "06:45", "me acorda às 7 e meia" to "07:30")
            .forEach { (said, time) -> assertEquals(said, "alarm" to time, tool(said)) }
    }

    @Test fun notesKeepTheirWords() {
        assertEquals("note" to "the cake takes half an hour", tool("make a note: the cake takes half an hour"))
        assertEquals("note" to "alarm for me for 10 minutes", tool("make a note: alarm for me for 10 minutes"))
    }

    @Test fun lightBrainSpeaksInTheirVoice() {
        val assets = listOf(java.io.File("src/main/assets"), java.io.File("app/src/main/assets")).first { it.isDirectory }
        val usual = java.io.File(assets, "offline-prompt-light.txt").readText().trim()
        for ((name, opening) in listOf("evil" to "You are Evil Alice", "queen" to "You are Queen Alice")) {
            val prompt = PhoneAlice.inTheirVoice(usual, java.io.File(assets, "offline-$name-light.txt").readText().trim())
            assert(prompt.startsWith(opening))
            assertEquals(1, Regex("Examples:").findAll(prompt).count())
            assert("Victorian child" !in prompt && "warmly" !in prompt && "How wonderful!" !in prompt)
            for (rule in listOf("Never say you did something", "Start every reply with one mood tag", "always reply in English", "You can only talk")) assert(rule in prompt) { "$name: $rule" }
        }
    }

    @Test fun noticesTrouble() {
        val words = listOf(java.io.File("src/main/assets"), java.io.File("app/src/main/assets")).first { it.isDirectory }.resolve("trouble-words.txt").readText()
        val troubles = listOf(
            "I'm exhausted today.", "I failed my exam", "I think nobody likes me", "my cat died this morning", "I’m so lonely", "I got fired", "my back hurts so much", "I'm really tired",
            "my dad has cancer", "I keep worrying about money", "my girlfriend left me", "everything is going wrong lately", "I forgot my mom's birthday and she cried", "I had such a bad day",
            "my grandma is in the hospital", "I've got a headache", "we broke up", "I feel like crying", "my sister passed away last week", "I lost my job", "I'm feeling really down today, work was awful",
            "tô muito triste hoje", "meu avô faleceu ontem", "eu tô com medo de perder o emprego", "estou cansada", "tive um dia horrível", "minha cabeça tá doendo muito", "briguei com minha mãe",
        )
        val fine = listOf(
            "are you evil?", "How about a hug?", "what's your opinion about Pandas?", "What's your favorite type of tea?", "good morning!", "tell me a joke", "I got the job!", "what's the capital of Australia?",
            "I love this song", "who won the game?", "I'm happy today", "do you like cats?", "I finished my book", "can you put on some music?", "good night Alice", "thank you, you're the best",
            "I had pizza for lunch", "I'm bored", "bom dia Alice", "qual seu livro favorito?", "estou feliz", "you're very cute, did you know that?", "are you happy being evil?", "my sister is visiting tomorrow",
        )
        assertEquals("", troubles.filterNot { PhoneAlice.soundsTroubled(it, words) }.joinToString())
        assertEquals("", fine.filter { PhoneAlice.soundsTroubled(it, words) }.joinToString())
    }

    @Test fun actsOnlyWhenAsked() {
        // The requests of backend/evals/offline.py, and a few more.
        val asked = listOf(
            "I feel like listening to something on Spotify" to "open",
            "can you play some music for me?" to "open",
            "bota uma música aí" to "open",
            "let me check my messages on whatsapp" to "open",
            "I need directions to the mall, can you bring up maps?" to "open",
            "I want to watch some videos on youtube" to "open",
            "quick, I want to take a photo!" to "open",
            "I need to do some sums, where's my calculator?" to "open",
            "quero ver o instagram" to "open",
            "me leva pras configurações" to "open",
            "who won the Flamengo game yesterday?" to "search",
            "how much is a PS5 right now?" to "search",
            "is Hollow Knight Silksong out yet?" to "search",
            "is the pharmacy near me open now?" to "search",
            "when does the next Zelda come out?" to "search",
            "could you look into the best ramen places in São Paulo for me" to "search",
            "play some Legião Urbana" to "open",
            "wake me up at 7 tomorrow" to "alarm",
            "set an alarm for 6:30 pm" to "alarm",
            "remind me at 3pm to call the dentist" to "alarm",
            "me acorda às 6 e meia" to "alarm",
            "set a timer for 10 minutes" to "timer",
            "remind me in 20 minutes to take the pizza out" to "timer",
            "põe um timer de 5 minutos pro miojo" to "timer",
            "make a note: buy milk and eggs" to "note",
            "don't let me forget I need to buy batteries" to "note",
            "remember that my sister is called Ana" to "remember",
            "lembra que eu sou alérgico a camarão" to "remember",
            "put my phone on vibrate" to "setting",
            "turn on the flashlight" to "setting",
            "turn off the wifi please" to "setting",
            "deixa o celular no silencioso" to "setting",
            "it's too loud, turn it down" to "setting",
            "I'm going into a meeting, don't let anything disturb me" to "setting",
            "pause the music" to "music",
            "skip this song" to "music",
            "Done, I allowed it. Put my phone in Do Not Disturb now" to "setting",
            "Make a test note and write whatever you want on it" to "note",
            "make another note: call the plumber" to "note",
            "text my mom that I'll be late" to "open",
            "yes please" to "open", "Sure!" to "open", "ok" to "search", "Spotify" to "open", "show me my photos" to "open", "I’d like to see my pictures" to "open",
        )
        assertEquals("", asked.filterNot { (said, tag) -> PhoneAlice.wasAsked(said, tag, "Spotify") }.joinToString { it.first })
        val chat = listOf(
            "You're so cute in that dress!", "You’re so cute in that dress!", "How beautiful you are!", "I love your outfit", "Are you warm on your clothing?", "thank you, you're the best", "good night Alice", "I'm feeling a bit sad today",
            "tô com saudade de você", "I had such a long day at work", "Spotify's new design is so ugly", "guess what, I passed my driving test!", "haha", "that was funny", "você é muito fofa", "I like your bow", "What are you dressed as?", "Merry Christmas!",
        )
        assertEquals("", chat.filter { PhoneAlice.wasAsked(it, "open", "Gallery") || PhoneAlice.wasAsked(it, "setting", "vibrate") }.joinToString())
        assert(PhoneAlice.wasAsked("will it rain?", "weather", "Curitiba"))
    }

    @Test fun dropsWhatFollowsTheTag() {
        val written = PhoneAlice.parse("[happy] Oh, you are too kind! \n\n[open: Gallery] opens the Gallery app")
        assertEquals("Oh, you are too kind!", written.text)
        assertEquals("Gallery", written.open)
        assertEquals("Here you go!", PhoneAlice.parse("[happy] [open: Music] Here you go!").text)
    }
}

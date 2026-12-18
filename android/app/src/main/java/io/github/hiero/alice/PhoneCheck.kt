package io.github.hiero.alice

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * "Is the note done?": looks at what she did on the phone and how the phone is now, and never does it again.
 * The app writes the answer from its own records, so it's always true; her model only reacts to it.
 */
object PhoneCheck {
    /** Something she did, or tried to: [tag] and [arg] as in her action tags, and what went wrong if it wasn't [ok]. */
    data class Done(val tag: String, val arg: String, val time: LocalDateTime, val ok: Boolean, val problem: String = "")

    /** How the phone is right now. [waiting] are the notes and memories the PC doesn't have yet, as tag to text. */
    data class Now(
        val time: LocalDateTime, val waiting: Set<Pair<String, String>> = emptySet(), val nextAlarm: LocalDateTime? = null,
        val settings: String = "", val musicPlaying: Boolean = false,
    )

    /** Which tags a checked thing can be; a reminder is a timer or an alarm. */
    private val TOPICS = mapOf(
        "note" to setOf("note"), "memory" to setOf("remember"), "alarm" to setOf("alarm"), "timer" to setOf("timer"),
        "reminder" to setOf("timer", "alarm"), "setting" to setOf("setting"), "music" to setOf("music"),
        "app" to setOf("open"), "search" to setOf("search"), "last" to emptySet(),
    )
    private val WORDS = listOf(
        "note" to "notes?|notas?|anota[cç][aã]o", "memory" to "memory|memories|remember|mem[oó]ria", "alarm" to "alarms?|alarmes?|despertador",
        "timer" to "timers?|temporizador", "reminder" to "reminders?|lembretes?", "search" to "search|busca|pesquisa",
        "setting" to "settings?|flashlight|torch|vibrat\\w+|silent|do not disturb|dnd|volume|brightness|lanterna|brilho",
        "music" to "music|song|m[uú]sica", "app" to "app|open",
    ).map { (topic, words) -> topic to Regex("\\b(?:$words)\\b", RegexOption.IGNORE_CASE) }

    private const val THING = "(?:the |my |that |your |this )?(?:new |test )?(?:notes?|alarms?|timers?|reminders?)"
    private const val STATE = "(?:done|saved|set|made|written|created|ready|running|started|there|on|working|in place)"
    private const val COISA = "(?:a |o |as |os |minha |meu |essa |esse )?(?:notas?|anota[cç][aã]o|alarmes?|despertador|timers?|temporizador|lembretes?)"
    private const val ESTADO = "(?:salv[ao]s?|feit[ao]s?|pront[ao]s?|criad[ao]s?|marcad[ao]s?|ligad[ao]s?|rodando|funcionando|certo)"
    private const val LATER = "(?: (?:yet|now|already|correctly|properly|right|ok|okay|j[aá]|mesmo|direito|certinho))*"
    private fun ask(pattern: String) = Regex("^(?:so,? |and |e |ent[aã]o,? )?(?:$pattern)$LATER$", RegexOption.IGNORE_CASE)

    /** Questions that name the thing. */
    private val named = listOf(
        ask("(?:is|are|was|were) $THING (?:really |actually |already |still )?$STATE"),
        ask("(?:has|have) $THING (?:really |actually |already )?been $STATE"),
        ask("did $THING (?:really |actually )?(?:work|go through|save|get (?:saved|set|made)|start)"),
        ask("did you (?:really |actually |already )?(?:save|set|make|write|create|start|take) $THING"),
        ask("have you (?:really |actually |already )?(?:saved|set|made|written|created|started) $THING"),
        ask("(?:check|verify|make sure)(?: on| if| that| whether)? $THING(?: (?:is|are|was|were|got|has been)(?: really| actually)? $STATE| worked| went through)?"),
        ask("$COISA (?:j[aá] )?(?:foi|foram|est[aá]|est[aã]o|t[aá]|t[aã]o|ficou) (?:mesmo )?$ESTADO"),
        ask("(?:voc[eê] |vc )?(?:j[aá] )?(?:salvou|anotou|fez|criou|colocou|marcou|ligou|p[oô]s) $COISA"),
        ask("(?:verifica|confere|checa|v[eê])(?: se)? $COISA(?: (?:foi|est[aá]|t[aá]|ficou) $ESTADO| deu certo| funcionou)?"),
    )

    /** "Did it work?" and the like, which only mean something she did when she has just done something. */
    private val unnamed = listOf(
        ask("(?:is|was) (?:it|that) (?:really |actually |already )?(?:done|saved|set)"),
        ask("did (?:it|that) (?:really |actually )?(?:work|go through|save|get (?:saved|set))"),
        ask("did you (?:really |actually |already )?(?:do|save|set) (?:it|that)"),
        ask("(?:check|verify)(?: if| that| whether)? (?:it|that) (?:worked|went through|(?:is|was|got) (?:done|saved|set))"),
        ask("deu certo|funcionou|(?:j[aá] )?(?:foi|t[aá]|est[aá]) (?:salvo|feito|pronto)|(?:voc[eê] |vc )?(?:j[aá] )?(?:salvou|fez)(?: isso)?"),
    )

    /** What [message] (already without "please" and the like) asks her to check, or null when it asks for something else. */
    fun topic(message: String, justDidSomething: Boolean): String? = when {
        named.any { it.matches(message) } -> topicOf(message)
        justDidSomething && unnamed.any { it.matches(message) } -> "last"
        else -> null
    }

    /** The thing named in [words], such as the argument of her [check: ...] tag; "last" when none is. */
    fun topicOf(words: String): String = WORDS.firstOrNull { it.second.containsMatchIn(words) }?.first ?: "last"

    /** Whether a check her model asked for makes sense: the small model also adds one to thanks and chatting. It needs
     * a question, and something of that kind done in the last day. */
    fun makesSense(message: String, topic: String, done: List<Done>, now: LocalDateTime): Boolean =
        "?" in message && done.any { (TOPICS[topic].orEmpty().isEmpty() || it.tag in TOPICS[topic].orEmpty()) && it.time.isAfter(now.minusDays(1)) }

    /** What the check found, in words the user can read. */
    fun describe(topic: String, done: List<Done>, now: Now): String {
        val tags = TOPICS[topic].orEmpty()
        val last = done.lastOrNull { tags.isEmpty() || it.tag in tags }
        if (last == null) return when (topic) {
            "setting" -> "Right now: ${now.settings}."
            "music" -> if (now.musicPlaying) "Music is playing right now." else "No music is playing right now."
            "alarm", "reminder" -> "I haven't set one from here. " + nextAlarm(now)
            "last" -> "I haven't done anything on the phone lately."
            else -> "I have no record of that on this phone."
        }
        val at = moment(last.time, now.time)
        if (!last.ok) return "✗ It didn't work $at: ${last.problem.ifEmpty { "${last.tag} ${last.arg}" }}"
        return when (last.tag) {
            "note", "remember" -> {
                val what = if (last.tag == "note") "Note saved" else "Remembered"
                val where = when {
                    last.tag to last.arg in now.waiting -> "It's on the phone, and goes to your computer when I next reach it."
                    last.tag == "note" -> "Your computer has it, in the note \"From the phone\"."
                    else -> "Your computer has it too."
                }
                "✓ $what $at: \"${last.arg}\" $where"
            }
            "alarm" -> {
                val wanted = PhoneTools.parseAlarm(last.arg)
                val next = now.nextAlarm
                if (wanted != null && next != null && next.hour == wanted.first && next.minute == wanted.second)
                    "✓ The alarm is set: it rings ${moment(next, now.time)}."
                else "I asked your clock for an alarm (${last.arg}) $at, but I can't see it there as the next one. " + nextAlarm(now)
            }
            "timer" -> {
                val length = PhoneTools.parseTimer(last.arg)?.first ?: 0
                val end = last.time.plusSeconds(length.toLong())
                if (end.isAfter(now.time)) "✓ I started the timer (${last.arg}) $at, so it ends ${moment(end, now.time)}. Your clock app has it."
                else "The timer (${last.arg}) was started $at and should have ended ${moment(end, now.time)}."
            }
            "setting" -> "I did this $at: ${last.arg}. Right now: ${now.settings}."
            "music" -> "I pressed ${last.arg} $at. ${if (now.musicPlaying) "Music is playing right now." else "No music is playing right now."}"
            "open" -> "✓ I opened ${last.arg} $at."
            "search" -> "✓ I opened a web search for \"${last.arg}\" $at."
            else -> "✓ Done $at: ${last.arg}"
        }
    }

    private fun nextAlarm(now: Now) = now.nextAlarm?.let { "The next alarm on the phone is ${moment(it, now.time)}." } ?: "There is no alarm on the phone."

    private fun moment(time: LocalDateTime, now: LocalDateTime): String =
        "at %02d:%02d".format(time.hour, time.minute) + if (time.toLocalDate() == now.toLocalDate()) "" else
            time.format(DateTimeFormatter.ofPattern(" 'on' EEEE, d MMMM", Locale.ENGLISH))
}

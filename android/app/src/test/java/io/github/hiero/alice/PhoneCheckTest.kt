package io.github.hiero.alice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class PhoneCheckTest {
    private val now = LocalDateTime.of(2026, 12, 18, 14, 10)
    private fun done(tag: String, arg: String, ok: Boolean = true, problem: String = "", at: LocalDateTime = now.minusMinutes(5)) =
        PhoneCheck.Done(tag, arg, at, ok, problem)

    @Test fun knowsWhatIsAskedAbout() {
        for ((said, topic) in listOf(
            "Is the note done?" to "note", "did you save the note?" to "note", "Can you check if the note was saved?" to "note",
            "is my alarm set?" to "alarm", "did the timer start?" to "timer", "is the timer still running?" to "timer",
            "has my reminder been set?" to "reminder", "a nota foi salva?" to "note", "você salvou a nota?" to "note",
            "o alarme tá ligado?" to "alarm", "o timer tá rodando mesmo?" to "timer",
        )) assertEquals(said, topic, PhoneAlice.check(said, false))
    }

    @Test fun leavesOtherMessagesAlone() {
        for (said in listOf(
            "make a note: is the alarm set", "set an alarm for 7", "my alarm didn't go off this morning", "note: the report is done",
            "is my phone on silent?", "remember that the note is done", "what's on my notes?", "is dinner done?",
        )) assertNull(said, PhoneAlice.check(said, true))
    }

    @Test fun itMeansTheLastThingOnlyJustAfterIt() {
        assertEquals("last", PhoneAlice.check("did it work?", true))
        assertEquals("last", PhoneAlice.check("deu certo?", true))
        assertNull(PhoneAlice.check("did it work?", false))
    }

    @Test fun saysWhereANoteIs() {
        val list = listOf(done("note", "buy milk"), done("open", "Maps"))
        val waiting = PhoneCheck.describe("note", list, PhoneCheck.Now(now, waiting = setOf("note" to "buy milk")))
        assertTrue(waiting, "buy milk" in waiting && "at 14:05" in waiting && "when I next reach it" in waiting)
        val sent = PhoneCheck.describe("note", list, PhoneCheck.Now(now))
        assertTrue(sent, "From the phone" in sent)
        assertTrue("Maps" in PhoneCheck.describe("last", list, PhoneCheck.Now(now)))
        assertEquals("I have no record of that on this phone.", PhoneCheck.describe("memory", list, PhoneCheck.Now(now)))
    }

    @Test fun confirmsAnAlarmOnlyWhenTheClockHasIt() {
        val list = listOf(done("alarm", "07:00 wake up"))
        val set = PhoneCheck.describe("alarm", list, PhoneCheck.Now(now, nextAlarm = LocalDateTime.of(2026, 12, 19, 7, 0)))
        assertEquals("✓ The alarm is set: it rings at 07:00 on Saturday, 19 December.", set)
        assertTrue("There is no alarm" in PhoneCheck.describe("alarm", list, PhoneCheck.Now(now)))
        assertTrue("at 06:00" in PhoneCheck.describe("alarm", list, PhoneCheck.Now(now, nextAlarm = LocalDateTime.of(2026, 12, 19, 6, 0))))
    }

    @Test fun earlierActionsBecomeTagsAgain() {
        for ((words, tag) in listOf(
            "(Saved a note: The clouds (today) are dull. Tragic., on the phone.)" to "[note: The clouds (today) are dull. Tragic.]",
            "(Saved in the note \"From the phone\": buy milk, on the phone.)" to "[note: buy milk]",
            "(Set an alarm for 07:00 wake up, on the phone.)" to "[alarm: 07:00 wake up]",
            "(Started a 10-minute timer tea, on the phone.)" to "[timer: 10 minutes tea]",
            "(Opened Maps on the phone.)" to "[open: Maps]",
            "(Opened a web search for \"ramen\" on the phone.)" to "[search: ramen]",
            "(Opened the Wi-Fi switch, on the phone.)" to "[setting: Wi-Fi]",
            "(Do Not Disturb on, on the phone.)" to "[setting: do not disturb on]",
            "(Checked: note = ✓ Note saved at 14:05: \"buy milk\", on the phone.)" to "[check: note]",
        )) assertEquals("[happy] Done! $tag", PhoneAlice.tagged("[happy] Done! $words"))
        assertEquals("[happy] I left it (the book) there.", PhoneAlice.tagged("[happy] I left it (the book) there."))
        // Written by the model instead of a tag, it's done all the same.
        val parsed = PhoneAlice.parse("[excited] A second note! (Saved a note: The clouds are dull., on the phone.)")
        assertEquals("note" to "The clouds are dull.", parsed.tag to parsed.arg)
        assertEquals("A second note!", parsed.text)
    }

    @Test fun ignoresChecksNobodyAskedFor() {
        val list = listOf(done("note", "buy milk"))
        assertTrue(PhoneCheck.makesSense("are you sure you wrote that down?", "note", list, now))
        assertTrue(PhoneCheck.makesSense("did that go through?", "last", list, now))
        assertFalse(PhoneCheck.makesSense("thank you, Alice!", "note", list, now))
        assertFalse(PhoneCheck.makesSense("do you remember where I live?", "memory", list, now))
        assertFalse(PhoneCheck.makesSense("did that go through?", "last", list, now.plusDays(2)))
    }

    @Test fun tellsTimersAndFailures() {
        assertTrue("ends at 14:15" in PhoneCheck.describe("timer", listOf(done("timer", "10 minutes tea")), PhoneCheck.Now(now)))
        assertTrue("should have ended at 14:08" in PhoneCheck.describe("reminder", listOf(done("timer", "3 minutes tea")), PhoneCheck.Now(now)))
        val failed = PhoneCheck.describe("last", listOf(done("setting", "silent", false, "First I need your permission.")), PhoneCheck.Now(now))
        assertTrue(failed, failed.startsWith("✗") && "permission" in failed)
    }
}

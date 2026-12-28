package be.lumen.tv.data.widgets

import be.lumen.tv.support.FakeGallery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Agendas iCalendar : formats de date, lignes repliées, échappements, répétitions, exceptions, annulations. */
class IcsParserTest {

    private val brussels = ZoneId.of("Europe/Brussels")
    private val today = LocalDate.of(2026, 12, 28)
    private val from = today.atStartOfDay()

    private fun ics(vararg events: List<String>) =
        (listOf("BEGIN:VCALENDAR", "VERSION:2.0") + events.flatMap { listOf("BEGIN:VEVENT") + it + "END:VEVENT" } + "END:VCALENDAR")
            .joinToString("\r\n")

    @Test
    fun agenda_du_faux_reseau() {
        val r = IcsParser.parse(FakeGallery.ics(today), from, 7, brussels)
        assertEquals("Famille", r.name)
        val titles = r.events.map { it.title }
        assertEquals(listOf("Garderie", "Cours d'Elif B, groupe 1", "Anniversaire Yüsra", "Garderie", "Garderie"), titles)
        val cours = r.events[1]
        assertEquals(LocalDateTime.of(2026, 12, 28, 17, 30), cours.start)
        assertEquals(LocalDateTime.of(2026, 12, 28, 18, 30), cours.end)
        assertEquals("Mosquée", cours.location)
        assertEquals("Famille", cours.calendar)
        val anniv = r.events.first { it.allDay }
        assertEquals(today.plusDays(1).atStartOfDay(), anniv.start)
        assertTrue("annulé ignoré", titles.none { it == "Annulé" })
    }

    @Test
    fun heures_utc_et_fuseaux() {
        val r = IcsParser.parse(
            ics(
                listOf("UID:a", "DTSTART:20261228T090000Z", "SUMMARY:UTC"),
                listOf("UID:b", "DTSTART;TZID=\"America/New_York\":20261228T090000", "SUMMARY:New York"),
                listOf("UID:c", "DTSTART;TZID=Zone/Inconnue:20261228T070000", "SUMMARY:Zone inconnue"),
            ),
            from, 2, brussels, fallbackName = "Perso",
        )
        val byTitle = r.events.associateBy { it.title }
        assertEquals(LocalDateTime.of(2026, 12, 28, 10, 0), byTitle.getValue("UTC").start)
        assertEquals(LocalDateTime.of(2026, 12, 28, 15, 0), byTitle.getValue("New York").start)
        assertEquals(LocalDateTime.of(2026, 12, 28, 7, 0), byTitle.getValue("Zone inconnue").start)
        assertEquals("Perso", r.name)
        assertNull(byTitle.getValue("UTC").end)
    }

    @Test
    fun repetitions_hebdomadaires_avec_exception_et_modification() {
        val r = IcsParser.parse(
            ics(
                listOf(
                    "UID:sport", "DTSTART:20261201T190000", "DTEND:20261201T200000", "SUMMARY:Sport",
                    "RRULE:FREQ=WEEKLY;BYDAY=TU,TH;UNTIL=20270131T000000Z", "EXDATE:20261229T190000",
                ),
                listOf("UID:sport", "RECURRENCE-ID:20261231T190000", "DTSTART:20261231T210000", "SUMMARY:Sport (déplacé)"),
            ),
            from, 9, brussels,
        )
        val starts = r.events.map { it.title to it.start }
        // Mardi 29 exclu (EXDATE), jeudi 31 déplacé à 21 h (RECURRENCE-ID), puis mardi 5 janvier.
        assertEquals(
            listOf(
                "Sport (déplacé)" to LocalDateTime.of(2026, 12, 31, 21, 0),
                "Sport" to LocalDateTime.of(2027, 1, 5, 19, 0),
            ),
            starts,
        )
    }

    @Test
    fun repetitions_mensuelles_annuelles_et_limites() {
        val r = IcsParser.parse(
            ics(
                listOf("UID:m", "DTSTART;VALUE=DATE:20250130", "SUMMARY:Loyer", "RRULE:FREQ=MONTHLY"),
                listOf("UID:y", "DTSTART;VALUE=DATE:20101229", "SUMMARY:Anniversaire", "RRULE:FREQ=YEARLY"),
                listOf("UID:c", "DTSTART:20261226T080000", "DURATION:P1W", "SUMMARY:Stage", "RRULE:FREQ=DAILY;INTERVAL=2;COUNT=2"),
                listOf("UID:x", "DTSTART:20261229T080000", "SUMMARY:Règle inconnue", "RRULE:FREQ=SECONDLY"),
                listOf("UID:z", "SUMMARY:Sans date"),
            ),
            from, 7, brussels,
        )
        val titles = r.events.map { it.title }
        assertTrue(titles.contains("Loyer"))
        assertEquals(LocalDate.of(2026, 12, 30), r.events.first { it.title == "Loyer" }.start.toLocalDate())
        assertTrue(titles.contains("Anniversaire"))
        assertEquals("stage du 26 (en cours) et du 28", 2, titles.count { it == "Stage" })
        assertTrue("règle inconnue : seulement la première fois", titles.count { it == "Règle inconnue" } == 1)
        assertFalse(titles.contains("Sans date"))
    }

    @Test
    fun outils_de_lecture() {
        assertEquals(listOf("SUMMARY:Une longue ligne repliée", "END:VEVENT"), IcsParser.unfold("SUMMARY:Une longue\r\n  ligne\r\n\t repliée\nEND:VEVENT"))
        assertEquals("a, b; c\nd \\", IcsParser.unescape("a\\, b\\; c\\nd \\\\"))
        assertEquals(Duration.ofDays(14), IcsParser.parseDuration("P2W"))
        assertEquals(Duration.ofMinutes(90), IcsParser.parseDuration("PT1H30M"))
        assertNull(IcsParser.parseDuration("n'importe quoi"))
        assertNull(IcsParser.parseRule("INTERVAL=2", brussels))
        val rule = IcsParser.parseRule("FREQ=WEEKLY;INTERVAL=0;BYDAY=1MO,-1FR", brussels)!!
        assertEquals(1, rule.interval)
        assertEquals(listOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), rule.byDay)
        assertTrue(IcsParser.parse("pas un agenda", from, 7, brussels).events.isEmpty())
    }
}

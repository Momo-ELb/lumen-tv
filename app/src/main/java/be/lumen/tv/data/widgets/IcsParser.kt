package be.lumen.tv.data.widgets

import be.lumen.tv.model.CalendarEvent
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Lecture d'un agenda iCalendar (RFC 5545) pour le widget Agenda : événements (VEVENT) d'une fenêtre de quelques
 * jours, ramenés au fuseau de la TV. Répétitions prises en charge : DAILY, WEEKLY (BYDAY), MONTHLY, YEARLY avec
 * INTERVAL, COUNT, UNTIL et EXDATE ; occurrences modifiées (RECURRENCE-ID) ; événements annulés ignorés.
 */
object IcsParser {

    /** Nom de l'agenda (X-WR-CALNAME) et occurrences entre [from] et [from] + [days], triées par début. */
    data class Result(val name: String, val events: List<CalendarEvent>)

    private data class Prop(val name: String, val params: Map<String, String>, val value: String)

    private data class Moment(val local: LocalDateTime, val allDay: Boolean)

    private data class RawEvent(
        val uid: String,
        val props: List<Prop>,
    ) {
        fun first(name: String) = props.firstOrNull { it.name == name }
        fun all(name: String) = props.filter { it.name == name }
    }

    fun parse(text: String, from: LocalDateTime, days: Int, zone: ZoneId, fallbackName: String = ""): Result {
        val lines = unfold(text)
        var calendarName = ""
        val events = ArrayList<RawEvent>()
        var current: MutableList<Prop>? = null
        for (line in lines) {
            val prop = parseLine(line) ?: continue
            when {
                prop.name == "BEGIN" && prop.value == "VEVENT" -> current = ArrayList()
                prop.name == "END" && prop.value == "VEVENT" -> {
                    current?.let { list -> events += RawEvent(list.firstOrNull { it.name == "UID" }?.value.orEmpty(), list) }
                    current = null
                }
                current != null -> current?.add(prop)
                prop.name == "X-WR-CALNAME" -> calendarName = unescape(prop.value)
                else -> Unit
            }
        }
        val name = calendarName.ifBlank { fallbackName }
        val until = from.plusDays(days.toLong())
        // Occurrences remplacées par une version modifiée (même UID + RECURRENCE-ID).
        val overridden = events.mapNotNull { e ->
            e.first("RECURRENCE-ID")?.let { r -> moment(r, zone)?.let { e.uid to it.local } }
        }.toSet()

        val result = ArrayList<CalendarEvent>()
        events.forEach { e ->
            if (e.first("STATUS")?.value.equals("CANCELLED", ignoreCase = true)) return@forEach
            val start = e.first("DTSTART")?.let { moment(it, zone) } ?: return@forEach
            val length = eventLength(e, start, zone)
            val title = unescape(e.first("SUMMARY")?.value.orEmpty()).ifBlank { name }
            val location = unescape(e.first("LOCATION")?.value.orEmpty())
            val excluded = e.all("EXDATE").flatMap { p -> p.value.split(',').mapNotNull { v -> moment(p.copy(value = v), zone)?.local } }.toSet()
            val isOverride = e.first("RECURRENCE-ID") != null
            val rule = if (isOverride) null else e.first("RRULE")?.let { parseRule(it.value, zone) }
            val starts = if (rule == null) sequenceOf(start.local) else occurrences(start.local, rule, until)
            starts
                .filter { it !in excluded && (isOverride || (e.uid to it) !in overridden) }
                .map { s -> s to length?.let { s.plus(it) } }
                .filter { (s, end) -> s < until && (end ?: s.plusSeconds(1)) > from }
                .forEach { (s, end) -> result += CalendarEvent(title, s, end, start.allDay, location, name) }
        }
        return Result(name, result.sortedWith(compareBy({ it.start }, { it.title })))
    }

    // ---- Lignes et propriétés ---------------------------------------------------------------

    /** Les lignes longues sont coupées : une ligne qui commence par une espace ou une tabulation continue la précédente. */
    internal fun unfold(text: String): List<String> {
        val out = ArrayList<StringBuilder>()
        text.split("\r\n", "\n", "\r").forEach { raw ->
            if ((raw.startsWith(" ") || raw.startsWith("\t")) && out.isNotEmpty()) out.last().append(raw.substring(1)) else out += StringBuilder(raw)
        }
        return out.map { it.toString() }.filter { it.isNotBlank() }
    }

    private fun parseLine(line: String): Prop? {
        // Le premier « : » hors guillemets sépare le nom (et ses paramètres) de la valeur.
        var quoted = false
        var colon = -1
        for (i in line.indices) {
            when (line[i]) {
                '"' -> quoted = !quoted
                ':' -> if (!quoted) {
                    colon = i
                    break
                }
            }
        }
        if (colon <= 0) return null
        val head = line.substring(0, colon).split(';')
        val params = head.drop(1).mapNotNull { p ->
            val eq = p.indexOf('=')
            if (eq <= 0) null else p.substring(0, eq).uppercase() to p.substring(eq + 1).trim('"')
        }.toMap()
        return Prop(head.first().uppercase(), params, line.substring(colon + 1))
    }

    internal fun unescape(s: String): String =
        s.replace("\\n", "\n").replace("\\N", "\n").replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\").trim()

    // ---- Dates --------------------------------------------------------------------------------

    private val DATE = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val DATE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    private fun moment(p: Prop, zone: ZoneId): Moment? = runCatching {
        val v = p.value.trim()
        when {
            p.params["VALUE"] == "DATE" || v.length == 8 -> Moment(LocalDate.parse(v, DATE).atStartOfDay(), true)
            v.endsWith("Z") -> Moment(LocalDateTime.parse(v.dropLast(1), DATE_TIME).atOffset(ZoneOffset.UTC).atZoneSameInstant(zone).toLocalDateTime(), false)
            p.params["TZID"] != null -> {
                val source = runCatching { ZoneId.of(p.params.getValue("TZID")) }.getOrDefault(zone)
                Moment(LocalDateTime.parse(v, DATE_TIME).atZone(source).withZoneSameInstant(zone).toLocalDateTime(), false)
            }
            else -> Moment(LocalDateTime.parse(v, DATE_TIME), false)
        }
    }.getOrNull()

    private fun eventLength(e: RawEvent, start: Moment, zone: ZoneId): Duration? {
        e.first("DTEND")?.let { end -> moment(end, zone)?.let { return Duration.between(start.local, it.local).takeIf { d -> !d.isNegative } } }
        e.first("DURATION")?.let { d -> parseDuration(d.value)?.let { return it } }
        return if (start.allDay) Duration.ofDays(1) else null
    }

    /** Durée iCalendar : P1W, P2D, PT1H30M, P1DT2H… (java.time ne lit pas les semaines). */
    internal fun parseDuration(value: String): Duration? = runCatching {
        val v = value.trim().removePrefix("+")
        val weeks = Regex("^P(\\d+)W$").find(v)?.groupValues?.get(1)?.toLong()
        if (weeks != null) Duration.ofDays(weeks * 7) else Duration.parse(v)
    }.getOrNull()

    // ---- Répétitions ----------------------------------------------------------------------------

    internal data class Rule(
        val freq: String,
        val interval: Int,
        val count: Int?,
        val until: LocalDateTime?,
        val byDay: List<DayOfWeek>,
    )

    private val DAYS = mapOf(
        "MO" to DayOfWeek.MONDAY, "TU" to DayOfWeek.TUESDAY, "WE" to DayOfWeek.WEDNESDAY, "TH" to DayOfWeek.THURSDAY,
        "FR" to DayOfWeek.FRIDAY, "SA" to DayOfWeek.SATURDAY, "SU" to DayOfWeek.SUNDAY,
    )

    internal fun parseRule(value: String, zone: ZoneId): Rule? {
        val parts = value.split(';').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].uppercase() to it[1] } }.toMap()
        val freq = parts["FREQ"]?.uppercase() ?: return null
        if (freq !in setOf("DAILY", "WEEKLY", "MONTHLY", "YEARLY")) return null
        return Rule(
            freq = freq,
            interval = parts["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1,
            count = parts["COUNT"]?.toIntOrNull(),
            until = parts["UNTIL"]?.let { moment(Prop("UNTIL", emptyMap(), it), zone)?.local },
            byDay = parts["BYDAY"]?.split(',')?.mapNotNull { DAYS[it.takeLast(2).uppercase()] }.orEmpty(),
        )
    }

    /** Débuts des occurrences jusqu'à [limit] (au plus [MAX_STEPS] calculées), dans l'ordre. */
    internal fun occurrences(start: LocalDateTime, rule: Rule, limit: LocalDateTime): Sequence<LocalDateTime> = sequence {
        var produced = 0
        var step = 0
        while (step < MAX_STEPS) {
            val candidates: List<LocalDateTime> = when (rule.freq) {
                "DAILY" -> listOf(start.plusDays(step.toLong() * rule.interval))
                "WEEKLY" -> {
                    val weekStart = start.plusWeeks(step.toLong() * rule.interval).with(DayOfWeek.MONDAY)
                    val days = rule.byDay.ifEmpty { listOf(start.dayOfWeek) }.sorted()
                    days.map { d -> weekStart.with(d).withHour(start.hour).withMinute(start.minute).withSecond(start.second) }
                        .filter { it >= start }
                }
                "MONTHLY" -> listOf(start.plusMonths(step.toLong() * rule.interval)).filter { it.dayOfMonth == start.dayOfMonth }
                else -> listOf(start.plusYears(step.toLong() * rule.interval))
            }
            for (c in candidates) {
                if (rule.until != null && c > rule.until) return@sequence
                if (rule.count != null && produced >= rule.count) return@sequence
                if (c >= limit) return@sequence
                produced++
                yield(c)
            }
            step++
        }
    }

    private const val MAX_STEPS = 2_000
}

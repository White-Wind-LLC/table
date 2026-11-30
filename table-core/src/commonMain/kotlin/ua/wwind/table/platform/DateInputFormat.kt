package ua.wwind.table.platform

import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

/**
 * Typing a date in the same field order and separators the table shows it with. The user types digits
 * only; [display] puts the separators back.
 */
internal class DateInputFormat(
    pattern: DatePattern,
) {
    private sealed interface Segment {
        data class Field(
            val part: DatePattern.Part,
            val width: Int,
            val letters: String,
        ) : Segment

        data class Literal(
            val text: String,
            /** Digits typed before this literal. */
            val digitsBefore: Int,
        ) : Segment
    }

    private val segments: List<Segment> =
        buildList {
            var digits = 0
            pattern.parts.forEach { part ->
                val segment =
                    when (part) {
                        DatePattern.Part.Day -> Segment.Field(part, 2, "DD")
                        DatePattern.Part.Month -> Segment.Field(part, 2, "MM")
                        DatePattern.Part.Year -> Segment.Field(part, YEAR_WIDTH, "YYYY")
                        is DatePattern.Part.Literal -> Segment.Literal(part.text, digits)
                    }
                add(segment)
                if (segment is Segment.Field) digits += segment.width
            }
        }

    val maxDigits: Int = segments.filterIsInstance<Segment.Field>().sumOf { it.width }

    /** The pattern as the field's placeholder, e.g. `DD.MM.YYYY`. */
    val placeholder: String =
        segments.joinToString("") { segment ->
            when (segment) {
                is Segment.Field -> segment.letters
                is Segment.Literal -> segment.text
            }
        }

    fun digitsOf(date: LocalDate): String =
        segments.filterIsInstance<Segment.Field>().joinToString("") { field ->
            val value =
                when (field.part) {
                    DatePattern.Part.Day -> date.day
                    DatePattern.Part.Month -> date.month.number
                    else -> date.year
                }
            value.toString().padStart(field.width, '0')
        }

    /** The date in [digits], or `null` until all of them are typed and they form a real date. */
    fun parse(digits: String): LocalDate? {
        if (digits.length != maxDigits || !digits.all { it in '0'..'9' }) return null
        var day = 0
        var month = 0
        var year = 0
        var at = 0
        segments.filterIsInstance<Segment.Field>().forEach { field ->
            val value = digits.substring(at, at + field.width).toInt()
            at += field.width
            when (field.part) {
                DatePattern.Part.Day -> day = value
                DatePattern.Part.Month -> month = value
                else -> year = value
            }
        }
        return runCatching { LocalDate(year, month, day) }.getOrNull()
    }

    /** [digits] with the separators of every field already started, e.g. `01.1` for `011`. */
    fun display(digits: String): String =
        buildString {
            var at = 0
            segments.forEach { segment ->
                when (segment) {
                    is Segment.Field -> {
                        val end = minOf(at + segment.width, digits.length)
                        if (at < end) append(digits, at, end)
                        at = end
                    }

                    is Segment.Literal -> {
                        if (segment.isShown(digits.length)) append(segment.text)
                    }
                }
            }
        }

    /** Where the cursor after [offset] typed digits sits in [display]. */
    fun displayOffset(
        digits: String,
        offset: Int,
    ): Int =
        offset +
            segments.sumOf { segment ->
                if (segment is Segment.Literal && segment.digitsBefore <= offset && segment.isShown(digits.length)) {
                    segment.text.length
                } else {
                    0
                }
            }

    /** How many digits lie before [offset] in [display]. */
    fun digitOffset(
        digits: String,
        offset: Int,
    ): Int = display(digits).take(offset).count { it in '0'..'9' }

    // A separator shows once a digit follows it; one after the last field shows when the date is complete.
    private fun Segment.Literal.isShown(typed: Int): Boolean =
        typed > digitsBefore || (typed == maxDigits && digitsBefore == maxDigits)

    companion object {
        /** A date whose year, month and day cannot be mistaken for each other in its formatted text. */
        val SAMPLE: LocalDate = LocalDate(2033, 11, 22)

        /**
         * The input format of [formattedSample], [SAMPLE] as the table shows it, or `null` when it does not
         * show the day, month and four-digit year as numbers.
         */
        fun of(formattedSample: String): DateInputFormat? {
            val fields =
                listOf(
                    SAMPLE.year.toString() to DatePattern.Part.Year,
                    SAMPLE.month.number.toString() to DatePattern.Part.Month,
                    SAMPLE.day.toString() to DatePattern.Part.Day,
                ).mapNotNull { (text, part) ->
                    val start = formattedSample.indexOf(text)
                    val once = start >= 0 && formattedSample.indexOf(text, start + 1) < 0
                    if (once) FieldMatch(start, start + text.length, part) else null
                }.sortedBy { it.start }
            val parts =
                buildList {
                    var at = 0
                    fields.forEach { field ->
                        if (field.start > at) add(DatePattern.Part.Literal(formattedSample.substring(at, field.start)))
                        add(field.part)
                        at = field.end
                    }
                    if (at < formattedSample.length) add(DatePattern.Part.Literal(formattedSample.substring(at)))
                }
            val valid =
                fields.size == FIELD_COUNT &&
                    fields.zipWithNext().all { (a, b) -> a.end <= b.start } &&
                    parts.none { it is DatePattern.Part.Literal && it.text.any(Char::isDigit) }
            return if (valid) DateInputFormat(DatePattern.of(parts)) else null
        }

        private data class FieldMatch(
            val start: Int,
            val end: Int,
            val part: DatePattern.Part,
        )

        private const val FIELD_COUNT = 3
        private const val YEAR_WIDTH = 4
    }
}

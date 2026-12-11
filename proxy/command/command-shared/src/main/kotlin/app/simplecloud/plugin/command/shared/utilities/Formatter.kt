package app.simplecloud.plugin.command.shared.utilities

import app.simplecloud.core.shared.pretty.PrettifyCase
import app.simplecloud.core.shared.pretty.StringPrettifier
import app.simplecloud.plugin.command.shared.config.FormatSection
import org.slf4j.LoggerFactory
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Duration.Companion.seconds

object Formatter {

    private val logger = LoggerFactory.getLogger(Formatter::class.java)

    fun date(format: FormatSection, instant: Instant?): String {
        if (instant == null) return format.empty
        return dateFormatter(format).format(instant)
    }

    fun since(format: FormatSection, instant: Instant?): String {
        if (instant == null) return format.empty
        return Duration.between(instant, Instant.now()).toSeconds().coerceAtLeast(0).seconds.toString()
    }

    fun players(format: FormatSection, count: Int?, max: Int?): String {
        if (max == null || max <= 0) return "${count ?: 0}/${format.empty}"
        return "${count ?: 0}/$max"
    }

    fun memory(format: FormatSection, min: Int?, max: Int?): String {
        if (min == null && max == null) return format.empty
        return "${min ?: format.empty}-${max ?: format.empty} MB"
    }

    fun yesNo(format: FormatSection, value: Boolean?): String = when (value) {
        true -> "Yes"
        false -> "No"
        null -> format.empty
    }

    fun pretty(value: Enum<*>): String = StringPrettifier.prettify(value.name, PrettifyCase.SENTENCE)

    fun percent(value: Double): String = "%.1f%%".format(Locale.getDefault(), value)

    fun megabytes(value: Double): String = "%.0f MB".format(Locale.getDefault(), value)

    fun gigabytes(megabytes: Double): String = "%.1f".format(Locale.getDefault(), megabytes / 1024.0)

    private fun dateFormatter(format: FormatSection): DateTimeFormatter {
        val defaults = FormatSection()
        val pattern = runCatching { DateTimeFormatter.ofPattern(format.date, Locale.getDefault()) }.getOrElse {
            logger.warn("Invalid date format '${format.date}' in messages.yml, using '${defaults.date}'", it)
            DateTimeFormatter.ofPattern(defaults.date, Locale.getDefault())
        }
        return pattern.withZone(zone(format))
    }

    private fun zone(format: FormatSection): ZoneId {
        if (format.zone == "system") return ZoneId.systemDefault()
        return runCatching { ZoneId.of(format.zone) }.getOrElse {
            logger.warn("Invalid time zone '${format.zone}' in messages.yml, using the system time zone", it)
            ZoneId.systemDefault()
        }
    }
}

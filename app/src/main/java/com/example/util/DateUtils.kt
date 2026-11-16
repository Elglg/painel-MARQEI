package com.example.util

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object DateUtils {

    private val ISO_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE // YYYY-MM-DD
    private val BR_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale("pt", "BR"))
    private val BR_DAY_MONTH = DateTimeFormatter.ofPattern("dd 'de' MMMM", Locale("pt", "BR"))

    /**
     * Converts ISO date (YYYY-MM-DD) to Brazilian date format (DD/MM/AAAA).
     * If input is null or blank, returns empty string.
     */
    fun formatIsoToBr(isoDate: String?): String {
        if (isoDate.isNullOrBlank()) return ""
        return try {
            val date = LocalDate.parse(isoDate.trim(), ISO_FORMATTER)
            date.format(BR_FORMATTER)
        } catch (e: Exception) {
            isoDate
        }
    }

    /**
     * Converts Brazilian date format (DD/MM/AAAA) to ISO (YYYY-MM-DD).
     */
    fun formatBrToIso(brDate: String?): String? {
        if (brDate.isNullOrBlank()) return null
        return try {
            val date = LocalDate.parse(brDate.trim(), BR_FORMATTER)
            date.format(ISO_FORMATTER)
        } catch (e: Exception) {
            brDate
        }
    }

    /**
     * Formats birthday for human reading (e.g. "15 de Outubro" or "15/10/1995")
     */
    fun formatBirthdayDisplay(isoDate: String?): String {
        if (isoDate.isNullOrBlank()) return ""
        return try {
            val date = LocalDate.parse(isoDate.trim(), ISO_FORMATTER)
            date.format(BR_DAY_MONTH)
        } catch (e: Exception) {
            isoDate
        }
    }

    /**
     * Returns true if today matches the day and month of the given birthday.
     */
    fun isBirthdayToday(isoDate: String?): Boolean {
        if (isoDate.isNullOrBlank()) return false
        return try {
            val bday = LocalDate.parse(isoDate.trim(), ISO_FORMATTER)
            val today = LocalDate.now()
            bday.monthValue == today.monthValue && bday.dayOfMonth == today.dayOfMonth
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Returns true if birthday is within the next [daysAhead] days (including today).
     */
    fun isBirthdayUpcoming(isoDate: String?, daysAhead: Int = 7): Boolean {
        if (isoDate.isNullOrBlank()) return false
        return try {
            val bday = LocalDate.parse(isoDate.trim(), ISO_FORMATTER)
            val today = LocalDate.now()
            val thisYearBday = bday.withYear(today.year)
            val targetBday = if (thisYearBday.isBefore(today)) thisYearBday.plusYears(1) else thisYearBday
            val days = ChronoUnit.DAYS.between(today, targetBday)
            days in 0..daysAhead
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Calculates age if year is present and reasonable.
     */
    fun calculateAge(isoDate: String?): Int? {
        if (isoDate.isNullOrBlank()) return null
        return try {
            val bday = LocalDate.parse(isoDate.trim(), ISO_FORMATTER)
            val today = LocalDate.now()
            val age = ChronoUnit.YEARS.between(bday, today).toInt()
            if (age in 1..120) age else null
        } catch (e: Exception) {
            null
        }
    }
}

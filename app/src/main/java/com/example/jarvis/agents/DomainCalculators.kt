package com.example.jarvis.agents

import com.example.jarvis.core.database.CalendarEventEntity
import com.example.jarvis.core.database.TransactionEntity
import com.example.jarvis.core.security.SecureVault
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.math.abs

data class FinanceSummaryReport(
    val totalIncomeMinor: Long,
    val totalExpenseMinor: Long,
    val netBalanceMinor: Long,
    val currency: String,
    val categoryExpenseMinor: Map<String, Long>,
    val monthlyExpenseMinor: Map<String, Long>,
    val duplicateCount: Int,
    val missingFieldCount: Int,
    val transactionCount: Int
)

object FinanceCalculator {
    private val supportedCurrencies = setOf("USD", "EUR", "GBP", "INR", "CAD", "AUD", "JPY", "SGD", "AED")

    fun isValidCurrency(code: String): Boolean = code.uppercase(Locale.US) in supportedCurrencies

    fun computeDeterministicSummary(transactions: List<TransactionEntity>): FinanceSummaryReport {
        if (transactions.isEmpty()) {
            return FinanceSummaryReport(
                totalIncomeMinor = 0L,
                totalExpenseMinor = 0L,
                netBalanceMinor = 0L,
                currency = "USD",
                categoryExpenseMinor = emptyMap(),
                monthlyExpenseMinor = emptyMap(),
                duplicateCount = 0,
                missingFieldCount = 0,
                transactionCount = 0
            )
        }
        val primaryCurrency = transactions.firstOrNull { isValidCurrency(it.currency) }?.currency ?: "USD"
        var income = 0L
        var expense = 0L
        val byCategory = linkedMapOf<String, Long>()
        val byMonth = linkedMapOf<String, Long>()
        val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)

        transactions.forEach { tx ->
            val amt = abs(tx.amountMinorUnits)
            if (tx.type.equals("INCOME", ignoreCase = true)) {
                income += amt
            } else {
                expense += amt
                val cat = tx.category.ifBlank { "Uncategorized" }
                byCategory[cat] = (byCategory[cat] ?: 0L) + amt
                val monthKey = monthFmt.format(tx.dateMs)
                byMonth[monthKey] = (byMonth[monthKey] ?: 0L) + amt
            }
        }

        return FinanceSummaryReport(
            totalIncomeMinor = income,
            totalExpenseMinor = expense,
            netBalanceMinor = income - expense,
            currency = primaryCurrency,
            categoryExpenseMinor = byCategory.entries.sortedByDescending { it.value }.associate { it.key to it.value },
            monthlyExpenseMinor = byMonth.toSortedMap(),
            duplicateCount = transactions.count { it.isDuplicateFlag },
            missingFieldCount = transactions.count { it.hasMissingFieldsFlag },
            transactionCount = transactions.size
        )
    }

    fun formatMoney(minorUnits: Long, currency: String = "USD"): String {
        val sign = if (minorUnits < 0) "-" else ""
        val absVal = abs(minorUnits)
        val whole = absVal / 100
        val cents = absVal % 100
        val symbol = when (currency.uppercase(Locale.US)) {
            "USD" -> "$"
            "EUR" -> "€"
            "GBP" -> "£"
            "INR" -> "₹"
            "JPY" -> "¥"
            else -> "$currency "
        }
        return "$sign$symbol$whole.${cents.toString().padStart(2, '0')}"
    }
}

data class CsvImportResult(
    val imported: List<TransactionEntity>,
    val skippedRows: Int,
    val duplicateRows: Int,
    val missingFieldRows: Int,
    val errors: List<String>
)

object CsvTransactionParser {
    private val dateFormats = listOf(
        SimpleDateFormat("yyyy-MM-dd", Locale.US),
        SimpleDateFormat("MM/dd/yyyy", Locale.US),
        SimpleDateFormat("dd/MM/yyyy", Locale.US),
        SimpleDateFormat("yyyy/MM/dd", Locale.US)
    ).onEach { it.isLenient = false }

    /**
     * Parses a user-uploaded CSV stream with strict row/column validation,
     * date validation, currency validation, missing-record detection, and duplicate hashing.
     * Expected header columns (flexible order): date, description, amount, type, category, currency
     */
    fun parse(
        inputStream: InputStream,
        existingHashes: Set<String>,
        batchId: String = UUID.randomUUID().toString()
    ): CsvImportResult {
        val imported = mutableListOf<TransactionEntity>()
        val errors = mutableListOf<String>()
        val seenHashes = existingHashes.toMutableSet()
        var skipped = 0
        var duplicates = 0
        var missingFields = 0

        BufferedReader(InputStreamReader(inputStream)).use { reader ->
            val headerLine = reader.readLine()
                ?: return CsvImportResult(emptyList(), 0, 0, 0, listOf("CSV file is empty."))

            val headers = splitCsvRow(headerLine).map { it.trim().lowercase(Locale.US) }
            val dateIdx = headers.indexOfFirst { it.contains("date") }
            val descIdx = headers.indexOfFirst { it.contains("desc") || it.contains("merchant") || it.contains("memo") || it.contains("name") }
            val amountIdx = headers.indexOfFirst { it.contains("amount") || it.contains("value") }
            val typeIdx = headers.indexOfFirst { it.contains("type") }
            val catIdx = headers.indexOfFirst { it.contains("cat") }
            val currIdx = headers.indexOfFirst { it.contains("curr") }

            if (dateIdx < 0 || amountIdx < 0) {
                return CsvImportResult(
                    emptyList(), 0, 0, 0,
                    listOf("CSV header must include at least 'date' and 'amount' columns.")
                )
            }

            var lineNum = 1
            while (true) {
                val line = reader.readLine() ?: break
                lineNum++
                if (line.isBlank()) continue
                if (lineNum > 2001) {
                    errors.add("Row cap (2,000 rows) reached for safe local processing.")
                    break
                }

                val cols = splitCsvRow(line)
                val rawDate = cols.getOrNull(dateIdx)?.trim().orEmpty()
                val rawAmount = cols.getOrNull(amountIdx)?.trim()?.replace("$", "")?.replace(",", "").orEmpty()
                val rawDesc = if (descIdx >= 0) cols.getOrNull(descIdx)?.trim().orEmpty() else ""
                val rawType = if (typeIdx >= 0) cols.getOrNull(typeIdx)?.trim().orEmpty() else ""
                val rawCat = if (catIdx >= 0) cols.getOrNull(catIdx)?.trim().orEmpty() else ""
                val rawCurr = if (currIdx >= 0) cols.getOrNull(currIdx)?.trim()?.uppercase(Locale.US).orEmpty() else "USD"

                val parsedDate = parseDate(rawDate)
                val parsedDouble = rawAmount.toDoubleOrNull()
                if (parsedDate == null || parsedDouble == null) {
                    skipped++
                    errors.add("Row $lineNum skipped: invalid date ('$rawDate') or amount ('$rawAmount').")
                    continue
                }

                val currency = if (rawCurr.isNotBlank() && FinanceCalculator.isValidCurrency(rawCurr)) rawCurr else "USD"
                val hasMissing = rawDesc.isBlank() || rawCat.isBlank() || (rawCurr.isNotBlank() && !FinanceCalculator.isValidCurrency(rawCurr))
                if (hasMissing) missingFields++

                val resolvedType = when {
                    rawType.equals("INCOME", ignoreCase = true) || rawType.equals("CREDIT", ignoreCase = true) -> "INCOME"
                    rawType.equals("EXPENSE", ignoreCase = true) || rawType.equals("DEBIT", ignoreCase = true) -> "EXPENSE"
                    parsedDouble >= 0 && rawType.isBlank() -> "EXPENSE"
                    parsedDouble < 0 -> "EXPENSE"
                    else -> "EXPENSE"
                }
                val minorUnits = kotlin.math.round(abs(parsedDouble) * 100.0).toLong()
                val desc = rawDesc.ifBlank { "Missing description (Row $lineNum)" }
                val cat = rawCat.ifBlank { "Uncategorized" }
                val dedupHash = SecureVault.sha256Hex("$parsedDate|$desc|$minorUnits|$currency|$resolvedType")
                val isDuplicate = !seenHashes.add(dedupHash)
                if (isDuplicate) duplicates++

                imported.add(
                    TransactionEntity(
                        id = UUID.randomUUID().toString(),
                        dateMs = parsedDate,
                        description = desc,
                        amountMinorUnits = minorUnits,
                        currency = currency,
                        type = resolvedType,
                        category = cat,
                        importBatchId = batchId,
                        dedupHash = dedupHash,
                        isDuplicateFlag = isDuplicate,
                        hasMissingFieldsFlag = hasMissing
                    )
                )
            }
        }

        return CsvImportResult(
            imported = imported,
            skippedRows = skipped,
            duplicateRows = duplicates,
            missingFieldRows = missingFields,
            errors = errors.take(10)
        )
    }

    private fun parseDate(raw: String): Long? {
        for (fmt in dateFormats) {
            val parsed = runCatching { fmt.parse(raw)?.time }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun splitCsvRow(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (c in line) {
            when {
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(c)
            }
        }
        result.add(current.toString())
        return result
    }
}

data class CalendarConflict(
    val first: CalendarEventEntity,
    val second: CalendarEventEntity
)

data class FreeTimeSlot(
    val startMs: Long,
    val endMs: Long
)

object CalendarAnalyzer {
    fun detectConflicts(events: List<CalendarEventEntity>): List<CalendarConflict> {
        val timed = events.filter { !it.isAllDay }.sortedBy { it.startTimeMs }
        val conflicts = mutableListOf<CalendarConflict>()
        for (i in timed.indices) {
            for (j in i + 1 until timed.size) {
                val a = timed[i]
                val b = timed[j]
                if (b.startTimeMs < a.endTimeMs) {
                    conflicts.add(CalendarConflict(a, b))
                } else {
                    break
                }
            }
        }
        return conflicts
    }

    fun markConflictFlags(events: List<CalendarEventEntity>): List<CalendarEventEntity> {
        val conflictIds = detectConflicts(events).flatMap { listOf(it.first.id, it.second.id) }.toSet()
        return events.map { it.copy(hasConflict = it.id in conflictIds) }
    }

    fun findFreeSlotsForDay(
        events: List<CalendarEventEntity>,
        dayEpochMs: Long,
        workStartHour: Int = 9,
        workEndHour: Int = 18,
        timeZoneId: String = TimeZone.getDefault().id
    ): List<FreeTimeSlot> {
        val tz = TimeZone.getTimeZone(timeZoneId)
        val cal = Calendar.getInstance(tz).apply {
            timeInMillis = dayEpochMs
            set(Calendar.HOUR_OF_DAY, workStartHour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStart = cal.timeInMillis
        cal.set(Calendar.HOUR_OF_DAY, workEndHour)
        val dayEnd = cal.timeInMillis

        val busy = events
            .filter { !it.isAllDay && it.endTimeMs > dayStart && it.startTimeMs < dayEnd }
            .sortedBy { it.startTimeMs }

        val free = mutableListOf<FreeTimeSlot>()
        var cursor = dayStart
        for (ev in busy) {
            val start = ev.startTimeMs.coerceAtLeast(dayStart)
            val end = ev.endTimeMs.coerceAtMost(dayEnd)
            if (start - cursor >= 30 * 60 * 1000L) {
                free.add(FreeTimeSlot(cursor, start))
            }
            if (end > cursor) cursor = end
        }
        if (dayEnd - cursor >= 30 * 60 * 1000L) {
            free.add(FreeTimeSlot(cursor, dayEnd))
        }
        return free
    }
}

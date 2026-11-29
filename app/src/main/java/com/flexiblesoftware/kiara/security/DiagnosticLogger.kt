package com.flexiblesoftware.kiara.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogEntry(
    val timestamp: String,
    val level: String,
    val tag: String,
    val message: String
)

object DiagnosticLogger {
    private const val MAX_ENTRIES = 250
    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private val secretPatterns = listOf(
        Regex("AIza[0-9A-Za-z\\-_]{20,}"),
        Regex("gsk_[0-9A-Za-z\\-_]{16,}"),
        Regex("sk-[0-9A-Za-z\\-_]{16,}"),
        Regex("Bearer\\s+[0-9A-Za-z\\-_.=]{10,}", RegexOption.IGNORE_CASE),
        Regex("key=[0-9A-Za-z\\-_.]{8,}", RegexOption.IGNORE_CASE)
    )

    fun redact(raw: String): String {
        var cleaned = raw
        for (pattern in secretPatterns) {
            cleaned = cleaned.replace(pattern, "[REDACTED]")
        }
        return cleaned
    }

    fun info(tag: String, message: String) = append("INFO", tag, message)
    fun warn(tag: String, message: String) = append("WARN", tag, message)
    fun error(tag: String, message: String) = append("ERROR", tag, message)

    private fun append(level: String, tag: String, message: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val entry = LogEntry(ts, level, tag, redact(message))
        val updated = (_logs.value + entry).takeLast(MAX_ENTRIES)
        _logs.value = updated
    }

    fun clear() {
        _logs.value = emptyList()
    }

    fun exportRedactedReport(): String {
        return _logs.value.joinToString("\n") { "[${it.timestamp}] ${it.level}/${it.tag}: ${it.message}" }
    }
}

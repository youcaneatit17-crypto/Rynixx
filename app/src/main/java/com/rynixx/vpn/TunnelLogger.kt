package com.rynixx.vpn

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object TunnelLogger {
    private const val MAX_LINES = 150

    private data class LogEntry(
        var time: String,
        val tag: String,
        val tagColor: String,
        val text: String,
        val msgColor: String,
        val key: String,
        var count: Int = 1
    )

    private val entries = mutableListOf<LogEntry>()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    private val leadingGoTsRegex = Regex("""^\d{4}/\d{2}/\d{2}\s+\d{2}:\d{2}:\d{2}(?:\.\d+)?\s*""")
    private val udpUnreachableRegex = Regex("""(?:send:\s*)?write udp [^\s]+->([^\s:]+:\d+):\s*sendto:\s*network is unreachable""", RegexOption.IGNORE_CASE)
    private val udpTimeoutRegex = Regex("""(?:read|write) udp [^\s]+->([^\s:]+:\d+):\s*i/o timeout""", RegexOption.IGNORE_CASE)

    @Volatile var suppressedCount: Int = 0
        private set

    // Live Ping & Jitter Telemetry
    @Volatile var lastPingMs: Long = -1L
        private set
    @Volatile var minPingMs: Long = Long.MAX_VALUE
        private set
    @Volatile var maxPingMs: Long = 0L
        private set
    @Volatile var avgPingMs: Long = 0L
        private set
    @Volatile var jitterMs: Double = 0.0
        private set

    private var pingSum: Long = 0L
    private var pingSamples: Int = 0
    private var prevPingSample: Long = -1L

    var onLogUpdated: (() -> Unit)? = null
    var onTelemetryUpdated: (() -> Unit)? = null

    @Synchronized
    fun getPlainLogs(): String {
        return entries.joinToString("\n") { e ->
            val suffix = if (e.count > 1) " (x${e.count})" else ""
            "${e.time} [${e.tag}] ${e.text}$suffix"
        }
    }
}

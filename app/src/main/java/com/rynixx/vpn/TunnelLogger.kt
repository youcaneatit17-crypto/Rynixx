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
    @Volatile var tunnelRxBytes: Long = 0L
        private set
    @Volatile var tunnelTxBytes: Long = 0L
        private set
    @Volatile var hasCoreTraffic: Boolean = false
        private set

    fun updateTraffic(rx: Long, tx: Long) {
        if (rx >= 0L) tunnelRxBytes = rx
        if (tx >= 0L) tunnelTxBytes = tx
        hasCoreTraffic = true
        onTelemetryUpdated?.invoke()
    }

    private var pingSum: Long = 0L
    private var pingSamples: Int = 0
    private var prevPingSample: Long = -1L

    var onLogUpdated: (() -> Unit)? = null
    var onTelemetryUpdated: (() -> Unit)? = null

    @Synchronized
    fun recordPing(pingMs: Long) {
        if (pingMs <= 0L) return
        lastPingMs = pingMs
        if (pingMs < minPingMs) minPingMs = pingMs
        if (pingMs > maxPingMs) maxPingMs = pingMs
        pingSum += pingMs
        pingSamples++
        avgPingMs = pingSum / pingSamples
        if (prevPingSample > 0L) {
            val diff = abs(pingMs - prevPingSample).toDouble()
            jitterMs = if (pingSamples == 2) diff else jitterMs + (diff - jitterMs) / 4.0
        }
        prevPingSample = pingMs
        onTelemetryUpdated?.invoke()
    }

    @Synchronized
    fun resetTelemetry() {
        lastPingMs = -1L
        minPingMs = Long.MAX_VALUE
        maxPingMs = 0L
        avgPingMs = 0L
        jitterMs = 0.0
        tunnelRxBytes = 0L
        tunnelTxBytes = 0L
        hasCoreTraffic = false
        pingSum = 0L
        pingSamples = 0
        prevPingSample = -1L
        onTelemetryUpdated?.invoke()
    }

    private fun shouldSuppressNoise(raw: String): Boolean {
        val low = raw.lowercase()
        if (low == "a unified platform for anti-censorship.") return true
        if (low.contains("common/errors: the feature") && low.contains("is deprecated")) return true
        if (low.contains("reading config:") && low.contains("xray_active.json")) return true
        return false
    }

    private fun normalizeEvent(clean: String): Pair<String, String> {
        val mUnreach = udpUnreachableRegex.find(clean)
        if (mUnreach != null) {
            val dst = mUnreach.groupValues[1]
            return Pair("Jaringan tidak terjangkau -> $dst", "net_unreachable:$dst")
        }
        val mTimeout = udpTimeoutRegex.find(clean)
        if (mTimeout != null) {
            val dst = mTimeout.groupValues[1]
            return Pair("DNS/UDP timeout -> $dst", "udp_timeout:$dst")
        }
        if (clean.contains("Jaringan terputus, menunggu koneksi", ignoreCase = true)) {
            return Pair("Jaringan terputus, menunggu koneksi...", "net_disconnected")
        }
        if (clean.contains("Xray") && clean.contains("started")) {
            val ver = Regex("""Xray\s+[0-9.]+""").find(clean)?.value ?: "Xray-core"
            return Pair("$ver started (SOCKS5)", "xray_started")
        }
        val normalizedKey = clean.replace(Regex("""\[::\]:\d+"""), "[::]:*")
            .replace(Regex("""127\.0\.0\.1:\d+"""), "127.0.0.1:*")
        return Pair(clean, normalizedKey)
    }

    private fun classifyTag(msg: String, colorHex: String): Pair<String, String> {
        val low = msg.lowercase()
        return when {
            low.contains("[warning] core:") && low.contains("started") -> Pair("V2RAY", "#A78BFA")
            low.contains("[warning]") -> Pair("WARN", "#FBBF24")
            colorHex.equals("#EF5350", true) || low.contains("error") || low.contains("gagal") || low.contains("refused") || low.contains("dicabut") -> Pair("ERR", "#F87171")
            low.contains("slowdns") || low.contains("qname") || low.contains("edns0") || low.contains("dnstt") || low.contains("utls") -> Pair("DNS", "#38BDF8")
            low.contains("v2ray") || low.contains("xray") || low.contains("vmess") || low.contains("vless") -> Pair("V2RAY", "#A78BFA")
            low.contains("tun2socks") || low.contains("tun aktif") || low.contains("split tunnel") -> Pair("TUN", "#34D399")
            low.contains("auto ping") || low.contains("ping") -> Pair("PING", "#FBBF24")
            low.contains("jaringan") || low.contains("network") || low.contains("menyambung") -> Pair("NET", "#60A5FA")
            colorHex.equals("#4ADE80", true) || low.contains("terhubung") || low.contains("tersambung") || low.contains("aktif") -> Pair("OK", "#10B981")
            else -> Pair("SYS", "#71717A")
        }
    }

    @Synchronized
    fun log(message: String, colorHex: String = "#D4D4D8") {
        val stripped = message.trim().replace(leadingGoTsRegex, "").trim()
        if (stripped.isEmpty()) return

        if (shouldSuppressNoise(stripped)) {
            suppressedCount++
            onLogUpdated?.invoke()
            return
        }

        val time = timeFormat.format(Date())
        val (tag, tagColor) = classifyTag(stripped, colorHex)
        val (displayMsg, compactKey) = normalizeEvent(stripped)
        val msgColor = when {
            compactKey.startsWith("net_unreachable") || compactKey == "net_disconnected" -> "#FBBF24"
            colorHex.equals("#E0E0E0", true) -> "#D4D4D8"
            else -> colorHex
        }

        val last = entries.lastOrNull()
        if (last != null && last.key == compactKey && last.tag == tag) {
            last.count++
            last.time = time
            suppressedCount++
            onLogUpdated?.invoke()
            return
        }

        entries.add(LogEntry(time, tag, tagColor, displayMsg, msgColor, compactKey, 1))
        while (entries.size > MAX_LINES) entries.removeAt(0)
        onLogUpdated?.invoke()
    }

    @Synchronized
    fun rawHtml(html: String) {
        val plain = html.replace(Regex("<[^>]*>"), "").trim()
        log(plain, "#D4D4D8")
    }

    @Synchronized
    fun clear() {
        entries.clear()
        suppressedCount = 0
        onLogUpdated?.invoke()
    }

    @Synchronized
    fun getHtmlLogs(tailCount: Int = MAX_LINES): String {
        val slice = if (entries.size > tailCount) entries.takeLast(tailCount) else entries
        return slice.joinToString("<br/>") { e ->
            val esc = e.text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            val badge = if (e.count > 1) " <b><font color='#10B981'>(x${e.count})</font></b>" else ""
            "<font color='#52525B'>${e.time}</font> <b><font color='${e.tagColor}'>[${e.tag}]</font></b> <font color='${e.msgColor}'>$esc</font>$badge"
        }
    }

    @Synchronized
    fun getPlainLogs(): String {
        return entries.joinToString("\n") { e ->
            val suffix = if (e.count > 1) " (x${e.count})" else ""
            "${e.time} [${e.tag}] ${e.text}$suffix"
        }
    }
}

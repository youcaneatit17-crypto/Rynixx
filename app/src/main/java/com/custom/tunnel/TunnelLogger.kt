package com.custom.tunnel

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TunnelLogger {
    private const val MAX_LINES = 150
    private val htmlLogs = mutableListOf<String>()
    private val plainLogs = mutableListOf<String>()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    var onLogUpdated: (() -> Unit)? = null

    private fun classifyTag(msg: String, colorHex: String): Pair<String, String> {
        val low = msg.lowercase()
        return when {
            colorHex.equals("#EF5350", true) || low.contains("error") || low.contains("gagal") || low.contains("refused") -> Pair("ERR", "#F87171")
            low.contains("slowdns") || low.contains("qname") || low.contains("edns0") || low.contains("dnstt") || low.contains("utls") -> Pair("DNS", "#38BDF8")
            low.contains("v2ray") || low.contains("xray") || low.contains("vmess") || low.contains("vless") -> Pair("V2RAY", "#A78BFA")
            low.contains("tun2socks") || low.contains("tun aktif") || low.contains("split tunnel") -> Pair("TUN", "#34D399")
            low.contains("auto ping") || low.contains("ping") -> Pair("PING", "#FBBF24")
            low.contains("jaringan") || low.contains("network") || low.contains("menyambung") -> Pair("NET", "#60A5FA")
            colorHex.equals("#4ADE80", true) || low.contains("terhubung") || low.contains("tersambung") || low.contains("aktif") -> Pair("OK", "#10B981")
            else -> Pair("SYS", "#94A3B8")
        }
    }

    @Synchronized
    fun log(message: String, colorHex: String = "#E2E8F0") {
        val clean = message.trim()
        if (clean.isEmpty()) return
        val time = timeFormat.format(Date())
        val (tag, tagColor) = classifyTag(clean, colorHex)
        val escaped = clean.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val msgColor = if (colorHex.equals("#E0E0E0", true)) "#E2E8F0" else colorHex
        htmlLogs.add("<font color='#475569'>$time</font> <b><font color='$tagColor'>[$tag]</font></b> <font color='$msgColor'>$escaped</font>")
        plainLogs.add("[$time] [$tag] $clean")
        while (htmlLogs.size > MAX_LINES) htmlLogs.removeAt(0)
        while (plainLogs.size > MAX_LINES) plainLogs.removeAt(0)
        onLogUpdated?.invoke()
    }

    @Synchronized
    fun rawHtml(html: String) {
        val time = timeFormat.format(Date())
        htmlLogs.add("<font color='#475569'>$time</font> $html")
        plainLogs.add("[$time] " + html.replace(Regex("<[^>]*>"), ""))
        while (htmlLogs.size > MAX_LINES) htmlLogs.removeAt(0)
        while (plainLogs.size > MAX_LINES) plainLogs.removeAt(0)
        onLogUpdated?.invoke()
    }

    @Synchronized
    fun clear() {
        htmlLogs.clear(); plainLogs.clear(); onLogUpdated?.invoke()
    }

    @Synchronized fun getHtmlLogs(): String = htmlLogs.joinToString("<br/>")
    @Synchronized fun getPlainLogs(): String = plainLogs.joinToString("\n")
}

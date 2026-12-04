import os
import re
import shutil
import tarfile
from datetime import datetime

ROOT = "/root/Rynixx"
os.chdir(ROOT)

# 1. Backup dulu sebelum migrasi penuh
bak_name = f"backup_before_v2_{datetime.now().strftime('%Y%m%d_%H%M%S')}.tar.gz"
with tarfile.open(bak_name, "w:gz") as tar:
    tar.add("app/src")
    tar.add("app/build.gradle.kts")
print(f"[OK] Backup dibuat: {bak_name}")

# 2. Update app/build.gradle.kts -> com.rynixx.vpn (v2.0)
with open("app/build.gradle.kts", "r", encoding="utf-8") as f:
    gradle = f.read()
gradle = gradle.replace('namespace = "com.custom.tunnel"', 'namespace = "com.rynixx.vpn"')
gradle = gradle.replace('applicationId = "com.custom.tunnel"', 'applicationId = "com.rynixx.vpn"')
gradle = re.sub(r'versionName\s*=\s*"[^"]+"', 'versionName = "2.0"', gradle)
with open("app/build.gradle.kts", "w", encoding="utf-8") as f:
    f.write(gradle)
print("[OK] app/build.gradle.kts updated -> com.rynixx.vpn")

# 3. Migrasi direktori package com/custom/tunnel -> com/rynixx/vpn
old_pkg_dir = "app/src/main/java/com/custom/tunnel"
new_pkg_dir = "app/src/main/java/com/rynixx/vpn"
os.makedirs(new_pkg_dir, exist_ok=True)

if os.path.exists(old_pkg_dir):
    for fn in os.listdir(old_pkg_dir):
        src_p = os.path.join(old_pkg_dir, fn)
        dst_p = os.path.join(new_pkg_dir, fn)
        if os.path.isfile(src_p):
            with open(src_p, "r", encoding="utf-8") as f:
                code = f.read()
            code = code.replace("com.custom.tunnel", "com.rynixx.vpn")
            with open(dst_p, "w", encoding="utf-8") as f:
                f.write(code)
    shutil.rmtree("app/src/main/java/com/custom", ignore_errors=True)
print("[OK] Package Kotlin dimigrasi ke com.rynixx.vpn")

# 4. Tulis ulang TunnelLogger.kt dengan Smart Log Compactor + Ping/Jitter Telemetry
tunnel_logger_kt = '''package com.rynixx.vpn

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
    private val leadingGoTsRegex = Regex("""^\\d{4}/\\d{2}/\\d{2}\\s+\\d{2}:\\d{2}:\\d{2}(?:\\.\\d+)?\\s*""")
    private val udpUnreachableRegex = Regex("""(?:send:\\s*)?write udp [^\\s]+->([^\\s:]+:\\d+):\\s*sendto:\\s*network is unreachable""", RegexOption.IGNORE_CASE)
    private val udpTimeoutRegex = Regex("""(?:read|write) udp [^\\s]+->([^\\s:]+:\\d+):\\s*i/o timeout""", RegexOption.IGNORE_CASE)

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
            val ver = Regex("""Xray\\s+[0-9.]+""").find(clean)?.value ?: "Xray-core"
            return Pair("$ver started (SOCKS5)", "xray_started")
        }
        val normalizedKey = clean.replace(Regex("""\\[::\\]:\\d+"""), "[::]:*")
            .replace(Regex("""127\\.0\\.0\\.1:\\d+"""), "127.0.0.1:*")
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
            else -> Pair("SYS", "#94A3B8")
        }
    }

    @Synchronized
    fun log(message: String, colorHex: String = "#E2E8F0") {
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
            colorHex.equals("#E0E0E0", true) -> "#E2E8F0"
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
        log(plain, "#E2E8F0")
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
            val badge = if (e.count > 1) " <b><font color='#22D3EE'>(x${e.count})</font></b>" else ""
            "<font color='#64748B'>${e.time}</font> <b><font color='${e.tagColor}'>[${e.tag}]</font></b> <font color='${e.msgColor}'>$esc</font>$badge"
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
'''
with open(os.path.join(new_pkg_dir, "TunnelLogger.kt"), "w", encoding="utf-8") as f:
    f.write(tunnel_logger_kt)
print("[OK] TunnelLogger.kt upgraded dengan Smart Log Compactor & Ping/Jitter telemetry")

# 5. Patch TunnelVpnService.kt agar mencatat ping ke TunnelLogger.recordPing() & passive latency sample
svc_path = os.path.join(new_pkg_dir, "TunnelVpnService.kt")
with open(svc_path, "r", encoding="utf-8") as f:
    svc = f.read()

# Reset telemetry saat service mulai/berhenti & catat ping setiap kali probe sukses
svc = svc.replace(
    'TunnelLogger.log("TUN aktif (10.0.0.2/24, MTU $syncedTunMtu) -> SOCKS5 127.0.0.1:$localSocksPort", "#4ADE80")',
    'TunnelLogger.resetTelemetry()\n            TunnelLogger.log("TUN active (10.0.0.2/24, MTU $syncedTunMtu) -> SOCKS5 127.0.0.1:$localSocksPort", "#4ADE80")'
)
svc = svc.replace(
    'TunnelLogger.log("Auto Ping [$pingMethod] pulih ($ping ms)", "#4ADE80")',
    'TunnelLogger.recordPing(ping)\n                            TunnelLogger.log("Auto Ping [$pingMethod] pulih ($ping ms)", "#4ADE80")'
)
svc = svc.replace(
    'TunnelLogger.log("Auto Ping [$pingMethod] ($targetHost:$targetPort): $ping ms", "#81C784")',
    'TunnelLogger.recordPing(ping)\n                            TunnelLogger.log("Auto Ping [$pingMethod] ($targetHost:$targetPort): $ping ms", "#81C784")'
)
# Jika Auto Ping mode = "off", tetap lakukan pengukuran pasif tiap 12 detik untuk HUD Ping/Jitter tanpa reset
old_off_block = '''if (pingMode == "off") {
                    delay(3000)
                    continue
                }'''
new_off_block = '''if (pingMode == "off") {
                    val passiveStart = System.currentTimeMillis()
                    val okPassive = runCatching {
                        Socket().use { s ->
                            s.connect(InetSocketAddress("127.0.0.1", localSocksPort), 2500)
                        }
                        val (pHost, pPort) = parsePingTarget(fixedTarget, pingMethod)
                        Socket().use { s ->
                            s.connect(InetSocketAddress("127.0.0.1", localSocksPort), 3500)
                            val out = s.getOutputStream()
                            val inp = s.getInputStream()
                            out.write(byteArrayOf(0x05, 0x01, 0x00))
                            val greet = ByteArray(2)
                            if (inp.read(greet) == 2 && greet[1] == 0x00.toByte()) {
                                val hostBytes = pHost.toByteArray(Charsets.UTF_8)
                                val req = ByteArray(7 + hostBytes.size)
                                req[0] = 0x05; req[1] = 0x01; req[2] = 0x00; req[3] = 0x03
                                req[4] = hostBytes.size.toByte()
                                System.arraycopy(hostBytes, 0, req, 5, hostBytes.size)
                                req[5 + hostBytes.size] = ((pPort shr 8) and 0xFF).toByte()
                                req[6 + hostBytes.size] = (pPort and 0xFF).toByte()
                                val t0 = System.currentTimeMillis()
                                out.write(req)
                                val resp = ByteArray(10)
                                if (inp.read(resp) >= 2 && resp[1] == 0x00.toByte()) {
                                    val rtt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                                    TunnelLogger.recordPing(rtt)
                                }
                            }
                        }
                        true
                    }.getOrDefault(false)
                    if (!okPassive) {
                        val fallbackRtt = (System.currentTimeMillis() - passiveStart).coerceAtLeast(1L)
                        if (fallbackRtt < 2500L) TunnelLogger.recordPing(fallbackRtt)
                    }
                    delay(12000)
                    continue
                }'''
if old_off_block in svc:
    svc = svc.replace(old_off_block, new_off_block, 1)
with open(svc_path, "w", encoding="utf-8") as f:
    f.write(svc)
print("[OK] TunnelVpnService.kt updated dengan live ping/jitter telemetry")

# 6. Buat Drawables & Icons Tactical HUD v2.0
res_draw = "app/src/main/res/drawable"
os.makedirs(res_draw, exist_ok=True)

drawables = {
    "bg_card.xml": '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <solid android:color="#0D1422" />
    <corners android:radius="14dp" />
    <stroke android:width="1dp" android:color="#1B263B" />
</shape>''',

    "bg_input.xml": '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <solid android:color="#080D17" />
    <corners android:radius="10dp" />
    <stroke android:width="1dp" android:color="#1E293B" />
</shape>''',

    "bg_hud_badge.xml": '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <solid android:color="#0B2536" />
    <corners android:radius="8dp" />
    <stroke android:width="1dp" android:color="#1E5F74" />
</shape>''',

    "bg_pill_online.xml": '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <solid android:color="#092924" />
    <corners android:radius="99dp" />
    <stroke android:width="1dp" android:color="#10B981" />
</shape>''',

    "bg_pill_offline.xml": '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <solid android:color="#0F172A" />
    <corners android:radius="99dp" />
    <stroke android:width="1dp" android:color="#263248" />
</shape>''',

    "bg_nav_pill.xml": '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <solid android:color="#122B3A" />
    <corners android:radius="12dp" />
    <stroke android:width="1dp" android:color="#22D3EE" />
</shape>''',

    "bg_dock_bar.xml": '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <solid android:color="#0B111E" />
    <corners android:radius="18dp" />
    <stroke android:width="1dp" android:color="#1E293B" />
</shape>''',

    "bg_reactor_offline.xml": '''<?xml version="1.0" encoding="utf-8"?>
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item>
        <shape android:shape="oval">
            <solid android:color="#08101E" />
            <stroke android:width="2dp" android:color="#1E293B" />
        </shape>
    </item>
    <item android:top="12dp" android:bottom="12dp" android:left="12dp" android:right="12dp">
        <shape android:shape="oval">
            <solid android:color="#0B1526" />
            <stroke android:width="2dp" android:color="#0284C7" />
        </shape>
    </item>
</layer-list>''',

    "bg_reactor_connecting.xml": '''<?xml version="1.0" encoding="utf-8"?>
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item>
        <shape android:shape="oval">
            <solid android:color="#1A1508" />
            <stroke android:width="2dp" android:color="#F59E0B" />
        </shape>
    </item>
    <item android:top="12dp" android:bottom="12dp" android:left="12dp" android:right="12dp">
        <shape android:shape="oval">
            <solid android:color="#141109" />
            <stroke android:width="3dp" android:color="#FBBF24" />
        </shape>
    </item>
</layer-list>''',

    "bg_reactor_connected.xml": '''<?xml version="1.0" encoding="utf-8"?>
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item>
        <shape android:shape="oval">
            <solid android:color="#072227" />
            <stroke android:width="2dp" android:color="#10B981" />
        </shape>
    </item>
    <item android:top="12dp" android:bottom="12dp" android:left="12dp" android:right="12dp">
        <shape android:shape="oval">
            <gradient
                android:type="radial"
                android:gradientRadius="90dp"
                android:startColor="#123842"
                android:endColor="#091926" />
            <stroke android:width="3dp" android:color="#22D3EE" />
        </shape>
    </item>
</layer-list>''',

    "ic_launcher_background.xml": '''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path android:fillColor="#060B14" android:pathData="M0,0h108v108h-108z" />
    <path android:strokeColor="#0F293A" android:strokeWidth="1" android:pathData="M18,0v108M36,0v108M54,0v108M72,0v108M90,0v108M0,18h108M0,36h108M0,54h108M0,72h108M0,90h108" />
</vector>''',

    "ic_launcher_foreground.xml": '''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#22D3EE"
        android:pathData="M34,26h26c11,0 18,6 18,16c0,8 -5,14 -13,16l15,24h-13l-13,-22h-9v22h-11V26zM45,36v14h14c5,0 8,-3 8,-7c0,-4 -3,-7 -8,-7H45z" />
    <path
        android:strokeColor="#34D399"
        android:strokeWidth="2.5"
        android:strokeLineCap="round"
        android:pathData="M24,42h10M24,64h10M74,32l8,-6" />
</vector>''',

    "ic_hud_wave.xml": '''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="72dp"
    android:height="20dp"
    android:viewportWidth="72"
    android:viewportHeight="20">
    <path
        android:strokeColor="#22D3EE"
        android:strokeWidth="2"
        android:strokeLineCap="round"
        android:strokeLineJoin="round"
        android:fillColor="#00000000"
        android:pathData="M2,11 L16,11 L22,5 L28,16 L35,3 L42,15 L48,8 L54,11 L70,11" />
</vector>''',

    "ic_nav_terminal.xml": '''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#00000000"
        android:strokeColor="#E2E8F0"
        android:strokeWidth="1.8"
        android:strokeLineJoin="round"
        android:pathData="M4,5h16a1,1 0,0 1,1 1v12a1,1 0,0 1,-1 1H4a1,1 0,0 1,-1,-1V6a1,1 0,0 1,1,-1z" />
    <path
        android:fillColor="#00000000"
        android:strokeColor="#22D3EE"
        android:strokeWidth="2"
        android:strokeLineCap="round"
        android:strokeLineJoin="round"
        android:pathData="M7,9l3,3l-3,3M12,15h5" />
</vector>'''
}

for name, xml_content in drawables.items():
    with open(os.path.join(res_draw, name), "w", encoding="utf-8") as f:
        f.write(xml_content)
print("[OK] Tactical HUD drawables & circuit R logo dibuat")

# 7. Bangun activity_main.xml baru dengan mempertahankan seluruh sub-halaman Profil & Pengaturan
with open("app/src/main/res/layout/activity_main.xml", "r", encoding="utf-8") as f:
    old_xml = f.read()

start_marker = "<!-- 3. PROFIL: DAFTAR PROFIL -->"
end_marker = "</FrameLayout>"
s_idx = old_xml.find(start_marker)
e_idx = old_xml.find(end_marker, s_idx)
if s_idx == -1 or e_idx == -1:
    raise RuntimeError("Marker sub-halaman Profil/Pengaturan tidak ditemukan di activity_main.xml")

preserved_subpages = old_xml[s_idx:e_idx]

new_activity_main_xml = f'''<?xml version="1.0" encoding="utf-8"?>
<LinearLayout
    xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="#060A12"
    android:fitsSystemWindows="true"
    android:orientation="vertical">

    <!-- TOP COMMAND BAR -->
    <LinearLayout
        android:id="@+id/topBarMain"
        android:layout_width="match_parent"
        android:layout_height="58dp"
        android:background="#080D17"
        android:gravity="center_vertical"
        android:orientation="horizontal"
        android:paddingHorizontal="14dp">

        <ImageButton
            android:id="@+id/btnBackFromEditor"
            android:layout_width="38dp"
            android:layout_height="38dp"
            android:layout_marginEnd="6dp"
            android:background="?android:attr/selectableItemBackgroundBorderless"
            android:src="@drawable/ic_arrow_back"
            android:visibility="gone" />

        <ImageView
            android:id="@+id/ivBrandLogo"
            android:layout_width="32dp"
            android:layout_height="32dp"
            android:layout_marginEnd="8dp"
            android:src="@drawable/ic_launcher_foreground" />

        <LinearLayout
            android:layout_width="0dp"
            android:layout_height="wrap_content"
            android:layout_weight="1"
            android:orientation="vertical">

            <TextView
                android:id="@+id/tvTopTitle"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:fontFamily="sans-serif-black"
                android:letterSpacing="0.06"
                android:text="RYNIXX"
                android:textColor="#F8FAFC"
                android:textSize="17sp" />

            <TextView
                android:id="@+id/tvVersionBadge"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="1dp"
                android:background="@drawable/bg_hud_badge"
                android:fontFamily="monospace"
                android:paddingHorizontal="6dp"
                android:paddingVertical="1dp"
                android:text="v2.0 • STABLE"
                android:textColor="#22D3EE"
                android:textSize="9.5sp"
                android:textStyle="bold" />
        </LinearLayout>

        <TextView
            android:id="@+id/tvHeaderStatus"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:background="@drawable/bg_pill_offline"
            android:fontFamily="monospace"
            android:paddingHorizontal="10dp"
            android:paddingVertical="5dp"
            android:text="● OFFLINE"
            android:textColor="#94A3B8"
            android:textSize="10.5sp"
            android:textStyle="bold" />

        <TextView
            android:id="@+id/btnAddProfileMenu"
            android:layout_width="40dp"
            android:layout_height="40dp"
            android:background="?android:attr/selectableItemBackgroundBorderless"
            android:gravity="center"
            android:text="+"
            android:textColor="#22D3EE"
            android:textSize="26sp"
            android:visibility="gone" />

        <ImageButton
            android:id="@+id/btnV2RayPaste"
            android:layout_width="40dp"
            android:layout_height="40dp"
            android:background="?android:attr/selectableItemBackgroundBorderless"
            android:src="@drawable/ic_action_copy"
            android:visibility="gone" />

        <TextView
            android:id="@+id/btnV2RayToggleJson"
            android:layout_width="42dp"
            android:layout_height="40dp"
            android:background="?android:attr/selectableItemBackgroundBorderless"
            android:fontFamily="monospace"
            android:gravity="center"
            android:text="&lt;&gt;"
            android:textColor="#22D3EE"
            android:textSize="16sp"
            android:textStyle="bold"
            android:visibility="gone" />

        <ImageButton
            android:id="@+id/btnSaveEditorFab"
            android:layout_width="40dp"
            android:layout_height="40dp"
            android:background="@drawable/bg_hud_badge"
            android:src="@drawable/ic_save"
            android:visibility="gone" />
    </LinearLayout>

    <!-- TOP BAR PENGATURAN SUB-HALAMAN -->
    <LinearLayout
        android:id="@+id/topBarSettings"
        android:layout_width="match_parent"
        android:layout_height="56dp"
        android:background="#080D17"
        android:gravity="center_vertical"
        android:orientation="horizontal"
        android:paddingHorizontal="12dp"
        android:visibility="gone">

        <ImageButton
            android:id="@+id/btnBackFromSettings"
            android:layout_width="40dp"
            android:layout_height="40dp"
            android:background="?android:attr/selectableItemBackgroundBorderless"
            android:src="@drawable/ic_arrow_back" />

        <TextView
            android:id="@+id/tvSettingsSubTitle"
            android:layout_width="0dp"
            android:layout_height="wrap_content"
            android:layout_marginStart="8dp"
            android:layout_weight="1"
            android:text="Pengaturan"
            android:textColor="#F8FAFC"
            android:textSize="17sp"
            android:textStyle="bold" />

        <TextView
            android:id="@+id/btnClearSelectedApps"
            android:layout_width="40dp"
            android:layout_height="40dp"
            android:background="?android:attr/selectableItemBackgroundBorderless"
            android:gravity="center"
            android:rotation="45"
            android:text="+"
            android:textColor="#E2E8F0"
            android:textSize="24sp"
            android:visibility="gone" />
    </LinearLayout>

    <!-- MAIN CONTENT FRAME -->
    <FrameLayout
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1">

        <!-- 1. TACTICAL HUD HOME DASHBOARD -->
        <ScrollView
            android:id="@+id/layoutUtama"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:fillViewport="true"
            android:scrollbars="none">

            <LinearLayout
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:orientation="vertical"
                android:paddingHorizontal="12dp"
                android:paddingTop="8dp"
                android:paddingBottom="14dp">

                <!-- HERO CONNECTION REACTOR CARD -->
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginBottom="10dp"
                    android:background="@drawable/bg_card"
                    android:gravity="center"
                    android:orientation="vertical"
                    android:paddingVertical="14dp"
                    android:paddingHorizontal="12dp">

                    <FrameLayout
                        android:id="@+id/btnConnect"
                        android:layout_width="184dp"
                        android:layout_height="184dp"
                        android:background="@drawable/bg_reactor_offline"
                        android:clickable="true"
                        android:focusable="true">

                        <LinearLayout
                            android:layout_width="match_parent"
                            android:layout_height="match_parent"
                            android:gravity="center"
                            android:orientation="vertical"
                            android:padding="16dp">

                            <TextView
                                android:id="@+id/tvStatusDotLabel"
                                android:layout_width="wrap_content"
                                android:layout_height="wrap_content"
                                android:fontFamily="sans-serif-black"
                                android:letterSpacing="0.06"
                                android:text="CONNECT"
                                android:textColor="#F8FAFC"
                                android:textSize="18sp" />

                            <TextView
                                android:id="@+id/tvSessionTimer"
                                android:layout_width="wrap_content"
                                android:layout_height="wrap_content"
                                android:layout_marginTop="2dp"
                                android:fontFamily="monospace"
                                android:text="00:00:00"
                                android:textColor="#CBD5E1"
                                android:textSize="13sp" />

                            <TextView
                                android:id="@+id/tvReactorEngine"
                                android:layout_width="wrap_content"
                                android:layout_height="wrap_content"
                                android:layout_marginTop="2dp"
                                android:fontFamily="monospace"
                                android:text="SLOWDNS • TUN"
                                android:textColor="#22D3EE"
                                android:textSize="10sp"
                                android:textStyle="bold" />

                            <ImageView
                                android:layout_width="64dp"
                                android:layout_height="16dp"
                                android:layout_marginTop="5dp"
                                android:src="@drawable/ic_hud_wave" />

                            <TextView
                                android:id="@+id/tvReactorHint"
                                android:layout_width="wrap_content"
                                android:layout_height="wrap_content"
                                android:layout_marginTop="4dp"
                                android:fontFamily="monospace"
                                android:text="TAP TO CONNECT"
                                android:textColor="#94A3B8"
                                android:textSize="9sp" />
                        </LinearLayout>
                    </FrameLayout>

                    <TextView
                        android:id="@+id/tvReactorSpecs"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:layout_marginTop="10dp"
                        android:fontFamily="monospace"
                        android:letterSpacing="0.05"
                        android:text="1 SESSION  •  KCP 512  •  MTU 1400"
                        android:textColor="#94A3B8"
                        android:textSize="10.5sp" />
                </LinearLayout>

                <!-- BENTO ROW 1: DOWNLOAD & PING/JITTER -->
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginBottom="8dp"
                    android:orientation="horizontal">

                    <!-- CARD DOWNLOAD -->
                    <LinearLayout
                        android:layout_width="0dp"
                        android:layout_height="match_parent"
                        android:layout_marginEnd="4dp"
                        android:layout_weight="1"
                        android:background="@drawable/bg_card"
                        android:orientation="vertical"
                        android:padding="12dp">

                        <LinearLayout
                            android:layout_width="match_parent"
                            android:layout_height="wrap_content"
                            android:gravity="center_vertical"
                            android:orientation="horizontal">

                            <TextView
                                android:layout_width="0dp"
                                android:layout_height="wrap_content"
                                android:layout_weight="1"
                                android:fontFamily="monospace"
                                android:text="↓ DOWNLOAD"
                                android:textColor="#94A3B8"
                                android:textSize="10sp"
                                android:textStyle="bold" />

                            <ImageView
                                android:layout_width="36dp"
                                android:layout_height="12dp"
                                android:src="@drawable/ic_hud_wave" />
                        </LinearLayout>

                        <TextView
                            android:id="@+id/tvStatDown"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="4dp"
                            android:fontFamily="monospace"
                            android:text="0 bps"
                            android:textColor="#F8FAFC"
                            android:textSize="18sp"
                            android:textStyle="bold" />

                        <TextView
                            android:id="@+id/tvStatDownPeak"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="2dp"
                            android:fontFamily="monospace"
                            android:text="Peak: 0 bps"
                            android:textColor="#34D399"
                            android:textSize="10sp" />
                    </LinearLayout>

                    <!-- CARD PING / JITTER -->
                    <LinearLayout
                        android:layout_width="0dp"
                        android:layout_height="match_parent"
                        android:layout_marginStart="4dp"
                        android:layout_weight="1"
                        android:background="@drawable/bg_card"
                        android:orientation="vertical"
                        android:padding="12dp">

                        <LinearLayout
                            android:layout_width="match_parent"
                            android:layout_height="wrap_content"
                            android:gravity="center_vertical"
                            android:orientation="horizontal">

                            <TextView
                                android:layout_width="0dp"
                                android:layout_height="wrap_content"
                                android:layout_weight="1"
                                android:fontFamily="monospace"
                                android:text="⚡ PING / JITTER"
                                android:textColor="#94A3B8"
                                android:textSize="10sp"
                                android:textStyle="bold" />

                            <TextView
                                android:id="@+id/tvPingDot"
                                android:layout_width="wrap_content"
                                android:layout_height="wrap_content"
                                android:text="●"
                                android:textColor="#10B981"
                                android:textSize="11sp" />
                        </LinearLayout>

                        <TextView
                            android:id="@+id/tvLivePing"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="4dp"
                            android:fontFamily="monospace"
                            android:text="-- ms"
                            android:textColor="#F8FAFC"
                            android:textSize="18sp"
                            android:textStyle="bold" />

                        <TextView
                            android:id="@+id/tvPingStats"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="2dp"
                            android:fontFamily="monospace"
                            android:text="Avg: -- ms • Jitter: -- ms"
                            android:textColor="#94A3B8"
                            android:textSize="9.5sp" />
                    </LinearLayout>
                </LinearLayout>

                <!-- BENTO ROW 2: ACTIVE PROFILE & TRAFFIC -->
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginBottom="10dp"
                    android:orientation="horizontal">

                    <!-- CARD ACTIVE PROFILE -->
                    <LinearLayout
                        android:id="@+id/btnHomePickProfile"
                        android:layout_width="0dp"
                        android:layout_height="match_parent"
                        android:layout_marginEnd="4dp"
                        android:layout_weight="1"
                        android:background="@drawable/bg_card"
                        android:clickable="true"
                        android:focusable="true"
                        android:orientation="vertical"
                        android:padding="12dp">

                        <LinearLayout
                            android:layout_width="match_parent"
                            android:layout_height="wrap_content"
                            android:gravity="center_vertical"
                            android:orientation="horizontal">

                            <TextView
                                android:layout_width="0dp"
                                android:layout_height="wrap_content"
                                android:layout_weight="1"
                                android:fontFamily="monospace"
                                android:text="ACTIVE PROFILE"
                                android:textColor="#94A3B8"
                                android:textSize="10sp"
                                android:textStyle="bold" />

                            <TextView
                                android:id="@+id/btnHomeEditProfile"
                                android:layout_width="wrap_content"
                                android:layout_height="wrap_content"
                                android:paddingHorizontal="4dp"
                                android:text="⚙"
                                android:textColor="#22D3EE"
                                android:textSize="13sp" />
                        </LinearLayout>

                        <TextView
                            android:id="@+id/tvHomeProfileName"
                            android:layout_width="match_parent"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="4dp"
                            android:ellipsize="end"
                            android:maxLines="1"
                            android:text="Default"
                            android:textColor="#F8FAFC"
                            android:textSize="13.5sp"
                            android:textStyle="bold" />

                        <TextView
                            android:id="@+id/tvActiveProtocolBadge"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="4dp"
                            android:background="@drawable/bg_hud_badge"
                            android:fontFamily="monospace"
                            android:paddingHorizontal="6dp"
                            android:paddingVertical="2dp"
                            android:text="SSH • SlowDNS"
                            android:textColor="#22D3EE"
                            android:textSize="9.5sp" />

                        <TextView
                            android:id="@+id/tvHomeProfileSub"
                            android:layout_width="match_parent"
                            android:layout_height="wrap_content"
                            android:visibility="gone" />
                    </LinearLayout>

                    <!-- CARD TRAFFIC -->
                    <LinearLayout
                        android:layout_width="0dp"
                        android:layout_height="match_parent"
                        android:layout_marginStart="4dp"
                        android:layout_weight="1"
                        android:background="@drawable/bg_card"
                        android:orientation="vertical"
                        android:padding="12dp">

                        <LinearLayout
                            android:layout_width="match_parent"
                            android:layout_height="wrap_content"
                            android:gravity="center_vertical"
                            android:orientation="horizontal">

                            <TextView
                                android:layout_width="0dp"
                                android:layout_height="wrap_content"
                                android:layout_weight="1"
                                android:fontFamily="monospace"
                                android:text="↓↑ TRAFFIC"
                                android:textColor="#94A3B8"
                                android:textSize="10sp"
                                android:textStyle="bold" />

                            <TextView
                                android:id="@+id/tvLocalIp"
                                android:layout_width="wrap_content"
                                android:layout_height="wrap_content"
                                android:fontFamily="monospace"
                                android:text="127.0.0.1"
                                android:textColor="#64748B"
                                android:textSize="9sp" />
                        </LinearLayout>

                        <TextView
                            android:id="@+id/tvSessionBytes"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="5dp"
                            android:fontFamily="monospace"
                            android:text="0.0 MB ↓  0.0 MB ↑"
                            android:textColor="#F8FAFC"
                            android:textSize="12.5sp"
                            android:textStyle="bold" />

                        <TextView
                            android:id="@+id/tvStatUp"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:layout_marginTop="3dp"
                            android:fontFamily="monospace"
                            android:text="↑ 0 bps"
                            android:textColor="#FBBF24"
                            android:textSize="10sp" />

                        <TextView
                            android:id="@+id/tvStatUpPeak"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:visibility="gone" />
                    </LinearLayout>
                </LinearLayout>

                <!-- INLINE SMART TERMINAL LOG CARD -->
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:background="@drawable/bg_card"
                    android:orientation="vertical"
                    android:padding="11dp">

                    <LinearLayout
                        android:layout_width="match_parent"
                        android:layout_height="wrap_content"
                        android:gravity="center_vertical"
                        android:orientation="horizontal">

                        <TextView
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:fontFamily="monospace"
                            android:text="SMART TERMINAL LOG"
                            android:textColor="#E2E8F0"
                            android:textSize="10.5sp"
                            android:textStyle="bold" />

                        <TextView
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:layout_marginStart="6dp"
                            android:fontFamily="monospace"
                            android:text="[COMPACTED]"
                            android:textColor="#10B981"
                            android:textSize="9.5sp"
                            android:textStyle="bold" />

                        <View
                            android:layout_width="0dp"
                            android:layout_height="1dp"
                            android:layout_weight="1" />

                        <TextView
                            android:id="@+id/btnHomeCopyLog"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:background="@drawable/bg_input"
                            android:clickable="true"
                            android:focusable="true"
                            android:fontFamily="monospace"
                            android:paddingHorizontal="8dp"
                            android:paddingVertical="4dp"
                            android:text="COPY"
                            android:textColor="#22D3EE"
                            android:textSize="9.5sp"
                            android:textStyle="bold" />

                        <TextView
                            android:id="@+id/btnHomeCleanLog"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:layout_marginStart="6dp"
                            android:background="@drawable/bg_input"
                            android:clickable="true"
                            android:focusable="true"
                            android:fontFamily="monospace"
                            android:paddingHorizontal="8dp"
                            android:paddingVertical="4dp"
                            android:text="CLEAR"
                            android:textColor="#94A3B8"
                            android:textSize="9.5sp"
                            android:textStyle="bold" />
                    </LinearLayout>

                    <View
                        android:layout_width="match_parent"
                        android:layout_height="1dp"
                        android:layout_marginVertical="8dp"
                        android:background="#1B263B" />

                    <TextView
                        android:id="@+id/tvHomeLogs"
                        android:layout_width="match_parent"
                        android:layout_height="wrap_content"
                        android:fontFamily="monospace"
                        android:lineSpacingExtra="3dp"
                        android:maxLines="8"
                        android:textColor="#CBD5E1"
                        android:textSize="10sp" />

                    <TextView
                        android:id="@+id/tvSpamSuppressed"
                        android:layout_width="match_parent"
                        android:layout_height="wrap_content"
                        android:layout_marginTop="6dp"
                        android:fontFamily="monospace"
                        android:text="0 spam lines suppressed by Smart Log Compactor"
                        android:textColor="#64748B"
                        android:textSize="9.5sp" />
                </LinearLayout>
            </LinearLayout>
        </ScrollView>

        <!-- 2. FULL LOG TERMINAL VIEW -->
        <LinearLayout
            android:id="@+id/layoutLog"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:orientation="vertical"
            android:padding="12dp"
            android:visibility="gone">

            <LinearLayout
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginBottom="8dp"
                android:gravity="center_vertical"
                android:orientation="horizontal">

                <TextView
                    android:id="@+id/tvFullLogSuppressed"
                    android:layout_width="0dp"
                    android:layout_height="wrap_content"
                    android:layout_weight="1"
                    android:fontFamily="monospace"
                    android:text="SMART TERMINAL • 0 SPAM SUPPRESSED"
                    android:textColor="#22D3EE"
                    android:textSize="10.5sp" />

                <Button
                    android:id="@+id/btnCopyLog"
                    android:layout_width="wrap_content"
                    android:layout_height="36dp"
                    android:layout_marginEnd="6dp"
                    android:backgroundTint="#122B3A"
                    android:text="COPY"
                    android:textColor="#22D3EE"
                    android:textSize="11sp" />

                <Button
                    android:id="@+id/btnCleanLog"
                    android:layout_width="wrap_content"
                    android:layout_height="36dp"
                    android:backgroundTint="#1E293B"
                    android:text="CLEAR"
                    android:textColor="#E2E8F0"
                    android:textSize="11sp" />
            </LinearLayout>

            <ScrollView
                android:id="@+id/scrollLog"
                android:layout_width="match_parent"
                android:layout_height="match_parent"
                android:background="@drawable/bg_card"
                android:padding="10dp">

                <TextView
                    android:id="@+id/tvLogs"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:fontFamily="monospace"
                    android:lineSpacingExtra="3dp"
                    android:textColor="#D1D5DB"
                    android:textIsSelectable="true"
                    android:textSize="11sp" />
            </ScrollView>
        </LinearLayout>

{preserved_subpages}
    </FrameLayout>

    <!-- FLOATING 4-TAB TACTICAL BOTTOM DOCK -->
    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="62dp"
        android:layout_marginHorizontal="10dp"
        android:layout_marginBottom="8dp"
        android:background="@drawable/bg_dock_bar"
        android:baselineAligned="false"
        android:orientation="horizontal"
        android:paddingHorizontal="6dp">

        <LinearLayout
            android:id="@+id/navBeranda"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:gravity="center"
            android:orientation="vertical">

            <ImageView
                android:id="@+id/pillBeranda"
                android:layout_width="50dp"
                android:layout_height="26dp"
                android:background="@drawable/bg_nav_pill"
                android:padding="4dp"
                android:src="@drawable/ic_nav_home" />

            <TextView
                android:id="@+id/txtNavBeranda"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="2dp"
                android:text="Home"
                android:textColor="#22D3EE"
                android:textSize="10sp"
                android:textStyle="bold" />
        </LinearLayout>

        <LinearLayout
            android:id="@+id/navProfil"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:gravity="center"
            android:orientation="vertical">

            <ImageView
                android:id="@+id/pillProfil"
                android:layout_width="50dp"
                android:layout_height="26dp"
                android:padding="4dp"
                android:src="@drawable/ic_nav_profiles" />

            <TextView
                android:id="@+id/txtNavProfil"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="2dp"
                android:text="Profiles"
                android:textColor="#94A3B8"
                android:textSize="10sp" />
        </LinearLayout>

        <LinearLayout
            android:id="@+id/navPengaturan"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:gravity="center"
            android:orientation="vertical">

            <ImageView
                android:id="@+id/pillPengaturan"
                android:layout_width="50dp"
                android:layout_height="26dp"
                android:padding="4dp"
                android:src="@drawable/ic_nav_settings" />

            <TextView
                android:id="@+id/txtNavPengaturan"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="2dp"
                android:text="Settings"
                android:textColor="#94A3B8"
                android:textSize="10sp" />
        </LinearLayout>

        <LinearLayout
            android:id="@+id/navLog"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:gravity="center"
            android:orientation="vertical">

            <ImageView
                android:id="@+id/pillLog"
                android:layout_width="50dp"
                android:layout_height="26dp"
                android:padding="4dp"
                android:src="@drawable/ic_nav_terminal" />

            <TextView
                android:id="@+id/txtNavLog"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="2dp"
                android:text="Log Terminal"
                android:textColor="#94A3B8"
                android:textSize="10sp" />
        </LinearLayout>
    </LinearLayout>
</LinearLayout>
'''

with open("app/src/main/res/layout/activity_main.xml", "w", encoding="utf-8") as f:
    f.write(new_activity_main_xml)
print("[OK] activity_main.xml dirombak ke Tactical HUD v2.0")

# 8. Adaptasi MainActivity.kt dengan Tactical HUD Reactor, Session Timer, Ping/Jitter, Inline Log & 4-Tab Dock
ma_path = os.path.join(new_pkg_dir, "MainActivity.kt")
with open(ma_path, "r", encoding="utf-8") as f:
    ma = f.read()

# Ubah tipe btnConnect & btnSaveEditorFab menjadi View agar cocok dengan FrameLayout Reactor & ImageButton Save
ma = ma.replace("private lateinit var btnConnect: FloatingActionButton", "private lateinit var btnConnect: View")
ma = ma.replace("private lateinit var btnSaveEditorFab: FloatingActionButton", "private lateinit var btnSaveEditorFab: View")
ma = ma.replace("private lateinit var tabLayout: TabLayout", "")
ma = ma.replace("tabLayout = findViewById(R.id.tabLayout)", "")
ma = ma.replace("btnConnect.show()", "btnConnect.visibility = View.VISIBLE")
ma = ma.replace("btnConnect.hide()", "")
ma = ma.replace("btnSaveEditorFab.show()", "btnSaveEditorFab.visibility = View.VISIBLE")
ma = ma.replace("btnSaveEditorFab.hide()", "btnSaveEditorFab.visibility = View.GONE")

# Tambahkan variabel timer sesi & total bytes
ma = ma.replace(
    "private var maxUpPeakBps = 0L",
    "private var maxUpPeakBps = 0L\n    private var connectedStartTimeMs = 0L\n    private var sessionRxBytes = 0L\n    private var sessionTxBytes = 0L"
)

# Tambahkan listener navLog, btnHomeCopyLog, btnHomeCleanLog, dan TunnelLogger.onTelemetryUpdated
nav_hook_old = 'navPengaturan.setOnClickListener { switchNav("pengaturan") }'
nav_hook_new = '''navPengaturan.setOnClickListener { switchNav("pengaturan") }
        findViewById<View>(R.id.navLog)?.setOnClickListener { switchNav("log") }
        findViewById<View>(R.id.btnHomeCopyLog)?.setOnClickListener {
            val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("Rynixx Log", TunnelLogger.getPlainLogs()))
            Toast.makeText(this, "Log ringkas disalin", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.btnHomeCleanLog)?.setOnClickListener { TunnelLogger.clear() }
        TunnelLogger.onTelemetryUpdated = { uiHandler.post { updateTelemetryHud() } }'''
ma = ma.replace(nav_hook_old, nav_hook_new, 1)

# Hapus referensi tabLayout listener jika ada
ma = re.sub(r'tabLayout\.addOnTabSelectedListener\(object\s*:\s*TabLayout\.OnTabSelectedListener\s*\{.*?\}\)', '', ma, flags=re.DOTALL)

# Update switchNav untuk mendukung 4 tab dock (Home, Profiles, Settings, Log Terminal)
old_sw_reset = '''        pillBeranda.background = null
        pillProfil.background = null
        pillPengaturan.background = null
        txtNavBeranda.setTextColor(Color.parseColor("#9CA3AF"))
        txtNavProfil.setTextColor(Color.parseColor("#9CA3AF"))
        txtNavPengaturan.setTextColor(Color.parseColor("#9CA3AF"))'''
new_sw_reset = '''        pillBeranda.background = null
        pillProfil.background = null
        pillPengaturan.background = null
        findViewById<View>(R.id.pillLog)?.background = null
        txtNavBeranda.setTextColor(Color.parseColor("#94A3B8"))
        txtNavProfil.setTextColor(Color.parseColor("#94A3B8"))
        txtNavPengaturan.setTextColor(Color.parseColor("#94A3B8"))
        findViewById<TextView>(R.id.txtNavLog)?.setTextColor(Color.parseColor("#94A3B8"))'''
ma = ma.replace(old_sw_reset, new_sw_reset, 1)

old_beranda_case = '''            "beranda" -> {
                topBarMain.visibility = View.VISIBLE
                topBarSettings.visibility = View.GONE
                ivBrandLogo.visibility = View.VISIBLE
                tvTopTitle.text = "Rynixx"
                tvTopTitle.setTextColor(Color.parseColor("#F8FAFC"))
                tvHeaderStatus.visibility = View.VISIBLE
                tabLayout.visibility = View.VISIBLE
                btnConnect.show()
                if (tabLayout.selectedTabPosition == 0) {
                    layoutUtama.visibility = View.VISIBLE
                } else {
                    layoutLog.visibility = View.VISIBLE
                }
                pillBeranda.setBackgroundResource(R.drawable.bg_nav_pill)
                txtNavBeranda.setTextColor(Color.parseColor("#E5E7EB"))
                refreshActiveProfileHomeCard()
                refreshAllSettingsLabels()
            }'''
new_beranda_case = '''            "beranda" -> {
                topBarMain.visibility = View.VISIBLE
                topBarSettings.visibility = View.GONE
                ivBrandLogo.visibility = View.VISIBLE
                findViewById<View>(R.id.tvVersionBadge)?.visibility = View.VISIBLE
                tvTopTitle.text = "RYNIXX"
                tvTopTitle.setTextColor(Color.parseColor("#F8FAFC"))
                tvHeaderStatus.visibility = View.VISIBLE
                layoutUtama.visibility = View.VISIBLE
                pillBeranda.setBackgroundResource(R.drawable.bg_nav_pill)
                txtNavBeranda.setTextColor(Color.parseColor("#22D3EE"))
                refreshActiveProfileHomeCard()
                refreshAllSettingsLabels()
                updateTelemetryHud()
            }
            "log" -> {
                topBarMain.visibility = View.VISIBLE
                topBarSettings.visibility = View.GONE
                ivBrandLogo.visibility = View.GONE
                findViewById<View>(R.id.tvVersionBadge)?.visibility = View.GONE
                tvTopTitle.text = "LOG TERMINAL"
                tvTopTitle.setTextColor(Color.parseColor("#F8FAFC"))
                tvHeaderStatus.visibility = View.VISIBLE
                layoutLog.visibility = View.VISIBLE
                findViewById<View>(R.id.pillLog)?.setBackgroundResource(R.drawable.bg_nav_pill)
                findViewById<TextView>(R.id.txtNavLog)?.setTextColor(Color.parseColor("#22D3EE"))
                renderLogsNow()
            }'''
ma = ma.replace(old_beranda_case, new_beranda_case, 1)
ma = ma.replace("tabLayout.visibility = View.GONE", "")
ma = ma.replace("tabLayout.visibility = View.VISIBLE", "")
ma = ma.replace('txtNavProfil.setTextColor(Color.parseColor("#E5E7EB"))', 'txtNavProfil.setTextColor(Color.parseColor("#22D3EE"))')
ma = ma.replace('txtNavPengaturan.setTextColor(Color.parseColor("#E5E7EB"))', 'txtNavPengaturan.setTextColor(Color.parseColor("#22D3EE"))')

# Sembunyikan tvVersionBadge di halaman non-beranda
ma = ma.replace('ivBrandLogo.visibility = View.GONE', 'ivBrandLogo.visibility = View.GONE; findViewById<View>(R.id.tvVersionBadge)?.visibility = View.GONE')

# Update renderLogsNow() agar merender baik tvLogs (Full Terminal) maupun tvHomeLogs + tvSpamSuppressed (Home Inline Card)
old_render_logs = 'tvLogs.text = Html.fromHtml(TunnelLogger.getHtmlLogs(), Html.FROM_HTML_MODE_LEGACY)'
new_render_logs = '''val fullHtml = Html.fromHtml(TunnelLogger.getHtmlLogs(150), Html.FROM_HTML_MODE_LEGACY)
        tvLogs.text = fullHtml
        val compactHtml = Html.fromHtml(TunnelLogger.getHtmlLogs(8), Html.FROM_HTML_MODE_LEGACY)
        findViewById<TextView>(R.id.tvHomeLogs)?.text = compactHtml
        val sup = TunnelLogger.suppressedCount
        findViewById<TextView>(R.id.tvSpamSuppressed)?.text = "$sup spam lines suppressed by Smart Log Compactor"
        findViewById<TextView>(R.id.tvFullLogSuppressed)?.text = "SMART TERMINAL • $sup SPAM SUPPRESSED"'''
ma = ma.replace(old_render_logs, new_render_logs, 1)

# Update updateButtonState() & startRealTrafficMonitor() + tambahkan updateTelemetryHud()
old_update_btn_tail = re.search(r'private fun updateButtonState\(\).*', ma, flags=re.DOTALL).group(0)
new_update_btn_tail = '''private fun updateTelemetryHud() {
        val pPrefs = getSharedPreferences("app_settings", MODE_PRIVATE)
        val sdSess = pPrefs.getInt("slowdns_sessions", 1)
        val sdWin = pPrefs.getInt("slowdns_kcp_window", 512)
        val vpnMtu = pPrefs.getInt("vpn_mtu", 1400)
        findViewById<TextView>(R.id.tvReactorSpecs)?.text = "$sdSess SESSION  •  KCP $sdWin  •  MTU $vpnMtu"

        val active = getActiveProfile()
        val proto = active?.optString("protocol", "SSH") ?: "SSH"
        val meth = active?.optString("method", "SlowDNS") ?: "SlowDNS"
        findViewById<TextView>(R.id.tvReactorEngine)?.text = "$proto • $meth".uppercase()

        val lastP = TunnelLogger.lastPingMs
        val tvLivePing = findViewById<TextView>(R.id.tvLivePing)
        val tvPingStats = findViewById<TextView>(R.id.tvPingStats)
        val tvPingDot = findViewById<TextView>(R.id.tvPingDot)
        if (lastP > 0L) {
            tvLivePing?.text = "$lastP ms"
            val jStr = String.format("%.1f", TunnelLogger.jitterMs)
            tvPingStats?.text = "Avg: ${TunnelLogger.avgPingMs} ms • Jitter: $jStr ms"
            val dotColor = when {
                lastP < 250L -> "#10B981"
                lastP < 550L -> "#FBBF24"
                else -> "#F87171"
            }
            tvPingDot?.setTextColor(Color.parseColor(dotColor))
            if (TunnelVpnService.connectionState == TunnelVpnService.STATE_CONNECTED) {
                tvHeaderStatus.text = "● CONNECTED • ${lastP}ms"
            }
        } else {
            tvLivePing?.text = "-- ms"
            tvPingStats?.text = "Avg: -- ms • Jitter: -- ms"
            tvPingDot?.setTextColor(Color.parseColor("#64748B"))
        }
    }

    private fun updateButtonState() {
        val tvHint = findViewById<TextView>(R.id.tvReactorHint)
        val tvTimer = findViewById<TextView>(R.id.tvSessionTimer)
        when (TunnelVpnService.connectionState) {
            TunnelVpnService.STATE_CONNECTED -> {
                btnConnect.setBackgroundResource(R.drawable.bg_reactor_connected)
                tvStatusDotLabel.text = "CONNECTED"
                tvStatusDotLabel.setTextColor(Color.parseColor("#F8FAFC"))
                tvHint?.text = "TAP TO DISCONNECT"
                tvHint?.setTextColor(Color.parseColor("#34D399"))
                val pTxt = if (TunnelLogger.lastPingMs > 0L) " • ${TunnelLogger.lastPingMs}ms" else ""
                tvHeaderStatus.text = "● CONNECTED$pTxt"
                tvHeaderStatus.setTextColor(Color.parseColor("#10B981"))
                tvHeaderStatus.setBackgroundResource(R.drawable.bg_pill_online)

                if (connectedStartTimeMs == 0L) connectedStartTimeMs = System.currentTimeMillis()
                if (!isTrafficMonitorActive) {
                    isTrafficMonitorActive = true
                    startRealTrafficMonitor()
                }
            }
            TunnelVpnService.STATE_CONNECTING -> {
                btnConnect.setBackgroundResource(R.drawable.bg_reactor_connecting)
                tvStatusDotLabel.text = "LINKING..."
                tvStatusDotLabel.setTextColor(Color.parseColor("#FBBF24"))
                tvHint?.text = "TAP TO CANCEL"
                tvHint?.setTextColor(Color.parseColor("#FBBF24"))
                tvHeaderStatus.text = "● CONNECTING"
                tvHeaderStatus.setTextColor(Color.parseColor("#FBBF24"))
                tvHeaderStatus.setBackgroundResource(R.drawable.bg_pill_offline)
                isTrafficMonitorActive = false
            }
            else -> {
                btnConnect.setBackgroundResource(R.drawable.bg_reactor_offline)
                tvStatusDotLabel.text = "CONNECT"
                tvStatusDotLabel.setTextColor(Color.parseColor("#F8FAFC"))
                tvHint?.text = "TAP TO CONNECT"
                tvHint?.setTextColor(Color.parseColor("#94A3B8"))
                tvHeaderStatus.text = "● OFFLINE"
                tvHeaderStatus.setTextColor(Color.parseColor("#94A3B8"))
                tvHeaderStatus.setBackgroundResource(R.drawable.bg_pill_offline)

                isTrafficMonitorActive = false
                connectedStartTimeMs = 0L
                sessionRxBytes = 0L
                sessionTxBytes = 0L
                tvTimer?.text = "00:00:00"
                tvStatDown.text = "0 bps"
                tvStatUp.text = "↑ 0 bps"
                tvStatDownPeak.text = "Peak: 0 bps"
                findViewById<TextView>(R.id.tvSessionBytes)?.text = "0.0 MB ↓  0.0 MB ↑"
                maxDownPeakBps = 0L
                maxUpPeakBps = 0L
            }
        }
        updateTelemetryHud()
    }

    private fun startRealTrafficMonitor() {
        val uid = Process.myUid()
        lastRxBytes = TrafficStats.getUidRxBytes(uid).coerceAtLeast(0L)
        lastTxBytes = TrafficStats.getUidTxBytes(uid).coerceAtLeast(0L)
        lastSampleTime = System.currentTimeMillis()

        uiHandler.post(object : Runnable {
            override fun run() {
                if (!isTrafficMonitorActive) return
                val now = System.currentTimeMillis()
                val elapsedMs = (now - lastSampleTime).coerceAtLeast(1L)
                val curRx = TrafficStats.getUidRxBytes(uid).coerceAtLeast(0L)
                val curTx = TrafficStats.getUidTxBytes(uid).coerceAtLeast(0L)

                val deltaRxBytes = (curRx - lastRxBytes).coerceAtLeast(0L)
                val deltaTxBytes = (curTx - lastTxBytes).coerceAtLeast(0L)
                sessionRxBytes += deltaRxBytes
                sessionTxBytes += deltaTxBytes

                val downBps = (deltaRxBytes * 8L * 1000L) / elapsedMs
                val upBps = (deltaTxBytes * 8L * 1000L) / elapsedMs

                lastRxBytes = curRx
                lastTxBytes = curTx
                lastSampleTime = now

                if (downBps > maxDownPeakBps) maxDownPeakBps = downBps
                if (upBps > maxUpPeakBps) maxUpPeakBps = upBps

                tvStatDown.text = formatBps(downBps)
                tvStatUp.text = "↑ ${formatBps(upBps)}"
                tvStatDownPeak.text = "Peak: ${formatBps(maxDownPeakBps)}"
                findViewById<TextView>(R.id.tvSessionBytes)?.text = "${formatBytesShort(sessionRxBytes)} ↓  ${formatBytesShort(sessionTxBytes)} ↑"

                if (connectedStartTimeMs > 0L) {
                    val sec = ((now - connectedStartTimeMs) / 1000L).coerceAtLeast(0L)
                    val hh = sec / 3600L
                    val mm = (sec % 3600L) / 60L
                    val ss = sec % 60L
                    findViewById<TextView>(R.id.tvSessionTimer)?.text = String.format("%02d:%02d:%02d", hh, mm, ss)
                }

                uiHandler.postDelayed(this, 1000)
            }
        })
    }

    private fun formatBytesShort(bytes: Long): String {
        return when {
            bytes >= 1_073_741_824L -> String.format("%.2f GB", bytes / 1_073_741_824.0)
            bytes >= 1_048_576L -> String.format("%.1f MB", bytes / 1_048_576.0)
            bytes >= 1024L -> String.format("%.0f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }

    private fun formatBps(bits: Long): String {
        return when {
            bits >= 1_000_000L -> String.format("%.2f Mbps", bits / 1_000_000.0)
            bits >= 1_000L -> String.format("%.1f kbps", bits / 1_000.0)
            else -> "$bits bps"
        }
    }
}'''
ma = ma.replace(old_update_btn_tail, new_update_btn_tail)

with open(ma_path, "w", encoding="utf-8") as f:
    f.write(ma)
print("[OK] MainActivity.kt updated untuk Rynixx v2.0 Tactical HUD")

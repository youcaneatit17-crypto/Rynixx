package com.rynixx.vpn

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.animation.ObjectAnimator
import android.os.Bundle
import android.os.PowerManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.text.Editable
import android.text.Html
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.tabs.TabLayout
import org.json.JSONArray
import org.json.JSONObject
import java.net.NetworkInterface
import java.util.Collections

data class AppEntry(
    val name: String,
    val pkg: String,
    val icon: Drawable,
    val isSystem: Boolean
)

class MainActivity : AppCompatActivity() {

    private lateinit var etEditProfileName: EditText
    private lateinit var spDnsType: Spinner
    private lateinit var etDns: EditText
    private lateinit var etNs: EditText
    private lateinit var etPubkey: EditText
    private lateinit var etSshHostPort: EditText
    private lateinit var etSshUser: EditText
    private lateinit var etSshPass: EditText
    private lateinit var etUdpgw: EditText
    private var v2SlowDns = false
    private lateinit var btnMethodPayload: Button
    private lateinit var btnMethodTls: Button
    private lateinit var btnMethodSlowDns: Button
    private lateinit var btnMethodDirect: Button
    private lateinit var cardPayloadSection: LinearLayout
    private lateinit var cardTlsSection: LinearLayout
    private lateinit var cardSlowDnsSection: LinearLayout
    private lateinit var etCustomPayload: EditText
    private lateinit var etRemoteProxy: EditText
    private lateinit var etTlsSni: EditText

    private lateinit var btnConnect: View
    private lateinit var btnSaveEditorFab: View
    private lateinit var btnCleanLog: View
    private lateinit var tvLogs: TextView
    private lateinit var tvHeaderStatus: TextView
    private lateinit var tvActiveProtocolBadge: TextView
    private lateinit var tvStatDown: TextView
    private lateinit var tvStatDownPeak: TextView
    private lateinit var tvStatUp: TextView
    private lateinit var tvStatUpPeak: TextView
    private lateinit var tvStatusDotLabel: TextView
    private lateinit var tvLocalIp: TextView
    private lateinit var tvHomeProfileName: TextView
    private lateinit var tvHomeProfileSub: TextView
    private lateinit var ivBrandLogo: ImageView

    private lateinit var topBarMain: LinearLayout
    private lateinit var topBarSettings: LinearLayout
    private lateinit var btnBackFromEditor: ImageButton
    private lateinit var btnBackFromSettings: ImageButton
    private lateinit var btnClearSelectedApps: TextView
    private lateinit var btnAddProfileMenu: TextView
    private lateinit var tvTopTitle: TextView
    private lateinit var tvSettingsSubTitle: TextView

    private lateinit var layoutUtama: android.view.ViewGroup
    private lateinit var layoutLog: LinearLayout
    private lateinit var layoutProfil: ScrollView
    private lateinit var layoutProfileEditor: ScrollView
    private lateinit var layoutSettingsMenu: ScrollView
    private lateinit var layoutSettingsAutoPing: ScrollView
    private lateinit var layoutSettingsVpnBehavior: ScrollView
    private lateinit var layoutSettingsTunnelCore: ScrollView
    private lateinit var layoutSettingsSlowDns: ScrollView
    private lateinit var layoutPengaturan: LinearLayout
    private lateinit var scrollLog: ScrollView
    

    private lateinit var navBeranda: LinearLayout
    private lateinit var navProfil: LinearLayout
    private lateinit var navPengaturan: LinearLayout
    private lateinit var pillBeranda: ImageView
    private lateinit var pillProfil: ImageView
    private lateinit var pillPengaturan: ImageView
    private lateinit var txtNavBeranda: TextView
    private lateinit var txtNavProfil: TextView
    private lateinit var txtNavPengaturan: TextView

    private lateinit var profilesContainer: LinearLayout

    // Auto Ping Settings Views
    private lateinit var btnPingModeOff: Button
    private lateinit var btnPingModeKeepAlive: Button
    private lateinit var btnPingModeReset: Button
    private lateinit var btnPingModeAgresif: Button
    private lateinit var tvPingModeBanner: TextView
    private lateinit var valPingMethod: TextView
    private lateinit var lblPingTarget: TextView
    private lateinit var valPingTarget: TextView
    private lateinit var valPingInterval: TextView
    private lateinit var valPingTimeout: TextView
    private lateinit var valPingThreshold: TextView
    private lateinit var tvMenuAutoPingDesc: TextView

    // VPN Behavior & Tunnel Core Views
    private lateinit var swAutoReconnect: Switch
    private lateinit var valVpnDns: TextView
    private lateinit var valVpnMtu: TextView
    private lateinit var valVpnSplitSub: TextView
    private lateinit var valSshKeepalive: TextView
    private lateinit var valConnectTimeout: TextView
    private lateinit var valDefaultUdpgw: TextView

    // Split Tunnel Views
    private lateinit var tvMenuSplitDesc: TextView
    private lateinit var tvSplitModeDesc: TextView
    private lateinit var tvSelectedAppsCount: TextView
    private lateinit var btnFilterUserApps: Button
    private lateinit var btnFilterAllApps: Button
    private lateinit var etSearchApps: EditText
    private lateinit var lvInstalledApps: ListView

    private val dnsTypes = arrayOf("NULL", "AUTO", "TXT", "SVCB", "HTTPS", "DNSKEY")
    private val uiHandler = Handler(Looper.getMainLooper())
    private var logRenderPending = false
    private var currentNav = "beranda"

    private var editingProfileId: String? = null
    private var editorProtocol = "SSH"
    private var v2JsonMode = false
    private var v2Proto = "vmess"
    private var v2Net = "ws"
    private var v2Tls = false
    private var v2Alpn = ""
    private var v2Fp = "chrome"
    private var v2AllowInsecure = true
    private var editorMethod = "SlowDNS"
    private var usePayloadFlag = false
    private var useTlsFlag = false
    private var useSlowDnsFlag = true

    private var isTrafficMonitorActive = false
    private var lastRxBytes = 0L
    private var lastTxBytes = 0L
    private var lastSampleTime = 0L
    private var maxDownPeakBps = 0L
    private var maxUpPeakBps = 0L
    private var connectedStartTimeMs = 0L
    private var sessionRxBytes = 0L
    private var sessionTxBytes = 0L

    private var allInstalledApps: List<AppEntry> = emptyList()
    private var filteredApps: List<AppEntry> = emptyList()
    private var showSystemApps = false
    private var appsLoaded = false

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            startTunnelService()
        } else {
            TunnelLogger.log("Izin VPN ditolak pengguna.", "#EF5350")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bindViews()
        setupDnsSpinner()
        setupCollapsibleCards()
        setupSettingsInteractions()
        migrateLegacyConfigIfNeeded()
        refreshActiveProfileHomeCard()
        renderProfilesList()
        refreshAllSettingsLabels()
        updateButtonState()
        renderLogsNow()
        getMobileInterfaceIp()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when (currentNav) {
                    "editor" -> switchNav("profil")
                    "settings_autoping", "settings_vpn", "settings_tunnel", "settings_slowdns", "settings_apps", "settings_guide" -> switchNav("pengaturan")
                    "profil", "pengaturan" -> switchNav("beranda")
                    else -> finish()
                }
            }
        })

        navBeranda.setOnClickListener { switchNav("beranda") }
        navProfil.setOnClickListener { switchNav("profil") }
        navPengaturan.setOnClickListener { switchNav("pengaturan") }
        findViewById<View>(R.id.navLog)?.setOnClickListener { switchNav("log") }
        findViewById<View>(R.id.btnHomeCopyLog)?.setOnClickListener {
            val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("Rynixx Log", TunnelLogger.getPlainLogs()))
            Toast.makeText(this, "Log ringkas disalin", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.btnHomeCleanLog)?.setOnClickListener { TunnelLogger.clear() }

        val terminalDrawer = findViewById<LinearLayout>(R.id.terminalDrawer)
        findViewById<View>(R.id.btnOpenTerminalDrawer)?.setOnClickListener {
            terminalDrawer?.apply {
                visibility = View.VISIBLE
                translationY = 600f
                animate().translationY(0f).setDuration(240L).start()
            }
        }
        val hideDrawer = {
            terminalDrawer?.animate()?.translationY(600f)?.setDuration(200L)?.withEndAction {
                terminalDrawer.visibility = View.GONE
            }?.start()
        }
        findViewById<View>(R.id.btnCloseTerminalDrawer)?.setOnClickListener { hideDrawer() }
        findViewById<View>(R.id.btnDrawerDone)?.setOnClickListener { hideDrawer() }
        TunnelLogger.onTelemetryUpdated = { uiHandler.post { updateTelemetryHud() } }

        btnBackFromEditor.setOnClickListener { switchNav("profil") }
        findViewById<View>(R.id.menuItemSlowDns)?.setOnClickListener { switchNav("settings_slowdns") }; findViewById<Switch>(R.id.swSdMultiLogin)?.setOnCheckedChangeListener { _, b -> getSharedPreferences("app_settings", MODE_PRIVATE).edit().putBoolean("slowdns_multi_login", b).apply(); refreshAllSettingsLabels() }; findViewById<Switch>(R.id.swSdAutoCal)?.setOnCheckedChangeListener { _, b -> getSharedPreferences("app_settings", MODE_PRIVATE).edit().putBoolean("slowdns_auto_calibrate", b).apply(); refreshAllSettingsLabels() }; findViewById<View>(R.id.sdRowSession)?.setOnClickListener { val p = getSharedPreferences("app_settings", MODE_PRIVATE); val inp = EditText(this).apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER; setText(p.getInt("slowdns_sessions", 1).toString()) }; AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Session (1 - 16)").setView(inp).setPositiveButton("Simpan") { _, _ -> p.edit().putInt("slowdns_sessions", (inp.text.toString().toIntOrNull() ?: 1).coerceIn(1, 16)).apply(); refreshAllSettingsLabels() }.setNegativeButton("Batal", null).showStyled() }; findViewById<View>(R.id.sdRowKcpWindow)?.setOnClickListener { val p = getSharedPreferences("app_settings", MODE_PRIVATE); val inp = EditText(this).apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER; setText(p.getInt("slowdns_kcp_window", 512).toString()) }; AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("KCP Window (1 - 65535)").setView(inp).setPositiveButton("Simpan") { _, _ -> p.edit().putInt("slowdns_kcp_window", (inp.text.toString().toIntOrNull() ?: 512).coerceIn(1, 65535)).apply(); refreshAllSettingsLabels() }.setNegativeButton("Batal", null).showStyled() }; findViewById<View>(R.id.sdRowPollLimit)?.setOnClickListener { val p = getSharedPreferences("app_settings", MODE_PRIVATE); val inp = EditText(this).apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER; setText(p.getInt("slowdns_poll_limit", 128).toString()) }; AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Poll Limit (1 - 4096)").setView(inp).setPositiveButton("Simpan") { _, _ -> p.edit().putInt("slowdns_poll_limit", (inp.text.toString().toIntOrNull() ?: 128).coerceIn(1, 4096)).apply(); refreshAllSettingsLabels() }.setNegativeButton("Batal", null).showStyled() }; findViewById<View>(R.id.sdRowQname)?.setOnClickListener { val p = getSharedPreferences("app_settings", MODE_PRIVATE); val cur = p.getInt("slowdns_qname_limit", 0); val inp = EditText(this).apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER; hint = "0 = Bawaan (120 - 255)"; if (cur > 0) setText(cur.toString()) }; AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Batas QNAME (0 = Bawaan, 120 - 255)").setView(inp).setPositiveButton("Simpan") { _, _ -> val r = inp.text.toString().trim().toIntOrNull() ?: 0; p.edit().putInt("slowdns_qname_limit", if (r <= 0) 0 else r.coerceIn(120, 255)).apply(); refreshAllSettingsLabels() }.setNeutralButton("Bawaan") { _, _ -> p.edit().putInt("slowdns_qname_limit", 0).apply(); refreshAllSettingsLabels() }.setNegativeButton("Batal", null).showStyled() }; findViewById<View>(R.id.sdRowEdns0)?.setOnClickListener { val p = getSharedPreferences("app_settings", MODE_PRIVATE); val cur = p.getInt("slowdns_edns0_limit", 0); val inp = EditText(this).apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER; hint = "0 = Bawaan (512 - 65507)"; if (cur > 0) setText(cur.toString()) }; AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Batas EDNS0 (0 = Bawaan, 512 - 65507)").setView(inp).setPositiveButton("Simpan") { _, _ -> val r = inp.text.toString().trim().toIntOrNull() ?: 0; p.edit().putInt("slowdns_edns0_limit", if (r <= 0) 0 else r.coerceIn(512, 65507)).apply(); refreshAllSettingsLabels() }.setNeutralButton("Bawaan") { _, _ -> p.edit().putInt("slowdns_edns0_limit", 0).apply(); refreshAllSettingsLabels() }.setNegativeButton("Batal", null).showStyled() };
        listOf(
            Triple(R.id.hdrCatTunnel, R.id.bodyCatTunnel, R.id.arrowCatTunnel),
            Triple(R.id.hdrCatNetwork, R.id.bodyCatNetwork, R.id.arrowCatNetwork),
            Triple(R.id.hdrCatHelp, R.id.bodyCatHelp, R.id.arrowCatHelp)
        ).forEach { (hdrId, bodyId, arrowId) ->
            findViewById<View>(hdrId)?.setOnClickListener {
                val body = findViewById<View>(bodyId) ?: return@setOnClickListener
                val arrow = findViewById<TextView>(arrowId)
                val show = body.visibility != View.VISIBLE
                body.visibility = if (show) View.VISIBLE else View.GONE
                arrow?.text = if (show) "⌃" else "⌄"
            }
        }
        btnBackFromSettings.setOnClickListener {
            when (currentNav) {
                "settings_autoping", "settings_vpn", "settings_tunnel", "settings_slowdns", "settings_apps", "settings_guide" -> switchNav("pengaturan")
                else -> switchNav("beranda")
            }
        }
        btnAddProfileMenu.setOnClickListener { showAddProtocolPopup(it) }

        findViewById<View>(R.id.btnHomePickProfile).setOnClickListener { showQuickProfileSelector() }
        findViewById<TextView>(R.id.btnHomeEditProfile).setOnClickListener {
            val active = getActiveProfile()
            if (active != null) { if (active.optString("protocol").equals("V2Ray", true)) openV2RayEditor(active) else openProfileEditor(active) } else switchNav("profil")
        }
        
        btnMethodPayload.setOnClickListener {
            usePayloadFlag = !usePayloadFlag
            if (usePayloadFlag) useSlowDnsFlag = false
            syncEditorMethodString()
            updateEditorChips()
        }
        btnMethodTls.setOnClickListener {
            useTlsFlag = !useTlsFlag
            if (useTlsFlag) useSlowDnsFlag = false
            syncEditorMethodString()
            updateEditorChips()
        }
        btnMethodSlowDns.setOnClickListener {
            useSlowDnsFlag = !useSlowDnsFlag
            if (useSlowDnsFlag) { usePayloadFlag = false; useTlsFlag = false }
            syncEditorMethodString()
            updateEditorChips()
        }
        btnMethodDirect.setOnClickListener {
            useSlowDnsFlag = false
            usePayloadFlag = false
            useTlsFlag = false
            syncEditorMethodString()
            updateEditorChips()
        }

        btnSaveEditorFab.setOnClickListener { saveEditorProfile() }

        

        TunnelVpnService.onStateChanged = {
            uiHandler.post { updateButtonState() }
        }

        TunnelLogger.onLogUpdated = {
            uiHandler.post {
                updateButtonState()
                if (!logRenderPending) {
                    logRenderPending = true
                    uiHandler.postDelayed({
                        logRenderPending = false
                        renderLogsNow()
                    }, 180)
                }
            }
        }

        btnConnect.setOnClickListener {
            if (TunnelVpnService.connectionState != TunnelVpnService.STATE_DISCONNECTED) {
                TunnelVpnService.shouldKeepRunning = false
                TunnelVpnService.updateState(TunnelVpnService.STATE_DISCONNECTED)
                updateButtonState()
                val stopIntent = Intent(this, TunnelVpnService::class.java).apply {
                    action = TunnelVpnService.ACTION_STOP
                }
                startService(stopIntent)
            } else {
                val active = getActiveProfile()
                if (active == null) {
                    Toast.makeText(this, "Buat atau pilih profil dulu", Toast.LENGTH_SHORT).show()
                    switchNav("profil")
                    return@setOnClickListener
                }
                switchNav("beranda")
                prepareAndStartVpn()
            }
        }

        findViewById<View>(R.id.btnCopyLog)?.setOnClickListener { val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager; cb.setPrimaryClip(android.content.ClipData.newPlainText("Rynixx Log", TunnelLogger.getPlainLogs())); Toast.makeText(this, "Log disalin", Toast.LENGTH_SHORT).show() }
        btnCleanLog.setOnClickListener {
            TunnelLogger.clear()
            tvLogs.text = ""
        }

    }


    private var reactorPulseAnimator: android.animation.ObjectAnimator? = null


    private fun applyGoogleSansToTree(view: View?) {
        view ?: return
        val interReg = try { androidx.core.content.res.ResourcesCompat.getFont(this@MainActivity, R.font.inter_regular) } catch (_: Exception) { null } ?: return
        val interMed = try { androidx.core.content.res.ResourcesCompat.getFont(this@MainActivity, R.font.inter_medium) } catch (_: Exception) { interReg }
        val interLight = try { androidx.core.content.res.ResourcesCompat.getFont(this@MainActivity, R.font.inter_light) } catch (_: Exception) { interReg }
        val jbMono = try { androidx.core.content.res.ResourcesCompat.getFont(this@MainActivity, R.font.jetbrains_mono_regular) } catch (_: Exception) { interReg }
        val jbMonoMed = try { androidx.core.content.res.ResourcesCompat.getFont(this@MainActivity, R.font.jetbrains_mono_medium) } catch (_: Exception) { jbMono }

        val monoIds = setOf(
            R.id.tvLocalIp, R.id.tvStatusDotLabel, R.id.tvActiveProtocolBadge, R.id.tvReactorEngine,
            R.id.tvReactorSpecs, R.id.tvHomeProfileSub,
            R.id.tvStatDownPeak, R.id.tvPingStats, R.id.tvStatUp, R.id.tvStatUpPeak,
            R.id.tvLogContent, R.id.tvHomeLogs, R.id.tvConsolePeek, R.id.tvConsoleLogsBadge, R.id.tvSpamSuppressed,
            R.id.btnHomeCopyLog, R.id.btnHomeCleanLog, R.id.btnDrawerDone, R.id.btnCopyLog, R.id.btnClearLog,
            R.id.tvMenuSlowDnsDesc, R.id.tvMenuAutoPingDesc, R.id.tvMenuSplitDesc, R.id.tvMenuBatteryDesc,
            R.id.valPingMethod, R.id.valPingTarget, R.id.valPingInterval, R.id.valPingTimeout, R.id.valPingThreshold,
            R.id.valVpnDns, R.id.valVpnMtu, R.id.valVpnSplitSub, R.id.valSshKeepalive, R.id.valConnectTimeout, R.id.valDefaultUdpgw,
            R.id.tvSdSessionVal, R.id.tvSdKcpWindowVal, R.id.tvSdPollLimitVal, R.id.tvSdQnameVal, R.id.tvSdEdns0Val,
            R.id.tvSplitModeDesc, R.id.tvSelectedAppsCount, R.id.tvJsonLineNumbers
        )

        val monoMedIds = setOf(
            R.id.tvHomeProfileName, R.id.tvStatDown, R.id.tvLivePing, R.id.tvSessionBytes
        )

        val interMedIds = setOf(
            R.id.tvTopTitle, R.id.tvSettingsSubTitle, R.id.tvReactorHint,
            R.id.txtNavBeranda, R.id.txtNavProfil, R.id.txtNavPengaturan, R.id.txtNavLog
        )

        val interEditIds = setOf(
            R.id.etEditProfileName, R.id.etSearchApps
        )

        fun walk(v: View?) {
            v ?: return
            if (v is TextView) {
                val txt = v.text?.toString()?.trim() ?: ""
                val isSectionHeader = txt in setOf("SESSION & TUNNEL", "NETWORK & SYSTEM", "HELP", "SMART TERMINAL")
                val isPackageName = txt.contains(".") && !txt.contains(" ") && txt.firstOrNull()?.isLowerCase() == true
                val isMonoValue = v.id in monoIds || isPackageName ||
                    txt in setOf("STANDBY", "CONNECTED", "CONNECTING", "DISCONNECTING", "DOWN", "LATENCY", "DATA", "LOGS ↑", "SSH", "V2RAY", "SLOWDNS", "compacted") ||
                    txt.startsWith("[") || txt.startsWith("> [") || txt.startsWith("peak ") || txt.startsWith("jit ") ||
                    txt.contains(" · ") || txt.contains(" / ")

                when {
                    v.id == R.id.tvSessionTimer -> v.setTypeface(interLight, Typeface.NORMAL)
                    isSectionHeader || v.id in monoMedIds -> v.setTypeface(jbMonoMed, Typeface.NORMAL)
                    isMonoValue -> v.setTypeface(jbMono, Typeface.NORMAL)
                    v is EditText -> {
                        if (v.id in interEditIds) v.setTypeface(interReg, Typeface.NORMAL)
                        else v.setTypeface(jbMono, Typeface.NORMAL)
                    }
                    v.id in interMedIds || (v.typeface?.style ?: Typeface.NORMAL) == Typeface.BOLD || v.textSize >= resources.displayMetrics.scaledDensity * 14.3f ->
                        v.setTypeface(interMed, Typeface.NORMAL)
                    else -> v.setTypeface(interReg, Typeface.NORMAL)
                }
            } else if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
        }
        walk(view)
    }

    private fun AlertDialog.Builder.showStyled(): AlertDialog {
        val dlg = this.show()
        dlg.window?.decorView?.let { applyGoogleSansToTree(it) }
        return dlg
    }

    private fun setupSmoothMotion() {
        try {
            btnConnect.setOnTouchListener { v, event ->
                when (event.action) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(110L)
                            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(220L)
                            .setInterpolator(android.view.animation.OvershootInterpolator(1.6f)).start()
                    }
                }
                false
            }
            updateReactorPulse(TunnelVpnService.connectionState)
        } catch (_: Exception) {}
    }

    private fun updateReactorPulse(state: Int) {
        reactorPulseAnimator?.cancel()
        reactorPulseAnimator = null
        val headerDot = findViewById<View>(R.id.headerStatusDot)
        val spark = findViewById<ImageView>(R.id.ivLiveSparkline)
        headerDot?.alpha = 1f
        if (state == TunnelVpnService.STATE_CONNECTED) {
            spark?.alpha = 0.65f
            reactorPulseAnimator = ObjectAnimator.ofFloat(headerDot, View.ALPHA, 1f, 0.30f).apply {
                duration = 1300L
                repeatMode = ObjectAnimator.REVERSE
                repeatCount = ObjectAnimator.INFINITE
                start()
            }
        } else if (state == TunnelVpnService.STATE_CONNECTING) {
            spark?.alpha = 0.35f
            reactorPulseAnimator = ObjectAnimator.ofFloat(headerDot, View.ALPHA, 1f, 0.25f).apply {
                duration = 550L
                repeatMode = ObjectAnimator.REVERSE
                repeatCount = ObjectAnimator.INFINITE
                start()
            }
        } else {
            spark?.alpha = 0.18f
        }
    }

    private fun animatePageEntrance(view: View?) {
        view ?: return
        view.animate().cancel()
        view.alpha = 0f
        view.translationY = 18f
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(210L)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .start()
    }

    private fun bindViews() {
        etEditProfileName = findViewById(R.id.etEditProfileName)
        spDnsType = findViewById(R.id.spDnsType)
        etDns = findViewById(R.id.etDns)
        etNs = findViewById(R.id.etNs)
        etPubkey = findViewById(R.id.etPubkey)
        etSshHostPort = findViewById(R.id.etSshHostPort)
        etSshUser = findViewById(R.id.etSshUser)
        etSshPass = findViewById(R.id.etSshPass)
        etUdpgw = findViewById(R.id.etUdpgw)

        btnMethodPayload = findViewById(R.id.btnMethodPayload)
        btnMethodTls = findViewById(R.id.btnMethodTls)
        btnMethodSlowDns = findViewById(R.id.btnMethodSlowDns)
        btnMethodDirect = findViewById(R.id.btnMethodDirect)
        cardPayloadSection = findViewById(R.id.cardPayloadSection)
        cardTlsSection = findViewById(R.id.cardTlsSection)
        cardSlowDnsSection = findViewById(R.id.cardSlowDnsSection)
        etCustomPayload = findViewById(R.id.etCustomPayload)
        etRemoteProxy = findViewById(R.id.etRemoteProxy)
        etTlsSni = findViewById(R.id.etTlsSni)

        btnConnect = findViewById(R.id.btnConnect)
        btnSaveEditorFab = findViewById(R.id.btnSaveEditorFab)
        btnCleanLog = findViewById(R.id.btnClearLog)
        tvLogs = findViewById(R.id.tvLogContent)
        tvHeaderStatus = findViewById(R.id.tvHeaderStatus)
        tvActiveProtocolBadge = findViewById(R.id.tvActiveProtocolBadge)
        tvStatDown = findViewById(R.id.tvStatDown)
        tvStatDownPeak = findViewById(R.id.tvStatDownPeak)
        tvStatUp = findViewById(R.id.tvStatUp)
        tvStatUpPeak = findViewById(R.id.tvStatUpPeak)
        tvStatusDotLabel = findViewById(R.id.tvStatusDotLabel)
        tvLocalIp = findViewById(R.id.tvLocalIp)
        tvHomeProfileName = findViewById(R.id.tvHomeProfileName)
        tvHomeProfileSub = findViewById(R.id.tvHomeProfileSub)
        ivBrandLogo = findViewById(R.id.ivBrandLogo)

        topBarMain = findViewById(R.id.topBarMain)
        topBarSettings = findViewById(R.id.topBarSettings)
        btnBackFromEditor = findViewById(R.id.btnBackFromEditor)
        btnBackFromSettings = findViewById(R.id.btnBackFromSettings)
        btnClearSelectedApps = findViewById(R.id.btnClearSelectedApps)
        btnAddProfileMenu = findViewById(R.id.btnAddProfileMenu)
        tvTopTitle = findViewById(R.id.tvTopTitle)
        tvSettingsSubTitle = findViewById(R.id.tvSettingsSubTitle)

        layoutUtama = findViewById(R.id.layoutUtama)
        layoutLog = findViewById(R.id.layoutLog)
        layoutProfil = findViewById(R.id.layoutProfil)
        layoutProfileEditor = findViewById(R.id.layoutProfileEditor)
        layoutSettingsMenu = findViewById(R.id.layoutSettingsMenu)
        layoutSettingsAutoPing = findViewById(R.id.layoutSettingsAutoPing)
        layoutSettingsVpnBehavior = findViewById(R.id.layoutSettingsVpnBehavior)
        layoutSettingsTunnelCore = findViewById(R.id.layoutSettingsTunnelCore)
        layoutSettingsSlowDns = findViewById(R.id.layoutSettingsSlowDns)
        layoutPengaturan = findViewById(R.id.layoutPengaturan)
        scrollLog = findViewById(R.id.scrollLog)
        

        navBeranda = findViewById(R.id.navBeranda)
        navProfil = findViewById(R.id.navProfil)
        navPengaturan = findViewById(R.id.navPengaturan)
        pillBeranda = findViewById(R.id.pillBeranda)
        pillProfil = findViewById(R.id.pillProfil)
        pillPengaturan = findViewById(R.id.pillPengaturan)
        txtNavBeranda = findViewById(R.id.txtNavBeranda)
        txtNavProfil = findViewById(R.id.txtNavProfil)
        txtNavPengaturan = findViewById(R.id.txtNavPengaturan)

        profilesContainer = findViewById(R.id.profilesContainer)

        btnPingModeOff = findViewById(R.id.btnPingModeOff)
        btnPingModeKeepAlive = findViewById(R.id.btnPingModeKeepAlive)
        btnPingModeReset = findViewById(R.id.btnPingModeReset)
        btnPingModeAgresif = findViewById(R.id.btnPingModeAgresif)
        tvPingModeBanner = findViewById(R.id.tvPingModeBanner)
        valPingMethod = findViewById(R.id.valPingMethod)
        lblPingTarget = findViewById(R.id.lblPingTarget)
        valPingTarget = findViewById(R.id.valPingTarget)
        valPingInterval = findViewById(R.id.valPingInterval)
        valPingTimeout = findViewById(R.id.valPingTimeout)
        valPingThreshold = findViewById(R.id.valPingThreshold)
        tvMenuAutoPingDesc = findViewById(R.id.tvMenuAutoPingDesc)

        swAutoReconnect = findViewById(R.id.swAutoReconnect)
        valVpnDns = findViewById(R.id.valVpnDns)
        valVpnMtu = findViewById(R.id.valVpnMtu)
        valVpnSplitSub = findViewById(R.id.valVpnSplitSub)
        valSshKeepalive = findViewById(R.id.valSshKeepalive)
        valConnectTimeout = findViewById(R.id.valConnectTimeout)
        valDefaultUdpgw = findViewById(R.id.valDefaultUdpgw)

        tvMenuSplitDesc = findViewById(R.id.tvMenuSplitDesc)
        tvSplitModeDesc = findViewById(R.id.tvSplitModeDesc)
        tvSelectedAppsCount = findViewById(R.id.tvSelectedAppsCount)
        btnFilterUserApps = findViewById(R.id.btnFilterUserApps)
        btnFilterAllApps = findViewById(R.id.btnFilterAllApps)
        etSearchApps = findViewById(R.id.etSearchApps)
        lvInstalledApps = findViewById(R.id.lvInstalledApps)
    }

    private fun setupSettingsInteractions() {
        val prefs = getSharedPreferences("app_settings", MODE_PRIVATE)

        // Menu items di halaman Pengaturan utama
        findViewById<LinearLayout>(R.id.menuItemVpnBehavior).setOnClickListener { switchNav("settings_vpn") }
        findViewById<LinearLayout>(R.id.menuItemAutoPing).setOnClickListener { switchNav("settings_autoping") }
        findViewById<LinearLayout>(R.id.menuItemSplitApps).setOnClickListener { switchNav("settings_apps") }
        findViewById<LinearLayout>(R.id.menuItemTunnelCore).setOnClickListener { switchNav("settings_tunnel") }
        findViewById<LinearLayout>(R.id.menuItemUserGuide).setOnClickListener { switchNav("settings_guide") }
        findViewById<Button>(R.id.btnOpenSlowDnsFromV2).setOnClickListener { switchNav("settings_slowdns") }
        findViewById<LinearLayout>(R.id.menuItemBatteryOpt).setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                    try {
                        val intent = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:$packageName")
                        }
                        startActivity(intent)
                    } catch (_: Exception) {
                        startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                } else {
                    Toast.makeText(this, "Optimasi baterai sudah dinonaktifkan", Toast.LENGTH_SHORT).show()
                    startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
        }

        // Mode chip Auto Ping
        btnPingModeOff.setOnClickListener {
            prefs.edit().putString("ping_mode", "off").apply()
            refreshAllSettingsLabels()
        }
        btnPingModeKeepAlive.setOnClickListener {
            prefs.edit().putString("ping_mode", "keepalive").apply()
            refreshAllSettingsLabels()
        }
        btnPingModeReset.setOnClickListener {
            prefs.edit().putString("ping_mode", "reset").apply()
            refreshAllSettingsLabels()
        }
        btnPingModeAgresif.setOnClickListener {
            prefs.edit()
                .putString("ping_mode", "agresif")
                .putInt("ping_interval", 2)
                .putInt("ping_timeout", 3)
                .putInt("ping_threshold", 2)
                .apply()
            refreshAllSettingsLabels()
        }

        // Collapsible Lanjutan di Auto Ping
        val hdrAdv = findViewById<LinearLayout>(R.id.hdrPingAdvanced)
        val bodyAdv = findViewById<LinearLayout>(R.id.bodyPingAdvanced)
        val arrowAdv = findViewById<TextView>(R.id.arrowPingAdvanced)
        hdrAdv.setOnClickListener {
            if (bodyAdv.visibility == View.VISIBLE) {
                bodyAdv.visibility = View.GONE
                arrowAdv.text = "⌄"
            } else {
                bodyAdv.visibility = View.VISIBLE
                arrowAdv.text = "⌃"
            }
        }

        // Dialog edit setelan lanjutan Auto Ping
        findViewById<LinearLayout>(R.id.itemPingMethod).setOnClickListener {
            val m = arrayOf("STUN", "DNS", "TCP", "HTTP")
            val c = m.indexOf((prefs.getString("ping_method", "STUN") ?: "STUN").uppercase()).coerceAtLeast(0)
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Metode ping").setSingleChoiceItems(m, c) { d, w ->
                val ch = m[w]
                val dt = when (ch) { "STUN" -> "turn.cloudflare.com:3478"; "DNS" -> "1.1.1.1:53"; "TCP" -> "1.1.1.1:80"; else -> "http://connectivitycheck.gstatic.com/generate_204" }
                prefs.edit().putString("ping_method", ch).putString("ping_target", dt).apply()
                refreshAllSettingsLabels(); d.dismiss()
            }.setNegativeButton("Batal", null).show()
        }
        findViewById<LinearLayout>(R.id.itemPingTarget).setOnClickListener {
            showTextSettingDialog("Target ping (host:port atau URL)", prefs.getString("ping_target", "1.1.1.1:80") ?: "1.1.1.1:80", false) { v ->
                if (v.isNotEmpty()) {
                    prefs.edit().putString("ping_target", v).apply()
                    refreshAllSettingsLabels()
                }
            }
        }
        findViewById<LinearLayout>(R.id.itemPingInterval).setOnClickListener {
            showTextSettingDialog("Interval ping (detik)", prefs.getInt("ping_interval", 5).toString(), true) { v ->
                val num = v.toIntOrNull()?.coerceIn(1, 60) ?: return@showTextSettingDialog
                prefs.edit().putInt("ping_interval", num).apply()
                refreshAllSettingsLabels()
            }
        }
        findViewById<LinearLayout>(R.id.itemPingTimeout).setOnClickListener {
            showTextSettingDialog("Batas waktu ping (detik)", prefs.getInt("ping_timeout", 5).toString(), true) { v ->
                val num = v.toIntOrNull()?.coerceIn(2, 30) ?: return@showTextSettingDialog
                prefs.edit().putInt("ping_timeout", num).apply()
                refreshAllSettingsLabels()
            }
        }
        findViewById<LinearLayout>(R.id.itemPingThreshold).setOnClickListener {
            showTextSettingDialog("Ambang kegagalan sebelum reset", prefs.getInt("ping_threshold", 2).toString(), true) { v ->
                val num = v.toIntOrNull()?.coerceIn(1, 10) ?: return@showTextSettingDialog
                prefs.edit().putInt("ping_threshold", num).apply()
                refreshAllSettingsLabels()
            }
        }

        // Sub-halaman Perilaku VPN
        swAutoReconnect.isChecked = prefs.getBoolean("auto_reconnect", true)
        swAutoReconnect.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("auto_reconnect", isChecked).apply()
        }
        findViewById<LinearLayout>(R.id.itemVpnDns).setOnClickListener {
            val cur1 = prefs.getString("vpn_dns1", "8.8.8.8") ?: "8.8.8.8"
            val cur2 = prefs.getString("vpn_dns2", "1.1.1.1") ?: "1.1.1.1"
            showTextSettingDialog("DNS VPN (pisahkan koma, misal 8.8.8.8, 1.1.1.1)", "$cur1, $cur2", false) { v ->
                val parts = v.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                if (parts.isNotEmpty()) {
                    prefs.edit()
                        .putString("vpn_dns1", parts[0])
                        .putString("vpn_dns2", parts.getOrElse(1) { parts[0] })
                        .apply()
                    refreshAllSettingsLabels()
                }
            }
        }
        findViewById<LinearLayout>(R.id.itemVpnMtu).setOnClickListener {
            showTextSettingDialog("MTU antarmuka TUN (1200-1500)", prefs.getInt("vpn_mtu", 1400).toString(), true) { v ->
                val num = v.toIntOrNull()?.coerceIn(1200, 1500) ?: return@showTextSettingDialog
                prefs.edit().putInt("vpn_mtu", num).apply()
                refreshAllSettingsLabels()
            }
        }
        findViewById<LinearLayout>(R.id.itemVpnToSplitApps).setOnClickListener { switchNav("settings_apps") }

        // Sub-halaman SSH & SlowDNS
        findViewById<LinearLayout>(R.id.itemSshKeepalive).setOnClickListener {
            showTextSettingDialog("Interval SSH Keep-alive (detik)", prefs.getInt("ssh_keepalive", 15).toString(), true) { v ->
                val num = v.toIntOrNull()?.coerceIn(2, 30) ?: return@showTextSettingDialog
                prefs.edit().putInt("ssh_keepalive", num).apply()
                refreshAllSettingsLabels()
            }
        }
        findViewById<LinearLayout>(R.id.itemConnectTimeout).setOnClickListener {
            showTextSettingDialog("Batas waktu koneksi (detik)", prefs.getInt("connect_timeout", 30).toString(), true) { v ->
                val num = v.toIntOrNull()?.coerceIn(10, 90) ?: return@showTextSettingDialog
                prefs.edit().putInt("connect_timeout", num).apply()
                refreshAllSettingsLabels()
            }
        }
        findViewById<LinearLayout>(R.id.itemDefaultUdpgw).setOnClickListener {
            showTextSettingDialog("Port default BadVPN UDPGW", prefs.getString("default_udpgw", "7300") ?: "7300", true) { v ->
                val port = v.toIntOrNull()?.coerceIn(1, 65535) ?: return@showTextSettingDialog
                prefs.edit().putString("default_udpgw", port.toString()).apply()
                refreshAllSettingsLabels()
            }
        }

        // Sub-halaman VPN per aplikasi
        findViewById<LinearLayout>(R.id.btnSelectSplitMode).setOnClickListener { showSplitModeDialog() }
        btnClearSelectedApps.setOnClickListener {
            getSharedPreferences("split_tunnel", MODE_PRIVATE).edit()
                .putStringSet("packages", emptySet()).commit()
            refreshAllSettingsLabels()
            filterInstalledApps()
            notifySplitTunnelChanged()
            Toast.makeText(this, "Pilihan aplikasi dibersihkan", Toast.LENGTH_SHORT).show()
        }
        btnFilterUserApps.setOnClickListener {
            showSystemApps = false
            btnFilterUserApps.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#2C3340"))
            btnFilterUserApps.setTextColor(Color.parseColor("#E2E8F0"))
            btnFilterAllApps.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#15181E"))
            btnFilterAllApps.setTextColor(Color.parseColor("#9CA3AF"))
            filterInstalledApps()
        }
        btnFilterAllApps.setOnClickListener {
            showSystemApps = true
            btnFilterAllApps.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#2C3340"))
            btnFilterAllApps.setTextColor(Color.parseColor("#E2E8F0"))
            btnFilterUserApps.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#15181E"))
            btnFilterUserApps.setTextColor(Color.parseColor("#9CA3AF"))
            filterInstalledApps()
        }
        etSearchApps.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { filterInstalledApps() }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
    }

    private fun showTextSettingDialog(title: String, current: String, numeric: Boolean, onSave: (String) -> Unit) {
        val input = EditText(this).apply {
            setText(current)
            setTextColor(Color.WHITE)
            setSelection(text.length)
            if (numeric) inputType = InputType.TYPE_CLASS_NUMBER
        }
        val box = FrameLayout(this).apply {
            setPadding(48, 20, 48, 8)
            addView(input)
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(title)
            .setView(box)
            .setPositiveButton("Simpan") { _, _ -> onSave(input.text.toString().trim()) }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun refreshAllSettingsLabels() {
        val prefs = getSharedPreferences("app_settings", MODE_PRIVATE)
        val pingMode = prefs.getString("ping_mode", "off") ?: "off"
        val pm = (prefs.getString("ping_method", "STUN") ?: "STUN").uppercase()
        val defT = when (pm) { "STUN" -> "turn.cloudflare.com:3478"; "DNS" -> "1.1.1.1:53"; "TCP" -> "1.1.1.1:80"; else -> "http://connectivitycheck.gstatic.com/generate_204" }
        val target = prefs.getString("ping_target", defT) ?: defT
        val interval = prefs.getInt("ping_interval", 5)
        val timeout = prefs.getInt("ping_timeout", 5)
        val threshold = prefs.getInt("ping_threshold", 2)

        val chips = listOf(
            btnPingModeOff to "off",
            btnPingModeKeepAlive to "keepalive",
            btnPingModeReset to "reset",
            btnPingModeAgresif to "agresif"
        )
        for ((btn, key) in chips) {
            if (pingMode == key) {
                btn.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#1E3A5F"))
                btn.setTextColor(Color.WHITE)
            } else {
                btn.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#141820"))
                btn.setTextColor(Color.parseColor("#9CA3AF"))
            }
        }

        val modeTitle = when (pingMode) {
            "keepalive" -> "Keep-alive"
            "reset" -> "Reset"
            "agresif" -> "Agresif"
            else -> "Nonaktif"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val ignoring = pm.isIgnoringBatteryOptimizations(packageName)
            findViewById<TextView>(R.id.tvMenuBatteryDesc).text = if (ignoring) {
                "Aktif • Tidak dibatasi (Aman dari pembunuhan latar belakang HyperOS)"
            } else {
                "Dibatasi • Ketuk untuk menonaktifkan pembatasan baterai"
            }
        }
        val sdMulti = prefs.getBoolean("slowdns_multi_login", false); val sdSess = prefs.getInt("slowdns_sessions", 1).coerceIn(1, 16); val sdWin = prefs.getInt("slowdns_kcp_window", 512).coerceIn(1, 65535); val sdPoll = prefs.getInt("slowdns_poll_limit", 128).coerceIn(1, 4096); val sdAuto = prefs.getBoolean("slowdns_auto_calibrate", false); val sdQname = prefs.getInt("slowdns_qname_limit", 0); val sdEdns0 = prefs.getInt("slowdns_edns0_limit", 0); findViewById<Switch>(R.id.swSdMultiLogin)?.isChecked = sdMulti; findViewById<TextView>(R.id.tvSdSessionVal)?.text = sdSess.toString()
        findViewById<TextView>(R.id.tvV2RaySdSessionInfo)?.text = "Sesi aktif: $sdSess sesi (mengikuti Pengaturan -> SlowDNS)"; findViewById<TextView>(R.id.tvSdKcpWindowVal)?.text = sdWin.toString(); findViewById<TextView>(R.id.tvSdPollLimitVal)?.text = sdPoll.toString(); findViewById<Switch>(R.id.swSdAutoCal)?.isChecked = sdAuto; findViewById<TextView>(R.id.tvSdQnameVal)?.text = if (sdQname > 0) "$sdQname B" else "Bawaan"; findViewById<TextView>(R.id.tvSdEdns0Val)?.text = if (sdEdns0 > 0) "$sdEdns0 B" else "Bawaan"; findViewById<TextView>(R.id.tvMenuSlowDnsDesc)?.text = "Sesi $sdSess • KCP $sdWin • Poll $sdPoll • QNAME ${if (sdQname > 0) "${sdQname}B" else "Bawaan"} • EDNS0 ${if (sdEdns0 > 0) "${sdEdns0}B" else "Bawaan"}"; tvPingModeBanner.text = when (pingMode) {
            "keepalive" -> "Ping $target tiap $interval detik untuk menjaga jalur tetap hidup tanpa mereset koneksi."
            "reset" -> "Ping $target tiap $interval detik. Koneksi disambung ulang setelah $threshold kali gagal berturut-turut."
            "agresif" -> "Mode agresif: Ping $target tiap $interval detik, reset cepat setelah $threshold kali gagal."
            else -> "Auto Ping nonaktif. Reconnect tetap dipantau otomatis lewat SSH Keep-alive & status jaringan."
        }

        valPingMethod.text = pm
        lblPingTarget.text = "Target $pm"
        valPingTarget.text = target
        valPingInterval.text = "$interval detik"
        valPingTimeout.text = "$timeout detik"
        valPingThreshold.text = "$threshold kegagalan"

        tvMenuAutoPingDesc.text = if (pingMode == "off") {
            "Nonaktif • Hanya pantau SSH Keep-alive & jaringan."
        } else {
            "Mode $modeTitle • Ping $target tiap $interval detik."
        }

        val dns1 = prefs.getString("vpn_dns1", "8.8.8.8") ?: "8.8.8.8"
        val dns2 = prefs.getString("vpn_dns2", "1.1.1.1") ?: "1.1.1.1"
        val mtu = prefs.getInt("vpn_mtu", 1400)
        val keepalive = prefs.getInt("ssh_keepalive", 15)
        val connTimeout = prefs.getInt("connect_timeout", 30)
        val defUdpgw = prefs.getString("default_udpgw", "7300") ?: "7300"

        valVpnDns.text = "$dns1, $dns2"
        valVpnMtu.text = mtu.toString()
        valSshKeepalive.text = "$keepalive detik"
        valConnectTimeout.text = "$connTimeout detik"
        valDefaultUdpgw.text = defUdpgw

        updateSplitTunnelLabels()
    }

    private fun setupDnsSpinner() {
        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, dnsTypes) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                return (super.getView(position, convertView, parent) as TextView).apply {
                    setTextColor(Color.WHITE)
                    text = dnsTypes[position]
                }
            }
            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                return (super.getDropDownView(position, convertView, parent) as TextView).apply {
                    setTextColor(Color.WHITE)
                    setBackgroundColor(Color.parseColor("#1D2025"))
                    setPadding(24, 24, 24, 24)
                }
            }
        }
        spDnsType.adapter = adapter
    }

    private fun setupCollapsibleCards() {
        val pairs = listOf(
            Triple(R.id.hdrCardMethod, R.id.bodyCardMethod, R.id.arrowCardMethod),
            Triple(R.id.hdrCardPayload, R.id.bodyCardPayload, R.id.arrowCardPayload),
            Triple(R.id.hdrCardSlowDns, R.id.bodyCardSlowDns, R.id.arrowCardSlowDns),
            Triple(R.id.hdrCardSsh, R.id.bodyCardSsh, R.id.arrowCardSsh)
        )
        for ((hdrId, bodyId, arrowId) in pairs) {
            val hdr = findViewById<LinearLayout>(hdrId)
            val body = findViewById<View>(bodyId)
            val arrow = findViewById<TextView>(arrowId)
            hdr.setOnClickListener {
                if (body.visibility == View.VISIBLE) {
                    body.visibility = View.GONE
                    arrow.text = "⌄"
                } else {
                    body.visibility = View.VISIBLE
                    arrow.text = "⌃"
                }
            }
        }
    }

    private fun switchNav(target: String) {
        currentNav = target

        pillBeranda.background = null
        pillProfil.background = null
        pillPengaturan.background = null
        findViewById<View>(R.id.pillLog)?.background = null
        txtNavBeranda.setTextColor(Color.parseColor("#71717A"))
        txtNavProfil.setTextColor(Color.parseColor("#71717A"))
        txtNavPengaturan.setTextColor(Color.parseColor("#71717A"))
        findViewById<TextView>(R.id.txtNavLog)?.setTextColor(Color.parseColor("#71717A"))

        layoutUtama.visibility = View.GONE
        layoutLog.visibility = View.GONE
        layoutProfil.visibility = View.GONE
        layoutProfileEditor.visibility = View.GONE
        layoutSettingsMenu.visibility = View.GONE
        layoutSettingsAutoPing.visibility = View.GONE
        layoutSettingsVpnBehavior.visibility = View.GONE
        layoutSettingsTunnelCore.visibility = View.GONE
        layoutSettingsSlowDns.visibility = View.GONE
        findViewById<View>(R.id.layoutSettingsGuide).visibility = View.GONE
        layoutPengaturan.visibility = View.GONE

        btnBackFromEditor.visibility = View.GONE
        btnAddProfileMenu.visibility = View.GONE
        findViewById<View>(R.id.btnV2RayPaste).visibility = View.GONE
        findViewById<View>(R.id.btnV2RayToggleJson).visibility = View.GONE
        btnClearSelectedApps.visibility = View.GONE
        btnSaveEditorFab.visibility = View.GONE

        when (target) {
            "beranda" -> {
                topBarMain.visibility = View.VISIBLE
                topBarSettings.visibility = View.GONE
                ivBrandLogo.visibility = View.VISIBLE
                tvTopTitle.text = "Rynixx"
                tvTopTitle.setTextColor(Color.parseColor("#F4F4F5"))
                tvHeaderStatus.visibility = View.GONE
                
                btnConnect.visibility = View.VISIBLE
                layoutUtama.visibility = View.VISIBLE
                findViewById<View>(R.id.headerStatusDot)?.visibility = View.VISIBLE
                tvLocalIp.visibility = View.VISIBLE
                pillBeranda.setBackgroundResource(R.drawable.bg_nav_pill)
                txtNavBeranda.setTextColor(Color.parseColor("#E5E7EB"))
                refreshActiveProfileHomeCard()
                refreshAllSettingsLabels()
            }
            "log" -> {
                topBarMain.visibility = View.VISIBLE
                topBarSettings.visibility = View.GONE
                ivBrandLogo.visibility = View.GONE; findViewById<View>(R.id.tvVersionBadge)?.visibility = View.GONE
                tvTopTitle.text = "Terminal Log"
                tvTopTitle.setTextColor(Color.WHITE)
                tvHeaderStatus.visibility = View.GONE
                layoutLog.visibility = View.VISIBLE
                findViewById<View>(R.id.headerStatusDot)?.visibility = View.VISIBLE
                tvLocalIp.visibility = View.VISIBLE
                findViewById<View>(R.id.pillLog)?.setBackgroundResource(R.drawable.bg_nav_pill)
                findViewById<TextView>(R.id.txtNavLog)?.setTextColor(Color.parseColor("#10B981"))
            }
            "profil" -> {
                topBarMain.visibility = View.VISIBLE
                topBarSettings.visibility = View.GONE
                ivBrandLogo.visibility = View.GONE; findViewById<View>(R.id.tvVersionBadge)?.visibility = View.GONE
                tvTopTitle.text = "Profiles"
                tvTopTitle.setTextColor(Color.WHITE)
                tvHeaderStatus.visibility = View.GONE
                btnAddProfileMenu.visibility = View.VISIBLE
                
                
                layoutProfil.visibility = View.VISIBLE
                findViewById<View>(R.id.headerStatusDot)?.visibility = View.GONE
                tvLocalIp.visibility = View.GONE
                renderProfilesList()
                pillProfil.setBackgroundResource(R.drawable.bg_nav_pill)
                txtNavProfil.setTextColor(Color.parseColor("#10B981"))
            }
            "editor" -> {
                topBarMain.visibility = View.VISIBLE
                topBarSettings.visibility = View.GONE
                btnBackFromEditor.visibility = View.VISIBLE
                ivBrandLogo.visibility = View.GONE; findViewById<View>(R.id.tvVersionBadge)?.visibility = View.GONE
                tvTopTitle.text = editorProtocol
                if (editorProtocol == "V2Ray") {
                    findViewById<View>(R.id.btnV2RayPaste).visibility = View.VISIBLE
                    findViewById<View>(R.id.btnV2RayToggleJson).visibility = View.VISIBLE
                }
                tvTopTitle.setTextColor(Color.WHITE)
                tvHeaderStatus.visibility = View.GONE
                
                
                btnSaveEditorFab.visibility = View.VISIBLE
                layoutProfileEditor.visibility = View.VISIBLE
                findViewById<View>(R.id.headerStatusDot)?.visibility = View.GONE
                tvLocalIp.visibility = View.GONE
                pillProfil.setBackgroundResource(R.drawable.bg_nav_pill)
                txtNavProfil.setTextColor(Color.parseColor("#10B981"))
            }
            "pengaturan" -> {
                topBarMain.visibility = View.VISIBLE
                topBarSettings.visibility = View.GONE
                ivBrandLogo.visibility = View.GONE; findViewById<View>(R.id.tvVersionBadge)?.visibility = View.GONE
                tvTopTitle.text = "Settings"
                tvTopTitle.setTextColor(Color.WHITE)
                tvHeaderStatus.visibility = View.GONE
                
                
                layoutSettingsMenu.visibility = View.VISIBLE
                pillPengaturan.setBackgroundResource(R.drawable.bg_nav_pill)
                txtNavPengaturan.setTextColor(Color.parseColor("#10B981"))
                refreshAllSettingsLabels()
            }
            "settings_autoping" -> {
                topBarMain.visibility = View.GONE
                topBarSettings.visibility = View.VISIBLE
                tvSettingsSubTitle.text = "Auto Ping"
                
                
                layoutSettingsAutoPing.visibility = View.VISIBLE
                pillPengaturan.setBackgroundResource(R.drawable.bg_nav_pill)
                txtNavPengaturan.setTextColor(Color.parseColor("#10B981"))
                refreshAllSettingsLabels()
            }
            "settings_vpn" -> {
                topBarMain.visibility = View.GONE
                topBarSettings.visibility = View.VISIBLE
                tvSettingsSubTitle.text = "Perilaku VPN"
                
                
                layoutSettingsVpnBehavior.visibility = View.VISIBLE
                pillPengaturan.setBackgroundResource(R.drawable.bg_nav_pill)
                txtNavPengaturan.setTextColor(Color.parseColor("#10B981"))
                refreshAllSettingsLabels()
            }
            "settings_tunnel" -> {
                topBarMain.visibility = View.GONE
                topBarSettings.visibility = View.VISIBLE
                tvSettingsSubTitle.text = "SSH & SlowDNS"
                
                
                layoutSettingsTunnelCore.visibility = View.VISIBLE
                pillPengaturan.setBackgroundResource(R.drawable.bg_nav_pill)
                txtNavPengaturan.setTextColor(Color.parseColor("#10B981"))
                refreshAllSettingsLabels()
            }
            "settings_slowdns" -> {
                topBarMain.visibility = View.GONE
                topBarSettings.visibility = View.VISIBLE
                tvSettingsSubTitle.text = "SlowDNS"
                
                
                layoutSettingsSlowDns.visibility = View.VISIBLE
                pillPengaturan.setBackgroundResource(R.drawable.bg_nav_pill)
                txtNavPengaturan.setTextColor(Color.parseColor("#10B981"))
                refreshAllSettingsLabels()
            }
            "settings_guide" -> {
                topBarMain.visibility = View.GONE
                topBarSettings.visibility = View.VISIBLE
                tvSettingsSubTitle.text = "Panduan & Cara Pakai"
                
                
                findViewById<View>(R.id.layoutSettingsGuide).visibility = View.VISIBLE
                pillPengaturan.setBackgroundResource(R.drawable.bg_nav_pill)
                txtNavPengaturan.setTextColor(Color.parseColor("#10B981"))
            }
            "settings_apps" -> {
                topBarMain.visibility = View.GONE
                topBarSettings.visibility = View.VISIBLE
                tvSettingsSubTitle.text = "VPN per aplikasi"
                btnClearSelectedApps.visibility = View.VISIBLE
                
                
                layoutPengaturan.visibility = View.VISIBLE
                pillPengaturan.setBackgroundResource(R.drawable.bg_nav_pill)
                txtNavPengaturan.setTextColor(Color.parseColor("#10B981"))
                updateSplitTunnelLabels()
                loadInstalledAppsAsync()
            }
        }
        val activePage: View? = listOf(
            layoutUtama, layoutLog, layoutProfil, layoutProfileEditor,
            layoutSettingsMenu, layoutSettingsAutoPing, layoutSettingsVpnBehavior,
            layoutSettingsTunnelCore, layoutSettingsSlowDns,
            findViewById(R.id.layoutSettingsGuide), layoutPengaturan
        ).firstOrNull { it != null && it.visibility == View.VISIBLE }
        applyGoogleSansToTree(activePage)
        animatePageEntrance(activePage)
    }

    private fun showAddProtocolPopup(anchor: View) {
        val opts = arrayOf(
            "+ Profil SSH Baru",
            "+ Profil V2Ray Baru",
            "Salin Backup JSON",
            "Impor Config JSON"
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Menu Profil")
            .setItems(opts) { _, which ->
                when (which) {
                    0 -> openProfileEditor(null)
                    1 -> openV2RayEditor(null)
                    2 -> {
                        val jsonStr = getProfilesArray().toString(2)
                        val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("Rynixx Profiles", jsonStr))
                        Toast.makeText(this, "JSON profil disalin ke clipboard", Toast.LENGTH_SHORT).show()
                    }
                    3 -> showImportJsonDialog()
                }
            }
            .setNegativeButton("Batal", null)
            .showStyled()
    }

    private fun showImportJsonDialog() {
        val inp = EditText(this).apply {
            hint = "Tempel JSON profil di sini..."
            setTextColor(Color.parseColor("#F4F4F5"))
            setHintTextColor(Color.parseColor("#71717A"))
            textSize = 12f
            minLines = 4
            maxLines = 8
            typeface = androidx.core.content.res.ResourcesCompat.getFont(this@MainActivity, R.font.jetbrains_mono)
            setPadding(36, 28, 36, 28)
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Impor Config JSON")
            .setView(inp)
            .setPositiveButton("Impor") { _, _ ->
                val raw = inp.text.toString().trim()
                if (raw.isEmpty()) return@setPositiveButton
                runCatching {
                    val prefs = getSharedPreferences("tunnel_profiles", MODE_PRIVATE)
                    val curArr = getProfilesArray()
                    var added = 0
                    if (raw.startsWith("[")) {
                        val incoming = JSONArray(raw)
                        for (i in 0 until incoming.length()) {
                            val obj = incoming.getJSONObject(i)
                            obj.put("id", (System.currentTimeMillis() + i).toString())
                            curArr.put(obj)
                            added++
                        }
                    } else {
                        val obj = JSONObject(raw)
                        obj.put("id", System.currentTimeMillis().toString())
                        curArr.put(obj)
                        added = 1
                    }
                    prefs.edit().putString("list", curArr.toString()).apply()
                    refreshActiveProfileHomeCard()
                    renderProfilesList()
                    Toast.makeText(this, "$added profil berhasil diimpor", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(this, "Format JSON tidak valid: ${it.message}", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun updateV2RaySlowDnsUi() {
        val btn = findViewById<Button>(R.id.btnV2RaySlowDnsToggle)
        val box = findViewById<View>(R.id.layoutV2RaySlowDnsOpts)
        val sdSess = getSharedPreferences("app_settings", MODE_PRIVATE).getInt("slowdns_sessions", 1).coerceIn(1, 16)
        findViewById<TextView>(R.id.tvV2RaySdSessionInfo)?.text = "Sesi aktif: $sdSess sesi (mengikuti Pengaturan -> SlowDNS)"
        findViewById<View>(R.id.btnOpenSlowDnsFromV2)?.setOnClickListener { switchNav("settings_slowdns") }
        btn.text = if (v2SlowDns) "✓ Metode SlowDNS: Aktif" else "Metode SlowDNS: Nonaktif (Ketuk untuk Aktifkan)"
        btn.backgroundTintList = ColorStateList.valueOf(Color.parseColor(if (v2SlowDns) "#2C3545" else "#161B24"))
        btn.setTextColor(if (v2SlowDns) Color.WHITE else Color.parseColor("#9CA3AF"))
        box.visibility = if (v2SlowDns) View.VISIBLE else View.GONE
        if (editorProtocol == "V2Ray") cardSlowDnsSection.visibility = if (v2SlowDns) View.VISIBLE else View.GONE
    }

    private fun setV2RayEditorVisibility(isV2: Boolean) {
        cardPayloadSection.visibility = if (!isV2 && usePayloadFlag) View.VISIBLE else View.GONE
        cardTlsSection.visibility = if (!isV2 && useTlsFlag) View.VISIBLE else View.GONE
        cardSlowDnsSection.visibility = if (isV2) (if (v2SlowDns) View.VISIBLE else View.GONE) else (if (useSlowDnsFlag) View.VISIBLE else View.GONE)
        (findViewById<View>(R.id.hdrCardSsh).parent as View).visibility = if (isV2) View.GONE else View.VISIBLE
        findViewById<View>(R.id.layoutV2RayContainer).visibility = if (isV2) View.VISIBLE else View.GONE
    }

    private fun refreshV2RayChips() {
        fun style(id: Int, active: Boolean, label: String) {
            val b = findViewById<Button>(id)
            b.text = if (active) "✓ $label" else label
            b.backgroundTintList = ColorStateList.valueOf(Color.parseColor(if (active) "#2C3545" else "#161B24"))
            b.setTextColor(if (active) Color.WHITE else Color.parseColor("#9CA3AF"))
        }
        style(R.id.btnV2ProtoVmess, v2Proto == "vmess", "VMess")
        style(R.id.btnV2ProtoVless, v2Proto == "vless", "VLESS")
        style(R.id.btnV2ProtoTrojan, v2Proto == "trojan", "Trojan")
        style(R.id.btnV2ProtoSs, v2Proto == "shadowsocks", "Shadowsocks")
        style(R.id.btnV2NetWs, v2Net == "ws", "WebSocket")
        style(R.id.btnV2NetTcp, v2Net == "tcp", "TCP")
        style(R.id.btnV2NetHu, v2Net == "httpupgrade", "HTTPUpgrade")
        style(R.id.btnV2NetXhttp, v2Net == "xhttp", "XHTTP")
        style(R.id.btnV2NetGrpc, v2Net == "grpc", "gRPC")
        val btnTls = findViewById<Button>(R.id.btnV2RayTlsToggle)
        btnTls.text = if (v2Tls) "✓ TLS: On" else "TLS: Off"
        btnTls.backgroundTintList = ColorStateList.valueOf(Color.parseColor(if (v2Tls) "#2C3545" else "#161B24"))
        btnTls.setTextColor(if (v2Tls) Color.WHITE else Color.parseColor("#9CA3AF"))
        findViewById<TextView>(R.id.tvV2RayUuidLabel).text = if (v2Proto == "trojan" || v2Proto == "shadowsocks") "Password" else "UUID"
    }

    private fun updateJsonLineNumbers(text: String) {
        val lines = text.split("\n").size.coerceAtLeast(1)
        findViewById<TextView>(R.id.tvJsonLineNumbers).text = (1..lines).joinToString("\n") { String.format("%2d |", it) }
    }

    private fun readV2RayFormEditable(): V2RayConfigBuilder.EditableV2Ray {
        v2Alpn = findViewById<EditText>(R.id.etV2RayAlpn).text.toString().trim()
        v2Fp = findViewById<Spinner>(R.id.spV2RayFp).selectedItem?.toString() ?: "chrome"
        v2AllowInsecure = findViewById<Switch>(R.id.swV2RayAllowInsecure).isChecked
        return V2RayConfigBuilder.EditableV2Ray(
            remarks = etEditProfileName.text.toString().trim().ifEmpty { "V2Ray" },
            protocol = v2Proto,
            addressPort = findViewById<EditText>(R.id.etV2RayAddrPort).text.toString().trim(),
            uuid = findViewById<EditText>(R.id.etV2RayUuid).text.toString().trim(),
            security = findViewById<Spinner>(R.id.spV2RaySecurity).selectedItem?.toString() ?: "auto",
            flow = findViewById<EditText>(R.id.etV2RayFlow).text.toString().trim(),
            network = v2Net,
            path = findViewById<EditText>(R.id.etV2RayPath).text.toString().trim(),
            host = findViewById<EditText>(R.id.etV2RayHost).text.toString().trim(),
            tls = v2Tls,
            sni = findViewById<EditText>(R.id.etV2RaySni).text.toString().trim(),
            alpn = v2Alpn, fp = v2Fp, allowInsecure = v2AllowInsecure
        )
    }

    private fun fillV2RayForm(e: V2RayConfigBuilder.EditableV2Ray) {
        v2Alpn = e.alpn; v2Fp = e.fp; v2AllowInsecure = e.allowInsecure
        v2Proto = e.protocol.lowercase(); v2Net = e.network.lowercase(); v2Tls = e.tls
        findViewById<EditText>(R.id.etV2RayAddrPort).setText(e.addressPort)
        findViewById<EditText>(R.id.etV2RayUuid).setText(e.uuid)
        findViewById<EditText>(R.id.etV2RayFlow).setText(e.flow)
        findViewById<EditText>(R.id.etV2RayPath).setText(e.path)
        findViewById<EditText>(R.id.etV2RayHost).setText(e.host)
        findViewById<EditText>(R.id.etV2RaySni).setText(e.sni)
        findViewById<EditText>(R.id.etV2RayAlpn).setText(e.alpn)
        findViewById<Switch>(R.id.swV2RayAllowInsecure).isChecked = e.allowInsecure
        val sp = findViewById<Spinner>(R.id.spV2RaySecurity)
        val opts = listOf("auto", "aes-128-gcm", "chacha20-poly1305", "none", "zero", "2022-blake3-aes-128-gcm", "2022-blake3-aes-256-gcm")
        sp.setSelection(opts.indexOfFirst { it.equals(e.security, true) }.coerceAtLeast(0))
        val spFp = findViewById<Spinner>(R.id.spV2RayFp)
        val fpOpts = listOf("chrome", "firefox", "safari", "ios", "edge", "randomized")
        spFp.setSelection(fpOpts.indexOfFirst { it.equals(e.fp, true) }.coerceAtLeast(0))
        refreshV2RayChips()
    }

    private fun setupV2RayEditorListeners() {
        val sp = findViewById<Spinner>(R.id.spV2RaySecurity)
        if (sp.adapter == null) {
            val opts = arrayOf("auto", "aes-128-gcm", "chacha20-poly1305", "none", "zero", "2022-blake3-aes-128-gcm", "2022-blake3-aes-256-gcm")
            sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, opts)
        }
        val spFp = findViewById<Spinner>(R.id.spV2RayFp)
        if (spFp.adapter == null) {
            val fpOpts = arrayOf("chrome", "firefox", "safari", "ios", "edge", "randomized")
            spFp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, fpOpts)
        }
        findViewById<Button>(R.id.btnV2ProtoVmess).setOnClickListener { v2Proto = "vmess"; refreshV2RayChips() }
        findViewById<Button>(R.id.btnV2ProtoVless).setOnClickListener { v2Proto = "vless"; refreshV2RayChips() }
        findViewById<Button>(R.id.btnV2ProtoTrojan).setOnClickListener { v2Proto = "trojan"; refreshV2RayChips() }
        findViewById<Button>(R.id.btnV2ProtoSs).setOnClickListener { v2Proto = "shadowsocks"; refreshV2RayChips() }
        findViewById<Button>(R.id.btnV2NetWs).setOnClickListener { v2Net = "ws"; refreshV2RayChips() }
        findViewById<Button>(R.id.btnV2NetTcp).setOnClickListener { v2Net = "tcp"; refreshV2RayChips() }
        findViewById<Button>(R.id.btnV2NetHu).setOnClickListener { v2Net = "httpupgrade"; refreshV2RayChips() }
        findViewById<Button>(R.id.btnV2NetXhttp).setOnClickListener { v2Net = "xhttp"; refreshV2RayChips() }
        findViewById<Button>(R.id.btnV2NetGrpc).setOnClickListener { v2Net = "grpc"; refreshV2RayChips() }
        findViewById<Button>(R.id.btnV2RayTlsToggle).setOnClickListener { v2Tls = !v2Tls; refreshV2RayChips() }
        findViewById<Button>(R.id.btnV2RaySlowDnsToggle).setOnClickListener { v2SlowDns = !v2SlowDns; updateV2RaySlowDnsUi() }

        val etJson = findViewById<EditText>(R.id.etV2RayJsonEditor)
        etJson.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { updateJsonLineNumbers(s?.toString() ?: "") }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        findViewById<View>(R.id.btnV2RayPaste).setOnClickListener {
            val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = cb.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim().orEmpty()
            if (clip.isEmpty()) { Toast.makeText(this, "Clipboard kosong", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            try {
                val ed = V2RayConfigBuilder.parseToEditable(clip)
                fillV2RayForm(ed)
                if (etEditProfileName.text.toString().trim().startsWith("v2ray") && ed.remarks != "V2Ray") etEditProfileName.setText(ed.remarks)
                val jStr = V2RayConfigBuilder.buildOutboundJsonFromEditable(ed)
                etJson.setText(jStr); updateJsonLineNumbers(jStr)
                Toast.makeText(this, "Akun V2Ray ditempel!", Toast.LENGTH_SHORT).show()
            } catch (ex: Exception) { Toast.makeText(this, "Format tidak dikenali: ${ex.message}", Toast.LENGTH_SHORT).show() }
        }

        findViewById<View>(R.id.btnV2RayToggleJson).setOnClickListener {
            val formBox = findViewById<View>(R.id.layoutV2RayFormMode)
            val jsonBox = findViewById<View>(R.id.layoutV2RayJsonMode)
            if (!v2JsonMode) {
                val jStr = V2RayConfigBuilder.buildOutboundJsonFromEditable(readV2RayFormEditable())
                etJson.setText(jStr); updateJsonLineNumbers(jStr)
                formBox.visibility = View.GONE; jsonBox.visibility = View.VISIBLE; v2JsonMode = true
            } else {
                try {
                    fillV2RayForm(V2RayConfigBuilder.parseToEditable(etJson.text.toString())); updateV2RaySlowDnsUi()
                    jsonBox.visibility = View.GONE; formBox.visibility = View.VISIBLE; v2JsonMode = false
                } catch (ex: Exception) { Toast.makeText(this, "JSON tidak valid: ${ex.message}", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    private fun openV2RayEditor(profile: JSONObject?) {
        setupV2RayEditorListeners()
        editorProtocol = "V2Ray"; v2JsonMode = false
        findViewById<View>(R.id.layoutV2RayFormMode).visibility = View.VISIBLE
        findViewById<View>(R.id.layoutV2RayJsonMode).visibility = View.GONE
        if (profile == null) {
            editingProfileId = null; v2SlowDns = false
            etEditProfileName.setText("v2ray${getProfilesArray().length() + 1}")
            spDnsType.setSelection(1); etDns.setText("8.8.8.8"); etNs.setText(""); etPubkey.setText("")
            findViewById<EditText>(R.id.etV2RayBug).setText("")
            fillV2RayForm(V2RayConfigBuilder.EditableV2Ray())
        } else {
            val savedNs = profile.optString("ns", "").trim()
            val savedPub = profile.optString("pubkey", "").trim()
            v2SlowDns = profile.optBoolean("useSlowDns", false) ||
                profile.optString("method", "").contains("SlowDNS", ignoreCase = true) ||
                (savedNs.isNotEmpty() && savedPub.isNotEmpty())
            spDnsType.setSelection(profile.optInt("dnsTypeIdx", 1).coerceIn(0, dnsTypes.lastIndex))
            etDns.setText(profile.optString("dns", "8.8.8.8")); etNs.setText(savedNs); etPubkey.setText(savedPub)
            editingProfileId = profile.optString("id")
            etEditProfileName.setText(profile.optString("name", "V2Ray"))
            findViewById<EditText>(R.id.etV2RayBug).setText(profile.optString("v2rayBug", ""))
            val rawSavedLink = profile.optString("v2rayLink", "").trim()
            val ed = runCatching {
                V2RayConfigBuilder.parseToEditable(rawSavedLink)
            }.getOrDefault(V2RayConfigBuilder.EditableV2Ray())
            fillV2RayForm(ed)
            val jStr = if (rawSavedLink.startsWith("{")) {
                runCatching { org.json.JSONObject(rawSavedLink).toString(2) }.getOrDefault(V2RayConfigBuilder.buildOutboundJsonFromEditable(ed))
            } else {
                V2RayConfigBuilder.buildOutboundJsonFromEditable(ed)
            }
            findViewById<EditText>(R.id.etV2RayJsonEditor).setText(jStr); updateJsonLineNumbers(jStr)
        }
        updateV2RaySlowDnsUi(); setV2RayEditorVisibility(true)
        switchNav("editor")
    }

    private fun openProfileEditor(profile: JSONObject?) {
        val defUdpgw = getSharedPreferences("app_settings", MODE_PRIVATE).getString("default_udpgw", "7300") ?: "7300"
        editorProtocol = profile?.optString("protocol", "SSH") ?: "SSH"
        if (profile == null) {
            editingProfileId = null
            val list = getProfilesArray()
            etEditProfileName.setText("ss${list.length() + 1}")
            usePayloadFlag = false
            useTlsFlag = false
            useSlowDnsFlag = true
            syncEditorMethodString()
            etCustomPayload.setText("")
            etRemoteProxy.setText("")
            etTlsSni.setText("")
            spDnsType.setSelection(0)
            etDns.setText("1.1.1.1")
            etNs.setText("")
            etPubkey.setText("")
            etSshHostPort.setText("127.0.0.1:22")
            etSshUser.setText("")
            etSshPass.setText("")
            etUdpgw.setText(defUdpgw)
        } else {
            editingProfileId = profile.optString("id")
            etEditProfileName.setText(profile.optString("name", "ss"))
            val savedMethod = profile.optString("method", "SlowDNS")
            usePayloadFlag = savedMethod.contains("Payload", ignoreCase = true)
            useTlsFlag = savedMethod.contains("TLS", ignoreCase = true)
            useSlowDnsFlag = savedMethod.contains("SlowDNS", ignoreCase = true)
            syncEditorMethodString()
            etCustomPayload.setText(profile.optString("payload", ""))
            etRemoteProxy.setText(profile.optString("proxy", ""))
            etTlsSni.setText(profile.optString("sni", ""))
            spDnsType.setSelection(profile.optInt("dnsTypeIdx", 0).coerceIn(0, dnsTypes.lastIndex))
            etDns.setText(profile.optString("dns", "1.1.1.1"))
            etNs.setText(profile.optString("ns", ""))
            etPubkey.setText(profile.optString("pubkey", ""))
            etSshHostPort.setText(profile.optString("sshHostPort", "127.0.0.1:22"))
            etSshUser.setText(profile.optString("user", ""))
            etSshPass.setText(profile.optString("pass", ""))
            etUdpgw.setText(profile.optString("udpgw", defUdpgw))
        }
        setV2RayEditorVisibility(false)
        updateEditorChips()
        switchNav("editor")
    }

    private fun updateEditorChips() {
        fun styleChip(btn: Button, active: Boolean) {
            btn.backgroundTintList = ColorStateList.valueOf(Color.parseColor(if (active) "#2C3545" else "#161B24"))
            btn.setTextColor(if (active) Color.WHITE else Color.parseColor("#9CA3AF"))
        }

        val isDirect = !usePayloadFlag && !useTlsFlag && !useSlowDnsFlag
        styleChip(btnMethodPayload, usePayloadFlag)
        styleChip(btnMethodTls, useTlsFlag)
        styleChip(btnMethodSlowDns, useSlowDnsFlag)
        styleChip(btnMethodDirect, isDirect)

        cardPayloadSection.visibility = if (usePayloadFlag) View.VISIBLE else View.GONE
        cardTlsSection.visibility = if (useTlsFlag) View.VISIBLE else View.GONE
        cardSlowDnsSection.visibility = if (useSlowDnsFlag) View.VISIBLE else View.GONE
    }

    private fun syncEditorMethodString() {
        val parts = mutableListOf<String>()
        if (usePayloadFlag) parts.add("Payload")
        if (useTlsFlag) parts.add("TLS")
        if (useSlowDnsFlag) parts.add("SlowDNS")
        editorMethod = if (parts.isEmpty()) "Direct" else parts.joinToString(" + ")
    }

    private fun saveEditorProfile() {
        if (editorProtocol == "V2Ray") {
            try {
                val finalJson = if (v2JsonMode) findViewById<EditText>(R.id.etV2RayJsonEditor).text.toString().trim() else V2RayConfigBuilder.buildOutboundJsonFromEditable(readV2RayFormEditable())
                val bugVal = findViewById<EditText>(R.id.etV2RayBug).text.toString().trim()
                val parsed = V2RayConfigBuilder.build(finalJson, bugVal, "")
                val prefs = getSharedPreferences("tunnel_profiles", MODE_PRIVATE)
                val arr = getProfilesArray()
                val id = editingProfileId ?: System.currentTimeMillis().toString()
                val name = etEditProfileName.text.toString().trim().ifEmpty { parsed.remarks }
                val v2MethodStr = if (v2SlowDns) "${parsed.summaryMethod} + SlowDNS" else parsed.summaryMethod
                val prevHost = (0 until arr.length()).map { arr.getJSONObject(it) }.firstOrNull { it.optString("id") == id }?.optString("v2rayHost", "") ?: ""
                val obj = JSONObject().put("id", id).put("protocol", "V2Ray").put("name", name).put("method", v2MethodStr).put("useSlowDns", v2SlowDns).put("dnsTypeIdx", spDnsType.selectedItemPosition).put("dns", etDns.text.toString().trim().ifEmpty { "8.8.8.8" }).put("ns", etNs.text.toString().trim()).put("pubkey", etPubkey.text.toString().trim()).put("v2rayLink", finalJson).put("v2rayBug", bugVal).put("v2rayHost", prevHost)
                val updated = JSONArray(); var replaced = false
                for (i in 0 until arr.length()) { val cur = arr.getJSONObject(i); if (cur.optString("id") == id) { updated.put(obj); replaced = true } else updated.put(cur) }
                val finalArr = if (replaced) updated else JSONArray().apply { put(obj); for (i in 0 until updated.length()) put(updated.getJSONObject(i)) }
                prefs.edit().putString("list", finalArr.toString()).putString("active_id", id).apply()
                Toast.makeText(this, "Profil '$name' disimpan & aktif", Toast.LENGTH_SHORT).show()
                switchNav("profil")
            } catch (ex: Exception) { Toast.makeText(this, "Error V2Ray: ${ex.message}", Toast.LENGTH_LONG).show() }
            return
        }
        val prefs = getSharedPreferences("tunnel_profiles", MODE_PRIVATE)
        val arr = getProfilesArray()
        val id = editingProfileId ?: System.currentTimeMillis().toString()
        val name = etEditProfileName.text.toString().trim().ifEmpty { "ss" }

        val obj = JSONObject().apply {
            put("id", id)
            put("protocol", editorProtocol)
            put("name", name)
            put("method", editorMethod)
            put("payload", etCustomPayload.text.toString())
            put("proxy", etRemoteProxy.text.toString().trim())
            put("sni", etTlsSni.text.toString().trim())
            put("dnsTypeIdx", spDnsType.selectedItemPosition)
            put("dns", etDns.text.toString().trim().ifEmpty { "1.1.1.1" })
            put("ns", etNs.text.toString().trim())
            put("pubkey", etPubkey.text.toString().trim())
            put("sshHostPort", etSshHostPort.text.toString().trim().ifEmpty { "127.0.0.1:22" })
            put("user", etSshUser.text.toString().trim())
            put("pass", etSshPass.text.toString().trim())
            put("udpgw", etUdpgw.text.toString().trim())
        }

        val updated = JSONArray()
        var replaced = false
        for (i in 0 until arr.length()) {
            val cur = arr.getJSONObject(i)
            if (cur.optString("id") == id) {
                updated.put(obj)
                replaced = true
            } else {
                updated.put(cur)
            }
        }
        if (!replaced) {
            val prepended = JSONArray().apply {
                put(obj)
                for (i in 0 until updated.length()) put(updated.getJSONObject(i))
            }
            prefs.edit().putString("list", prepended.toString()).putString("active_id", id).apply()
        } else {
            prefs.edit().putString("list", updated.toString()).putString("active_id", id).apply()
        }

        Toast.makeText(this, "Profil '$name' disimpan & aktif", Toast.LENGTH_SHORT).show()
        switchNav("profil")
    }

    private fun migrateLegacyConfigIfNeeded() {
        val pPrefs = getSharedPreferences("tunnel_profiles", MODE_PRIVATE)
        val arr = JSONArray(pPrefs.getString("list", "[]"))
        if (arr.length() > 0) return

        val old = getSharedPreferences("tunnel_cfg", MODE_PRIVATE)
        val oldNs = old.getString("ns", "") ?: ""
        val oldHost = old.getString("sshHostPort", "") ?: ""
        if (oldNs.isNotEmpty() || oldHost.isNotEmpty()) {
            val id = System.currentTimeMillis().toString()
            val item = JSONObject().apply {
                put("id", id)
                put("protocol", "SSH")
                put("name", "ss")
                put("method", if (oldNs.isNotEmpty()) "SlowDNS" else "Direct")
                put("dnsTypeIdx", old.getInt("dnsTypeIdx", 0))
                put("dns", old.getString("dns", "1.1.1.1"))
                put("ns", oldNs)
                put("pubkey", old.getString("pubkey", ""))
                put("sessions", old.getString("sessions", "1"))
                put("sshHostPort", oldHost.ifEmpty { "127.0.0.1:22" })
                put("user", old.getString("user", ""))
                put("pass", old.getString("pass", ""))
                put("udpgw", old.getString("udpgw", "7300"))
            }
            val newArr = JSONArray().apply { put(item) }
            pPrefs.edit().putString("list", newArr.toString()).putString("active_id", id).apply()
        }
    }

    private fun getProfilesArray(): JSONArray {
        val prefs = getSharedPreferences("tunnel_profiles", MODE_PRIVATE)
        return JSONArray(prefs.getString("list", "[]"))
    }

    private fun getActiveProfile(): JSONObject? {
        val prefs = getSharedPreferences("tunnel_profiles", MODE_PRIVATE)
        val arr = getProfilesArray()
        if (arr.length() == 0) return null
        val activeId = prefs.getString("active_id", "") ?: ""
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            if (obj.optString("id") == activeId) return obj
        }
        return arr.getJSONObject(0)
    }

    private fun setActiveProfileId(id: String) {
        getSharedPreferences("tunnel_profiles", MODE_PRIVATE).edit().putString("active_id", id).apply()
        refreshActiveProfileHomeCard()
        renderProfilesList()
    }

    private fun refreshActiveProfileHomeCard() {
        val active = getActiveProfile()
        if (active == null) {
            tvHomeProfileName.text = "Belum ada profil"
            tvHomeProfileSub.text = "Ketuk Lihat lalu + untuk membuat profil"
            tvActiveProtocolBadge.text = "SSH"
            return
        }
        val name = active.optString("name", "ss")
        val proto = active.optString("protocol", "SSH")
        val method = active.optString("method", "SlowDNS")
        val hostInfo = when {
            method.contains("SlowDNS", ignoreCase = true) -> active.optString("ns", "").ifEmpty { active.optString("sshHostPort", "") }
            proto.equals("V2Ray", ignoreCase = true) -> active.optString("v2rayBug", "").ifEmpty {
                runCatching { V2RayConfigBuilder.parseToEditable(active.optString("v2rayLink", "")).addressPort }.getOrDefault("")
            }
            active.optString("proxy", "").isNotEmpty() -> active.optString("proxy", "")
            else -> active.optString("sshHostPort", "")
        }
        tvHomeProfileName.text = name
        tvHomeProfileSub.text = if (hostInfo.isNotEmpty()) "$proto • $method ($hostInfo)" else "$proto • $method"
        tvActiveProtocolBadge.text = "$proto • $method"
    }

    private fun showQuickProfileSelector() {
        val arr = getProfilesArray()
        if (arr.length() == 0) {
            openProfileEditor(null)
            return
        }
        val names = Array(arr.length()) { idx ->
            val p = arr.getJSONObject(idx)
            "${p.optString("name")} (${p.optString("protocol", "SSH")} • ${p.optString("method", "SlowDNS")})"
        }
        val activeId = getActiveProfile()?.optString("id") ?: ""
        var checked = 0
        for (i in 0 until arr.length()) {
            if (arr.getJSONObject(i).optString("id") == activeId) checked = i
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Pilih Profil Aktif")
            .setSingleChoiceItems(names, checked) { dialog, which ->
                val chosen = arr.getJSONObject(which)
                setActiveProfileId(chosen.optString("id"))
                dialog.dismiss()
            }
            .setNeutralButton("+ Baru") { _, _ -> openProfileEditor(null) }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun getGoogleSansTypeface(): Typeface? {
        return cachedGoogleSans ?: runCatching {
            androidx.core.content.res.ResourcesCompat.getFont(this, R.font.inter_regular)
        }.getOrNull()?.also { cachedGoogleSans = it }
    }

    private fun renderProfilesList() {
        val interSemi = androidx.core.content.res.ResourcesCompat.getFont(this, R.font.inter_semibold)
        val interReg = androidx.core.content.res.ResourcesCompat.getFont(this, R.font.inter_regular)
        val jbMono = androidx.core.content.res.ResourcesCompat.getFont(this, R.font.jetbrains_mono)
        profilesContainer.removeAllViews()
        val arr = getProfilesArray()
        val activeId = getActiveProfile()?.optString("id") ?: ""

        if (arr.length() == 0) {
            val emptyTv = TextView(this).apply {
                text = "Belum ada profil.\nKetuk tombol + di pojok kanan atas untuk membuat atau mengimpor profil."
                setTextColor(Color.parseColor("#71717A"))
                textSize = 13f
                typeface = interReg
                gravity = Gravity.CENTER
                setPadding(24, 72, 24, 72)
            }
            profilesContainer.addView(emptyTv)
            return
        }

        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val id = item.optString("id")
            val name = item.optString("name", "ss")
            val proto = item.optString("protocol", "SSH")
            val method = item.optString("method", "SlowDNS")
            val isSelected = id == activeId

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(4, 34, 4, 34)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener {
                    setActiveProfileId(id)
                    Toast.makeText(this@MainActivity, "Profil '$name' aktif", Toast.LENGTH_SHORT).show()
                }
            }

            val dot = View(this).apply {
                val sz = (resources.displayMetrics.density * 7).toInt()
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                    rightMargin = (resources.displayMetrics.density * 14).toInt()
                }
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(if (isSelected) Color.parseColor("#10B981") else Color.parseColor("#27272A"))
                }
            }

            val infoCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val tvName = TextView(this).apply {
                text = name
                setTextColor(if (isSelected) Color.parseColor("#F4F4F5") else Color.parseColor("#D4D4D8"))
                textSize = 15f
                typeface = if (isSelected) interSemi else interReg
            }
            val tvSub = TextView(this).apply {
                text = "${proto.uppercase()} · ${method.uppercase()}"
                setTextColor(if (isSelected) Color.parseColor("#10B981") else Color.parseColor("#71717A"))
                textSize = 11f
                typeface = jbMono
                setPadding(0, 4, 0, 0)
            }
            infoCol.addView(tvName)
            infoCol.addView(tvSub)

            val btnDup = ImageButton(this).apply {
                setImageResource(R.drawable.ic_action_copy)
                setColorFilter(Color.parseColor("#71717A"))
                setBackgroundColor(Color.TRANSPARENT)
                setPadding(16, 16, 16, 16)
                setOnClickListener {
                    val prefs = getSharedPreferences("tunnel_profiles", MODE_PRIVATE)
                    val curArr = getProfilesArray()
                    val clone = JSONObject(item.toString()).apply {
                        put("id", System.currentTimeMillis().toString())
                        put("name", "$name (copy)")
                    }
                    curArr.put(clone)
                    prefs.edit().putString("list", curArr.toString()).apply()
                    renderProfilesList()
                }
            }

            val btnEdit = ImageButton(this).apply {
                setImageResource(R.drawable.ic_action_edit)
                setColorFilter(Color.parseColor("#A1A1AA"))
                setBackgroundColor(Color.TRANSPARENT)
                setPadding(16, 16, 16, 16)
                setOnClickListener { if (proto.equals("V2Ray", true)) openV2RayEditor(item) else openProfileEditor(item) }
            }

            val btnDel = ImageButton(this).apply {
                setImageResource(R.drawable.ic_action_delete)
                setColorFilter(Color.parseColor("#71717A"))
                setBackgroundColor(Color.TRANSPARENT)
                setPadding(16, 16, 8, 16)
                setOnClickListener {
                    val prefs = getSharedPreferences("tunnel_profiles", MODE_PRIVATE)
                    val curArr = getProfilesArray()
                    val updated = JSONArray()
                    for (j in 0 until curArr.length()) {
                        if (curArr.getJSONObject(j).optString("id") != id) {
                            updated.put(curArr.getJSONObject(j))
                        }
                    }
                    prefs.edit().putString("list", updated.toString()).apply()
                    refreshActiveProfileHomeCard()
                    renderProfilesList()
                }
            }

            row.addView(dot)
            row.addView(infoCol)
            row.addView(btnDup)
            row.addView(btnEdit)
            row.addView(btnDel)
            profilesContainer.addView(row)

            val divider = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
                setBackgroundColor(Color.parseColor("#18181B"))
            }
            profilesContainer.addView(divider)
        }
    }

    private fun showSplitModeDialog() {
        val prefs = getSharedPreferences("split_tunnel", MODE_PRIVATE)
        val currentMode = prefs.getString("mode", "all") ?: "all"
        val labels = arrayOf(
            "Semua aplikasi",
            "Kecualikan aplikasi terpilih",
            "Hanya aplikasi terpilih"
        )
        val keys = arrayOf("all", "exclude", "include")
        val checkedIdx = keys.indexOf(currentMode).coerceAtLeast(0)

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Mode")
            .setSingleChoiceItems(labels, checkedIdx) { dialog, which ->
                prefs.edit().putString("mode", keys[which]).commit()
                updateSplitTunnelLabels()
                filterInstalledApps()
                notifySplitTunnelChanged()
                dialog.dismiss()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun notifySplitTunnelChanged() {
        if (TunnelVpnService.connectionState != TunnelVpnService.STATE_DISCONNECTED) {
            val i = Intent(this, TunnelVpnService::class.java).apply {
                action = TunnelVpnService.ACTION_REBUILD_TUN
            }
            startService(i)
        }
    }

    private fun updateSplitTunnelLabels() {
        val prefs = getSharedPreferences("split_tunnel", MODE_PRIVATE)
        val mode = prefs.getString("mode", "all") ?: "all"
        val selected = prefs.getStringSet("packages", emptySet()) ?: emptySet()
        val modeTitle = when (mode) {
            "exclude" -> "Kecualikan aplikasi terpilih"
            "include" -> "Hanya aplikasi terpilih"
            else -> "Semua aplikasi"
        }
        val summary = if (mode == "all") "Semua aplikasi" else "$modeTitle (${selected.size})"
        tvSplitModeDesc.text = modeTitle
        tvSelectedAppsCount.text = "${selected.size} dipilih"
        tvMenuSplitDesc.text = summary
        valVpnSplitSub.text = summary
    }

    private fun loadInstalledAppsAsync() {
        if (appsLoaded) {
            filterInstalledApps()
            return
        }
        Thread {
            val pm = packageManager
            val packages = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            val list = ArrayList<AppEntry>()
            for (appInfo in packages) {
                if (appInfo.packageName == packageName) continue
                val isSys = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val label = try {
                    pm.getApplicationLabel(appInfo).toString()
                } catch (_: Exception) {
                    appInfo.packageName
                }
                val icon = try {
                    pm.getApplicationIcon(appInfo)
                } catch (_: Exception) {
                    resources.getDrawable(android.R.drawable.sym_def_app_icon, theme)
                }
                list.add(AppEntry(label, appInfo.packageName, icon, isSys))
            }
            list.sortBy { it.name.lowercase() }
            allInstalledApps = list
            appsLoaded = true
            uiHandler.post { filterInstalledApps() }
        }.start()
    }

    private var cachedGoogleSans: Typeface? = null

    private fun filterInstalledApps() {
        val gsTypeface = getGoogleSansTypeface()
        val q = etSearchApps.text.toString().trim().lowercase()
        val prefs = getSharedPreferences("split_tunnel", MODE_PRIVATE)
        val selected = (prefs.getStringSet("packages", emptySet()) ?: emptySet()).toMutableSet()

        filteredApps = allInstalledApps.filter { app ->
            val matchType = showSystemApps || !app.isSystem
            val matchQuery = q.isEmpty() || app.name.lowercase().contains(q) || app.pkg.lowercase().contains(q)
            matchType && matchQuery
        }.sortedWith(compareByDescending<AppEntry> { selected.contains(it.pkg) }.thenBy { it.name.lowercase() })

        lvInstalledApps.adapter = object : BaseAdapter() {
            override fun getCount(): Int = filteredApps.size
            override fun getItem(position: Int): Any = filteredApps[position]
            override fun getItemId(position: Int): Long = position.toLong()

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val app = filteredApps[position]
                val row = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(8, 22, 8, 22)
                }

                val ivIcon = ImageView(this@MainActivity).apply {
                    setImageDrawable(app.icon)
                    layoutParams = LinearLayout.LayoutParams(96, 96).apply { rightMargin = 28 }
                }

                val textCol = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val tvName = TextView(this@MainActivity).apply {
                    text = app.name
                    setTextColor(Color.WHITE)
                    textSize = 14f
                    typeface = androidx.core.content.res.ResourcesCompat.getFont(this@MainActivity, R.font.inter_medium)
                }
                val tvPkg = TextView(this@MainActivity).apply {
                    typeface = androidx.core.content.res.ResourcesCompat.getFont(this@MainActivity, R.font.jetbrains_mono_regular)
                    text = app.pkg
                    setTextColor(Color.parseColor("#9CA3AF"))
                    textSize = 11f
                    typeface = gsTypeface
                }
                textCol.addView(tvName)
                textCol.addView(tvPkg)

                val cb = CheckBox(this@MainActivity).apply {
                    isChecked = selected.contains(app.pkg)
                    buttonTintList = ColorStateList.valueOf(Color.parseColor("#38BDF8"))
                    setOnCheckedChangeListener { _, isChecked ->
                        val cur = (prefs.getStringSet("packages", emptySet()) ?: emptySet()).toMutableSet()
                        if (isChecked) cur.add(app.pkg) else cur.remove(app.pkg)
                        val editor = prefs.edit().putStringSet("packages", cur)
                        val curMode = prefs.getString("mode", "all") ?: "all"
                        if (isChecked && curMode == "all") {
                            editor.putString("mode", "exclude")
                        }
                        editor.commit()
                        updateSplitTunnelLabels()
                        notifySplitTunnelChanged()
                    }
                }

                row.setOnClickListener { cb.isChecked = !cb.isChecked }
                row.addView(ivIcon)
                row.addView(textCol)
                row.addView(cb)
                return row
            }
        }
    }

    private fun renderLogsNow() {
        val fullHtml = Html.fromHtml(TunnelLogger.getHtmlLogs(150), Html.FROM_HTML_MODE_LEGACY)
        tvLogs.text = fullHtml
        val compactHtml = Html.fromHtml(TunnelLogger.getHtmlLogs(8), Html.FROM_HTML_MODE_LEGACY)
        findViewById<TextView>(R.id.tvHomeLogs)?.text = compactHtml
        val lastLine = findViewById<TextView>(R.id.tvHomeLogs)?.text?.toString()?.lineSequence()?.lastOrNull { it.isNotBlank() } ?: "[IDLE] Tunnel standby"
        findViewById<TextView>(R.id.tvConsolePeek)?.text = lastLine
        val sup = TunnelLogger.suppressedCount
        findViewById<TextView>(R.id.tvSpamSuppressed)?.text = "$sup spam lines suppressed by Smart Log Compactor"
        findViewById<TextView>(R.id.tvSpamSuppressed)?.text = "SMART TERMINAL • $sup SPAM SUPPRESSED"
        scrollLog.post { scrollLog.fullScroll(View.FOCUS_DOWN) }
    }

    override fun onDestroy() {
        isTrafficMonitorActive = false
        TunnelVpnService.onStateChanged = null
        TunnelLogger.onLogUpdated = null
        TunnelLogger.onTelemetryUpdated = null
        reactorPulseAnimator?.cancel()
        reactorPulseAnimator = null
        uiHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
            }
        }
    }

    private fun prepareAndStartVpn() {
        requestNotificationPermissionIfNeeded()
        TunnelLogger.clear()
        TunnelLogger.log("Perangkat: ${Build.MODEL} (Android ${Build.VERSION.RELEASE} / ${Build.SUPPORTED_ABIS.firstOrNull()})", "#9CA3AF")

        val intent = VpnService.prepare(this)
        if (intent != null) {
            vpnPermissionLauncher.launch(intent)
        } else {
            startTunnelService()
        }
    }

    private fun startTunnelService() {
        val active = getActiveProfile() ?: return
        val dnsIdx = active.optInt("dnsTypeIdx", 0).coerceIn(0, dnsTypes.lastIndex)
        val globalSessions = getSharedPreferences("app_settings", MODE_PRIVATE).getInt("slowdns_sessions", 1).coerceIn(1, 16)

        val intent = Intent(this, TunnelVpnService::class.java).apply {
            action = TunnelVpnService.ACTION_START
            putExtra("profileName", active.optString("name", "ss"))
            putExtra("method", active.optString("method", "SlowDNS"))
            putExtra("useSlowDns", active.optBoolean("useSlowDns", false))
            putExtra("payload", active.optString("payload", ""))
            putExtra("proxy", active.optString("proxy", ""))
            putExtra("sni", active.optString("sni", ""))
            putExtra("dnsType", dnsTypes[dnsIdx])
            putExtra("dns", active.optString("dns", "1.1.1.1"))
            putExtra("ns", active.optString("ns", ""))
            putExtra("pubkey", active.optString("pubkey", ""))
            putExtra("sessions", globalSessions)
            putExtra("sshHostPort", active.optString("sshHostPort", "127.0.0.1:22"))
            putExtra("user", active.optString("user", ""))
            putExtra("pass", active.optString("pass", ""))
            putExtra("udpgw", active.optString("udpgw", ""))
            putExtra("protocol", active.optString("protocol", "SSH"))
            putExtra("v2rayLink", active.optString("v2rayLink", ""))
            putExtra("v2rayBug", active.optString("v2rayBug", ""))
            putExtra("v2rayHost", active.optString("v2rayHost", ""))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        updateButtonState()
    }

    private fun getMobileInterfaceIp() {
        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (inf in interfaces) {
                if (inf.name.contains("rmnet") || inf.name.contains("wlan") || inf.name.contains("ccmni")) {
                    val addrs = Collections.list(inf.inetAddresses)
                    for (addr in addrs) {
                        if (!addr.isLoopbackAddress && (addr.hostAddress?.indexOf(':') ?: -1) < 0) {
                            tvLocalIp.text = "${addr.hostAddress}"
                            return
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        tvLocalIp.text = "127.0.0.1"
    }

    override fun onResume() {
        super.onResume()
        updateButtonState()
        updateTelemetryHud()
    }

    private fun updateTelemetryHud() {
        val pPrefs = getSharedPreferences("app_settings", MODE_PRIVATE)
        val sdSess = pPrefs.getInt("slowdns_sessions", 1)
        val vpnMtu = pPrefs.getInt("vpn_mtu", 1400)
        val isConn = TunnelVpnService.connectionState == TunnelVpnService.STATE_CONNECTED
        val isLink = TunnelVpnService.connectionState == TunnelVpnService.STATE_CONNECTING

        findViewById<TextView>(R.id.tvReactorSpecs)?.text = when {
            isConn -> "$sdSess session · mtu $vpnMtu"
            isLink -> "handshaking · mtu $vpnMtu"
            else -> "tap switch to start"
        }

        val lastP = TunnelLogger.lastPingMs
        val tvLivePing = findViewById<TextView>(R.id.tvLivePing)
        val tvPingStats = findViewById<TextView>(R.id.tvPingStats)
        val tvPingDot = findViewById<TextView>(R.id.tvPingDot)
        if (lastP > 0L) {
            tvLivePing?.text = "$lastP ms"
            val jStr = String.format("%.0f", TunnelLogger.jitterMs)
            tvPingStats?.text = "jit $jStr ms"
            val dotColor = when {
                lastP < 250L -> "#10B981"
                lastP < 550L -> "#F59E0B"
                else -> "#EF4444"
            }
            tvPingDot?.setTextColor(Color.parseColor(dotColor))
        } else {
            tvLivePing?.text = "-- ms"
            tvPingStats?.text = "jit -- ms"
            tvPingDot?.setTextColor(Color.parseColor("#52525B"))
        }
    }

    private fun updateButtonState() {
        val tvHint = findViewById<TextView>(R.id.tvReactorHint)
        val tvTimer = findViewById<TextView>(R.id.tvSessionTimer)
        val ivKnob = findViewById<ImageView>(R.id.ivPillKnob)
        val heroDot = findViewById<View>(R.id.heroStatusDot)
        val headerDot = findViewById<View>(R.id.headerStatusDot)
        val slidePx = 52f * resources.displayMetrics.density

        when (TunnelVpnService.connectionState) {
            TunnelVpnService.STATE_CONNECTED -> {
                btnConnect.setBackgroundResource(R.drawable.bg_pill_switch_on)
                ivKnob?.setBackgroundResource(R.drawable.bg_pill_knob_on)
                ivKnob?.animate()?.translationX(slidePx)?.setDuration(220L)?.start()
                heroDot?.setBackgroundResource(R.drawable.bg_dot_emerald)
                headerDot?.setBackgroundResource(R.drawable.bg_dot_emerald)
                tvStatusDotLabel.text = "CONNECTED"
                tvStatusDotLabel.setTextColor(Color.parseColor("#34D399"))
                tvHint?.text = "Tunnel Active"
                tvHint?.setTextColor(Color.parseColor("#F4F4F5"))

                if (connectedStartTimeMs == 0L) connectedStartTimeMs = System.currentTimeMillis()
                if (!isTrafficMonitorActive) {
                    isTrafficMonitorActive = true
                    startRealTrafficMonitor()
                }
            }
            TunnelVpnService.STATE_CONNECTING -> {
                btnConnect.setBackgroundResource(R.drawable.bg_pill_switch_linking)
                ivKnob?.setBackgroundResource(R.drawable.bg_pill_knob_linking)
                ivKnob?.animate()?.translationX(slidePx * 0.5f)?.setDuration(220L)?.start()
                heroDot?.setBackgroundResource(R.drawable.bg_pill_knob_linking)
                headerDot?.setBackgroundResource(R.drawable.bg_pill_knob_linking)
                tvStatusDotLabel.text = "LINKING"
                tvStatusDotLabel.setTextColor(Color.parseColor("#FBBF24"))
                tvHint?.text = "Establishing Tunnel..."
                tvHint?.setTextColor(Color.parseColor("#FBBF24"))
                isTrafficMonitorActive = false
            }
            else -> {
                btnConnect.setBackgroundResource(R.drawable.bg_pill_switch_off)
                ivKnob?.setBackgroundResource(R.drawable.bg_pill_knob_off)
                ivKnob?.animate()?.translationX(0f)?.setDuration(220L)?.start()
                heroDot?.setBackgroundResource(R.drawable.bg_dot_zinc)
                headerDot?.setBackgroundResource(R.drawable.bg_dot_zinc)
                tvStatusDotLabel.text = "STANDBY"
                tvStatusDotLabel.setTextColor(Color.parseColor("#71717A"))
                tvHint?.text = "Disconnected"
                tvHint?.setTextColor(Color.parseColor("#E4E4E7"))

                isTrafficMonitorActive = false
                connectedStartTimeMs = 0L
                sessionRxBytes = 0L
                sessionTxBytes = 0L
                tvTimer?.text = "00:00:00"
                tvStatDown.text = "0 bps"
                tvStatUp.text = "0.0 MB ↑"
                tvStatDownPeak.text = "peak 0 bps"
                findViewById<TextView>(R.id.tvSessionBytes)?.text = "0.0 MB ↓"
                maxDownPeakBps = 0L
                maxUpPeakBps = 0L
            }
        }
        updateTelemetryHud()
        updateReactorPulse(TunnelVpnService.connectionState)
    }

    private fun startRealTrafficMonitor() {
        val uid = Process.myUid()
        var usingCoreStats = TunnelLogger.hasCoreTraffic
        if (usingCoreStats) {
            sessionRxBytes = TunnelLogger.tunnelRxBytes
            sessionTxBytes = TunnelLogger.tunnelTxBytes
        }
        lastRxBytes = if (usingCoreStats) TunnelLogger.tunnelRxBytes else TrafficStats.getUidRxBytes(uid).coerceAtLeast(0L)
        lastTxBytes = if (usingCoreStats) TunnelLogger.tunnelTxBytes else TrafficStats.getUidTxBytes(uid).coerceAtLeast(0L)
        lastSampleTime = System.currentTimeMillis()

        uiHandler.post(object : Runnable {
            override fun run() {
                if (!isTrafficMonitorActive) return
                val now = System.currentTimeMillis()
                val elapsedMs = (now - lastSampleTime).coerceAtLeast(1L)
                if (!usingCoreStats && TunnelLogger.hasCoreTraffic) {
                    usingCoreStats = true
                    sessionRxBytes = 0L
                    sessionTxBytes = 0L
                    lastRxBytes = 0L
                    lastTxBytes = 0L
                }
                val curRx = if (usingCoreStats) TunnelLogger.tunnelRxBytes else TrafficStats.getUidRxBytes(uid).coerceAtLeast(0L)
                val curTx = if (usingCoreStats) TunnelLogger.tunnelTxBytes else TrafficStats.getUidTxBytes(uid).coerceAtLeast(0L)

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
                tvStatUp.text = "${formatBytesShort(sessionTxBytes)} ↑"
                tvStatDownPeak.text = "peak ${formatBps(maxDownPeakBps)}"
                updateTelemetryHud()
                findViewById<TextView>(R.id.tvSessionBytes)?.text = "${formatBytesShort(sessionRxBytes)} ↓"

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
}

# Rynixx — Baseline Audit & Arsitektur Kode (Commit `f855103`)

Dokumen ini menjadi referensi tunggal seluruh struktur kode, binary native, konfigurasi Android 13–16 (HyperOS 3), dan daftar perbaikan yang telah diverifikasi 100% agar tidak perlu audit ulang dari awal saat upgrade fitur.

---

## 1. Peta File & Peran Komponen

| File | Peran Utama | Status Audit |
|---|---|---|
| `.github/workflows/build-apk.yml` | CI/CD build `libsshcore.so`, `libtun2socks.so`, `libdnstt.so`, `libxray.so`, lalu build `app-debug.apk` (Gradle 8.5, JDK 17, ABI `arm64-v8a`). **Catatan:** `dnstt.git` wajib full clone (tanpa `--depth 1`) karena server `bamsoftware.com` memakai *dumb HTTP transport*. | Verified (`f855103`) |
| `patch_dnstt.py` | Mem-patch `dnstt-client` untuk mendukung record DNS `NULL` (10), `TXT` (16), `DNSKEY` (48), `SVCB` (64), `HTTPS` (65), dan `AUTO`, serta flag `-window`, `-polllimit`, `-qname`, `-edns0`, `SetNoDelay(1,20,2,1)`, dan *adaptive polling*. | Verified (`f855103`) |
| `go-core/main.go` | Core lokal `libsshcore.so` (SSH tunnel, payload/TLS injector, SOCKS5 + UDP ASSOCIATE relay ke `udpgw`, kontrol soket abstract `REFRESH`/`STOP`). | Verified (`f855103`) |
| `app/build.gradle.kts` | `namespace = "com.rynixx.vpn"`, `compileSdk = 35`, `targetSdk = 35`, `minSdk = 24`, `abiFilters = ["arm64-v8a"]`, `useLegacyPackaging = true`. | Verified (`f855103`) |
| `app/src/main/AndroidManifest.xml` | Izin `INTERNET`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, `WAKE_LOCK`, `usesCleartextTraffic="true"`, dan `PROPERTY_SPECIAL_USE_FGS_SUBTYPE="vpn"`. | Verified (`f855103`) |
| `app/src/main/java/com/rynixx/vpn/TunnelVpnService.kt` | Layanan `VpnService`: manajemen proses native (`libdnstt.so`, `libxray.so`, `libsshcore.so`, `libtun2socks.so`), pembersihan proses anak via `/proc` + refleksi `pid`, penutupan eksplisit `LocalSocket`, cache kalibrasi QNAME/EDNS0 per `dns|ns`, Auto Ping, dan Split Tunnel. | Verified (`f855103`) |
| `app/src/main/java/com/rynixx/vpn/V2RayConfigBuilder.kt` | Parser & generator config JSON Xray untuk `vmess://`, `vless://`, `trojan://`, `ss://`, dan JSON mentah (`ws`, `tcp`, `httpupgrade`, `xhttp` + `mode`, `grpc`, `tls`, `reality`), bridge SlowDNS lokal, serta `dns.queryStrategy = "UseIPv4"`. | Verified (`f855103`) |
| `app/src/main/java/com/rynixx/vpn/MainActivity.kt` | UI utama, editor profil SSH & V2Ray, Split Tunnel app picker (dengan `cachedGoogleSans`), runtime permission `POST_NOTIFICATIONS` (API 33+), dan *real-time traffic monitor*. | Verified (`f855103`) |
| `app/src/main/java/com/rynixx/vpn/TunnelLogger.kt` | Smart Log Compactor, penyimpanan statistik ping/jitter (`lastPingMs`, `avgPingMs`, `jitterMs`), dan counter byte trafik core (`tunnelRxBytes`, `tunnelTxBytes`). | Verified (`f855103`) |

---

## 2. Daftar Perbaikan Kunci yang Sudah Dikunci (Jangan Di-revert)

1. **Android 13–16 & HyperOS 3 Compatibility**
   * `AndroidManifest.xml`: `POST_NOTIFICATIONS`, `WAKE_LOCK`, `usesCleartextTraffic="true"`, dan `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="vpn" />`.
   * `MainActivity.kt`: `requestNotificationPermissionIfNeeded()` dipanggil otomatis sebelum `VpnService.prepare(this)`.
2. **Anti-Zombie & Clean Process Lifecycle (`TunnelVpnService.kt`)**
   * `TunnelLogger.resetTelemetry()` dipanggil **sebelum** `ProcessBuilder.start()` agar byte handshake awal tidak ter-reset di tengah jalan.
   * Semua `LocalSocket` (`tunSockName`, `REFRESH`, `STOP`) ditutup eksplisit (`shutdownInput()`, `shutdownOutput()`, `close()`).
   * `stopTunnel()` mencari PID induk lewat regex `proc.toString()` + refleksi `getMethod("pid")` (tanpa memanggil stub `proc.pid()` langsung yang gagal di compileSdk 35), lalu membunuh seluruh child PID di `/proc` dengan sinyal `9`.
   * Kalibrasi QNAME/EDNS0 di-cache di memori (`cachedCalKey = "${config.dns}|${config.ns}"`) agar reconnect tidak mengulang probing 10 detik.
3. **V2Ray & Xray Config Hardening (`V2RayConfigBuilder.kt`)**
   * Default `dns` Xray memakai `"queryStrategy": "UseIPv4"` untuk mencegah delay resolusi AAAA pada tunnel IPv4.
   * Transport `xhttp` membaca parameter query `mode` (`u.params["mode"]`).
   * Parser `ss://` memvalidasi pemisah `method:password` (`require(colon > 0)`).
   * `TunnelVpnService.kt` mewajibkan `pubkey` terisi jika profil V2Ray mengaktifkan SlowDNS.
4. **UI Memory & Performance (`MainActivity.kt`)**
   * `onDestroy()` membersihkan `TunnelVpnService.onStateChanged`, `TunnelLogger.onLogUpdated`, `TunnelLogger.onTelemetryUpdated`, `reactorPulseAnimator`, dan `uiHandler`.
   * `getGoogleSansTypeface()` menyimpan cache `Typeface` agar scrolling daftar profil & Split Tunnel tidak membaca aset font berulang kali.
   * Transisi `hasCoreTraffic` me-reset `sessionRxBytes`/`sessionTxBytes` sekali saat beralih dari `TrafficStats` ke counter core agar tidak terjadi *double-count*.

---

## 3. Aturan Saat Upgrade Fitur Berikutnya

* **Jangan gunakan `proc.pid()` secara langsung** di Kotlin (Android SDK stub akan gagal saat `:app:compileDebugKotlin`). Gunakan pola refleksi + `proc.toString()` yang sudah ada di `TunnelVpnService.kt`.
* **Jangan tambahkan `--depth 1`** pada `git clone https://www.bamsoftware.com/git/dnstt.git` di `.github/workflows/build-apk.yml`.
* **Jika menambah protokol baru** (misal `UDP Custom` di `showAddProtocolPopup`), sambungkan melalui `TunnelVpnService.kt` dengan pola token generasi (`sessionToken`) dan `stopTunnel()` yang sama agar tetap bebas *zombie process*.

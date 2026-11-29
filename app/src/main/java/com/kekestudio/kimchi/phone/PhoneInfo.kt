package com.kekestudio.kimchi.phone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.Settings
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tr
import org.json.JSONArray
import org.json.JSONObject

/** 폰 상태·설정 화면·알람·손전등·앱·클립보드. 시스템 설정은 바꾸지 않고 화면만 연다 */
object PhoneInfo {

    /** 설정 화면 이름 → (보여 줄 이름, 인텐트 동작) */
    val SETTINGS: LinkedHashMap<String, Pair<String, String>> = linkedMapOf(
        "wifi" to ("📶 와이파이" to Settings.ACTION_WIFI_SETTINGS),
        "bluetooth" to ("🔵 블루투스" to Settings.ACTION_BLUETOOTH_SETTINGS),
        "mobile_data" to ("📡 모바일 데이터" to Settings.ACTION_DATA_ROAMING_SETTINGS),
        "hotspot" to ("📲 핫스팟·테더링" to "android.settings.TETHER_SETTINGS"),
        "airplane" to ("✈️ 비행기 모드" to Settings.ACTION_AIRPLANE_MODE_SETTINGS),
        "display" to ("☀️ 밝기·화면" to Settings.ACTION_DISPLAY_SETTINGS),
        "sound" to ("🔊 소리·진동" to Settings.ACTION_SOUND_SETTINGS),
        "dnd" to ("🌙 방해 금지" to "android.settings.ZEN_MODE_SETTINGS"),
        "battery" to ("🔋 배터리" to Intent.ACTION_POWER_USAGE_SUMMARY),
        "battery_saver" to ("🪫 절전 모드" to Settings.ACTION_BATTERY_SAVER_SETTINGS),
        "storage" to ("💾 저장공간" to Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
        "notifications" to ("🔔 김치 알림" to Settings.ACTION_APP_NOTIFICATION_SETTINGS),
        "app_info" to ("ℹ️ 김치 앱 정보" to Settings.ACTION_APPLICATION_DETAILS_SETTINGS),
        "apps" to ("📦 앱 목록" to Settings.ACTION_APPLICATION_SETTINGS),
        "location" to ("📍 위치" to Settings.ACTION_LOCATION_SOURCE_SETTINGS),
        "nfc" to ("💳 NFC" to Settings.ACTION_NFC_SETTINGS),
        "security" to ("🔒 보안·잠금" to Settings.ACTION_SECURITY_SETTINGS),
        "accessibility" to ("♿ 접근성" to Settings.ACTION_ACCESSIBILITY_SETTINGS),
        "language" to ("🌐 언어" to Settings.ACTION_LOCALE_SETTINGS),
        "date" to ("🕒 날짜·시간" to Settings.ACTION_DATE_SETTINGS),
        "accounts" to ("👤 계정" to Settings.ACTION_SYNC_SETTINGS),
        "developer" to ("🛠 개발자 옵션" to Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
        "about" to ("📱 휴대전화 정보" to Settings.ACTION_DEVICE_INFO_SETTINGS),
        "all" to ("⚙️ 전체 설정" to Settings.ACTION_SETTINGS),
    )

    /** 📱 폰 시트에 보이는 설정 이름(고른 앱 언어). 시트에 없는 것은 SETTINGS 의 한국어 이름 */
    fun settingLabel(ctx: Context, key: String): String = when (key) {
        "wifi" -> R.string.p_set_wifi; "bluetooth" -> R.string.p_set_bluetooth; "hotspot" -> R.string.p_set_hotspot
        "display" -> R.string.p_set_display; "sound" -> R.string.p_set_sound; "dnd" -> R.string.p_set_dnd
        "battery" -> R.string.p_set_battery; "storage" -> R.string.p_set_storage; "notifications" -> R.string.p_set_notifications
        "app_info" -> R.string.p_set_app_info; "location" -> R.string.p_set_location; "all" -> R.string.p_set_all
        else -> null
    }?.let { ctx.tr(it) } ?: SETTINGS[key]?.first.orEmpty()

    fun settingsIntent(ctx: Context, key: String): Intent? {
        val act = SETTINGS[key]?.second ?: return null
        val i = Intent(act)
        when (key) {
            "notifications" -> i.putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            "app_info" -> i.data = Uri.parse("package:" + ctx.packageName)
        }
        return i
    }

    /** 설정 화면 열기. 없는 기종이면 전체 설정으로 */
    fun openSettings(ctx: Context, key: String): String {
        val i = settingsIntent(ctx, key) ?: return "모르는 설정: $key (가능: ${SETTINGS.keys.joinToString()})"
        if (PhoneHub.start(ctx, i)) return "${SETTINGS[key]!!.first} 설정 화면을 열었음(바꾸는 건 사용자가 직접)"
        return if (PhoneHub.start(ctx, Intent(Settings.ACTION_SETTINGS))) "그 화면이 없어 전체 설정을 열었음" else "설정을 못 열었음"
    }

    // ---------- 상태 ----------
    fun batteryRows(ctx: Context): JSONArray {
        val st = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val lvl = st?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = st?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (lvl >= 0) lvl * 100 / scale else -1
        val plugged = st?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val status = st?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val temp = (st?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0
        val bm = ctx.getSystemService(BatteryManager::class.java)
        val left = if (Build.VERSION.SDK_INT >= 28) bm.computeChargeTimeRemaining() else -1
        val power = ctx.getSystemService(android.os.PowerManager::class.java)
        val rows = JSONArray()
        rows.put(row(if (pct >= 20) "🔋" else "🪫", ctx.tr(R.string.p_b_battery), if (pct >= 0) "$pct%" else ctx.tr(R.string.p_unknown)))
        rows.put(row("⚡", ctx.tr(R.string.p_b_charge), when {
            status == BatteryManager.BATTERY_STATUS_FULL -> ctx.tr(R.string.p_b_full)
            plugged != 0 -> ctx.tr(R.string.p_b_charging, when (plugged) { BatteryManager.BATTERY_PLUGGED_AC -> ctx.tr(R.string.p_b_charger); BatteryManager.BATTERY_PLUGGED_USB -> "USB"; else -> ctx.tr(R.string.p_b_wireless) }) +
                (if (left > 0) ctx.tr(R.string.p_b_left, (left / 60000).toInt()) else "")
            else -> ctx.tr(R.string.p_b_not)
        }))
        if (temp > 0) rows.put(row("🌡", ctx.tr(R.string.p_b_temp), "%.1f℃".format(temp)))
        rows.put(row("🪫", ctx.tr(R.string.p_b_saver), ctx.tr(if (power.isPowerSaveMode) R.string.p_on else R.string.p_off)))
        return rows
    }

    fun storageRows(ctx: Context): JSONArray {
        val s = StatFs(Environment.getDataDirectory().path)
        val total = s.totalBytes; val free = s.availableBytes
        val am = ctx.getSystemService(android.app.ActivityManager::class.java)
        val mi = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        return JSONArray()
            .put(row("💾", ctx.tr(R.string.p_s_storage), ctx.tr(R.string.p_s_used, PhoneFiles.sizeText(total - free), PhoneFiles.sizeText(total), ((total - free) * 100 / maxOf(total, 1)).toInt())))
            .put(row("🆓", ctx.tr(R.string.p_s_free), PhoneFiles.sizeText(free)))
            .put(row("🧠", ctx.tr(R.string.p_s_ram), ctx.tr(R.string.p_s_ram_v, PhoneFiles.sizeText(mi.availMem), PhoneFiles.sizeText(mi.totalMem))))
    }

    fun deviceRows(ctx: Context): JSONArray = JSONArray()
        .put(row("📱", ctx.tr(R.string.t_pc_model), "${Build.MANUFACTURER} ${Build.MODEL}"))
        .put(row("🤖", ctx.tr(R.string.t_pc_android), "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"))

    fun row(icon: String, label: String, value: String): JSONObject = JSONObject().put("icon", icon).put("label", label).put("value", value)

    // ---------- 알람·타이머 ----------
    /** 시계 앱에 알람·타이머를 맡긴다(시계 앱이 화면에 보여 줌) */
    fun setAlarm(ctx: Context, hour: Int, minute: Int, label: String, days: List<Int>): String {
        val i = Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, hour).putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "김치 알람" }).putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        if (days.isNotEmpty()) i.putExtra(AlarmClock.EXTRA_DAYS, ArrayList(days))
        return if (PhoneHub.start(ctx, i)) "알람 %02d:%02d 을 시계 앱에 넣었음(시계 앱 화면에서 확인)".format(hour, minute) else "시계 앱이 없어 알람을 못 넣었음"
    }

    fun setTimer(ctx: Context, seconds: Int, label: String): String {
        val i = Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "김치 타이머" }).putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        return if (PhoneHub.start(ctx, i)) "타이머 ${seconds / 60}분 ${seconds % 60}초 시작(시계 앱)" else "시계 앱이 없어 타이머를 못 맞췄음"
    }

    fun showAlarms(ctx: Context): String = if (PhoneHub.start(ctx, Intent(AlarmClock.ACTION_SHOW_ALARMS))) "시계 앱 알람 목록을 열었음" else "시계 앱이 없음"

    // ---------- 손전등 ----------
    @Volatile var torchOn = false
    fun torch(ctx: Context, on: Boolean): String {
        val cm = ctx.getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            ?: return "이 폰은 손전등(플래시)이 없음"
        return runCatching { cm.setTorchMode(id, on); torchOn = on; if (on) "🔦 손전등 켰음" else "손전등 껐음" }
            .getOrElse { "손전등을 못 켰음(카메라 사용 중일 수 있음)" }
    }

    // ---------- 앱 ----------
    data class App(val label: String, val pkg: String)

    fun apps(ctx: Context): List<App> {
        val pm = ctx.packageManager
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(q, 0).map { App(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .distinctBy { it.pkg }.sortedBy { it.label }
    }

    /** 이름으로 앱 찾기: 같은 이름 > 앞이 같음 > 들어감 > 패키지 이름 */
    fun findApps(ctx: Context, name: String): List<App> {
        val n = name.trim().lowercase().replace(" ", "")
        if (n.isEmpty()) return emptyList()
        val all = apps(ctx)
        fun key(a: App) = a.label.lowercase().replace(" ", "")
        return (all.filter { key(it) == n } + all.filter { key(it).startsWith(n) } + all.filter { key(it).contains(n) } +
            all.filter { it.pkg.lowercase().contains(n) }).distinct()
    }

    fun openApp(ctx: Context, pkg: String): Boolean {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return PhoneHub.start(ctx, i)
    }

    // ---------- 클립보드(앱이 화면에 있을 때만 읽힌다) ----------
    fun clipRead(ctx: Context): String = PhoneHub.onUi {
        val cm = (PhoneHub.activity ?: ctx).getSystemService(ClipboardManager::class.java)
        val c = cm.primaryClip
        if (c == null || c.itemCount == 0) "" else c.getItemAt(0).coerceToText(ctx)?.toString().orEmpty()
    }.orEmpty()

    fun clipCopy(ctx: Context, text: String) {
        PhoneHub.onUi { (PhoneHub.activity ?: ctx).getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("김치", text)) }
    }
}

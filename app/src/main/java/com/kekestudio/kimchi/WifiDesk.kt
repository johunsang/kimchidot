package com.kekestudio.kimchi

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject

/**
 * 와이파이를 설정 화면으로 넘기지 않고 대화에서 바로 다룬다
 * (2026-11-20 사용자 "와이파이 켜져·꺼져도 설정을 여는 게 아니라 우리가 직접", "리스트를 보여줘, 연결해줘").
 * - 목록: 주변 와이파이를 직접 찾아 대화에 보여 주고, 누르면 연결 부탁이 된다.
 * - 연결: 이름(과 비밀번호)으로 폰에 저장한다. 저장 확인 창 하나는 안드로이드가 띄운다(앱이 건너뛸 수 없음).
 * - 켜기·끄기: 안드로이드 10부터 앱이 직접 못 바꾼다 → 앱 위에 뜨는 와이파이 창(설정 앱으로 넘어가지 않음)을 띄운다.
 */
internal object WifiDesk {
    sealed class Ask {
        object Nearby : Ask()
        data class Switch(val on: Boolean) : Ask()
        data class Join(val name: String, val password: String) : Ask()
    }

    private val wifi = Regex("""와이파이|wi-?fi|무선\s*인터넷|무선랜""", RegexOption.IGNORE_CASE)
    private val list = Regex("""목록|리스트|뭐\s*있|뭐가\s*있|찾아|검색|보여|잡히""")
    private val off = Regex("""꺼|끄|off""", RegexOption.IGNORE_CASE)
    private val on = Regex("""켜|on""", RegexOption.IGNORE_CASE)
    private val join = Regex("""연결|접속|붙어|잡아""")
    private val other = Regex("""비밀번호\s*(?:뭐|알려|찾)|속도|느려|안\s*돼|왜|방법|어떻게|공유기""")
    private val pass = Regex("""(?:비밀번호|비번|암호|패스워드)\s*(?:는|은|:)?\s*([^\s,]{8,63})""")

    fun parse(text: String): Ask? {
        val t = text.trim()
        if (t.length > 80 || !wifi.containsMatchIn(t) || other.containsMatchIn(t)) return null
        if (join.containsMatchIn(t)) {
            val password = pass.find(t)?.groupValues?.get(1).orEmpty().removeSuffix("로").removeSuffix("으로")
            // ‘이름’ 또는 와이파이 앞의 낱말이 이름
            val quoted = Regex("""[‘'"“]([^’'"”]{1,32})[’'"”]""").find(t)?.groupValues?.get(1)
            val name = quoted ?: t.substringBefore(wifi.find(t)!!.value).trim().removeSuffix("의").trim()
            return if (name.isEmpty()) Ask.Nearby else Ask.Join(name, password)
        }
        if (list.containsMatchIn(t)) return Ask.Nearby
        if (off.containsMatchIn(t)) return Ask.Switch(false)
        if (on.containsMatchIn(t)) return Ask.Switch(true)
        return null
    }

    private fun manager(ctx: Context) = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private fun reply(say: String, step: String, vararg cards: JSONObject) = Reply(say, JSONArray().apply { cards.forEach { put(it) } }, listOf(step))
    private fun choices(question: String, options: List<String>) =
        JSONObject().put("type", "choices").put("question", question).put("options", JSONArray(options)).put("recommend", -1)

    fun run(ctx: Context, ask: Ask, onStep: (String) -> Unit): Reply = when (ask) {
        is Ask.Nearby -> nearby(ctx, onStep)
        is Ask.Switch -> switch(ctx, ask.on, onStep)
        is Ask.Join -> connect(ctx, ask, onStep)
    }

    private data class Net(val name: String, val level: Int, val locked: Boolean)

    @Suppress("DEPRECATION")
    private fun scan(ctx: Context): List<Net>? {
        // 권한이 없으면 "허용하고 다시 말해 주세요"로 넘기지 않고 그 자리에서 묻는다
        if (!Perms.ensure(ctx, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), "📍 지금 위치")) return null
        val m = manager(ctx)
        runCatching { m.startScan() }
        Thread.sleep(2500)
        val found = runCatching { m.scanResults }.getOrNull() ?: return null
        return found.filter { !it.SSID.isNullOrBlank() }.groupBy { it.SSID }.map { (name, same) ->
            Net(name, same.maxOf { it.level }, same.any { Regex("WPA|WEP|SAE|EAP").containsMatchIn(it.capabilities.orEmpty()) })
        }.sortedByDescending { it.level }
    }

    @Suppress("DEPRECATION")
    private fun current(ctx: Context): String = runCatching { manager(ctx).connectionInfo?.ssid.orEmpty().trim('"').takeIf { it != "<unknown ssid>" }.orEmpty() }.getOrDefault("")

    private fun nearby(ctx: Context, onStep: (String) -> Unit): Reply {
        val step = "주변 와이파이 찾기"; onStep(step)
        val m = manager(ctx)
        if (!m.isWifiEnabled) return reply("와이파이가 꺼져 있어서 주변을 찾을 수 없어요. 켜 드릴까요?", step, choices("와이파이를 켤까요?", listOf("와이파이 켜줘", "괜찮아")))
        val nets = scan(ctx) ?: return reply("위치 권한이 없으면 안드로이드가 주변 와이파이 이름을 알려 주지 않아요. 권한 창에서 허용해 주시면 바로 찾아 드릴게요.", step)
        if (nets.isEmpty()) return reply("주변에서 와이파이를 찾지 못했어요. 폰의 위치가 꺼져 있으면 목록이 비어요.", step)
        val now = current(ctx)
        val lines = nets.take(8).joinToString("\n") { n ->
            val bars = when { n.level >= -55 -> "강함"; n.level >= -70 -> "보통"; else -> "약함" }
            "${if (n.name == now) "✅" else if (n.locked) "🔒" else "🔓"} ${n.name} · $bars${if (n.name == now) " · 연결됨" else ""}"
        }
        val options = nets.filter { it.name != now }.take(4).map { "‘${it.name}’ 와이파이에 연결해줘" } + "괜찮아"
        return reply("주변 와이파이 ${nets.size}개를 찾았어요.${if (now.isNotEmpty()) " 지금은 ‘$now’에 연결돼 있어요." else ""}\n$lines\n어디에 연결해 드릴까요?", step,
            choices("어디에 연결할까요?", options))
    }

    private fun switch(ctx: Context, on: Boolean, onStep: (String) -> Unit): Reply {
        val word = if (on) "켜기" else "끄기"
        val step = "와이파이 $word"; onStep(step)
        val m = manager(ctx)
        if (m.isWifiEnabled == on) return reply("와이파이는 이미 ${if (on) "켜져" else "꺼져"} 있어요." + if (on) " 주변 와이파이를 보여 드릴까요?" else "", step,
            *(if (on) arrayOf(choices("주변 와이파이를 볼까요?", listOf("와이파이 목록 보여줘", "괜찮아"))) else emptyArray()))
        // 안드로이드 10부터 일반 앱은 와이파이를 직접 켜고 끌 수 없다 → 설정 앱으로 넘기지 않고 앱 위에 뜨는 창만 띄운다
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && runCatching { m.setWifiEnabled(on) }.getOrDefault(false))
            return reply("와이파이를 ${if (on) "켰어요" else "껐어요"}.", step)
        val shown = com.kekestudio.kimchi.phone.PhoneHub.start(ctx, Intent(Settings.Panel.ACTION_WIFI))
        return reply(if (shown) "안드로이드가 앱이 와이파이를 직접 ${if (on) "켜는" else "끄는"} 걸 막아 둬서, 바로 누를 수 있는 와이파이 창을 띄웠어요. 스위치만 한 번 눌러 주세요."
            else "이 폰에서는 와이파이를 제가 직접 ${if (on) "켤" else "끌"} 수 없어요.", step)
    }

    private fun connect(ctx: Context, ask: Ask.Join, onStep: (String) -> Unit): Reply {
        val step = "‘${ask.name}’ 와이파이 연결"; onStep(step)
        if (current(ctx) == ask.name) return reply("이미 ‘${ask.name}’에 연결돼 있어요.", step)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return reply("이 폰의 안드로이드 버전에서는 와이파이 연결을 제가 대신 할 수 없어요.", step)
        val seen = scan(ctx)?.firstOrNull { it.name.equals(ask.name, ignoreCase = true) }
        val name = seen?.name ?: ask.name
        if (seen?.locked != false && ask.password.isEmpty())
            return reply("‘$name’${if (seen == null) "은 지금 주변에서 안 보여요. 그래도 연결하려면" else "은 비밀번호가 있는 와이파이예요."} 비밀번호를 이렇게 알려 주세요: “$name 와이파이 비번 ○○○○로 연결해줘”", step)
        val suggestion = WifiNetworkSuggestion.Builder().setSsid(name).apply { if (ask.password.isNotEmpty()) setWpa2Passphrase(ask.password) }.build()
        val save = Intent(Settings.ACTION_WIFI_ADD_NETWORKS).putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, arrayListOf(suggestion))
        if (!com.kekestudio.kimchi.phone.PhoneHub.start(ctx, save)) return reply("‘$name’ 연결 창을 띄우지 못했어요.", step)
        return reply("‘$name’ 와이파이를 폰에 저장하는 확인 창을 띄웠어요. ‘저장’만 누르면 바로 연결돼요.", step)
    }
}

package com.kekestudio.kimchi

import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.kekestudio.kimchi.Prefs.chatJson
import com.kekestudio.kimchi.Prefs.gptKey
import com.kekestudio.kimchi.Prefs.gptModel
import com.kekestudio.kimchi.Prefs.oauthEmail
import com.kekestudio.kimchi.Prefs.oauthLoggedIn
import com.kekestudio.kimchi.Prefs.userName
import com.kekestudio.kimchi.Prefs.ttsStyle
import com.kekestudio.kimchi.Prefs.ttsVoice
import com.kekestudio.kimchi.Prefs.appLock
import com.kekestudio.kimchi.Prefs.autoPayLimit
import com.kekestudio.kimchi.Prefs.mcpUrl
import com.kekestudio.kimchi.Prefs.mcpToken
import com.kekestudio.kimchi.Prefs.agentName
import com.kekestudio.kimchi.Prefs.briefingOn
import com.kekestudio.kimchi.Prefs.briefingHour
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.pill
import com.kekestudio.kimchi.Ui.regular
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text
import com.kekestudio.kimchi.Ui.iconBtn

/**
 * AI 연결·모델 설정(따로 뽑은 화면): ① 어느 AI 를 쓸지 고르기 → ② 연결(ChatGPT 로그인 또는 내 API 키) → ③ 모델.
 * 키는 폰 금고에만 두고 다시 보여 주지 않는다. 쓴 만큼 그 AI 회사에 직접 낸다.
 */
class AiModelActivity : AppCompatActivity() {
    private val demo get() = BuildConfig.DEBUG && getSharedPreferences("kimchi_prefs", MODE_PRIVATE).getBoolean("demo_capture", false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!BuildConfig.DEBUG) window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        draw()
    }

    private fun field(hint: String, value: String, secret: Boolean = false) = EditText(this).apply {
        this.hint = hint; setText(value); typeface = regular(); textSize = 16f
        setTextColor(c(R.color.ink)); setHintTextColor(c(R.color.sub))
        background = round(c(R.color.card), dp(14).toFloat()); setPadding(dp(14), dp(12), dp(14), dp(12))
        inputType = if (secret) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_CLASS_TEXT
    }

    private var oauthSeenAt = System.currentTimeMillis()
    override fun onResume() {
        super.onResume()
        // 브라우저에서 로그인하는 동안 이 화면이 다시 만들어졌어도 돌아오면 연결됨으로 보이게
        if (OAuthManager.doneAt > oauthSeenAt) { oauthSeenAt = OAuthManager.doneAt; runCatching { draw() } }
    }

    private fun draw() {
        val box = Ui.vbox(this).apply { setPadding(dp(20), dp(12), dp(20), dp(30)) }
        fun gap() = lp(MATCH, WRAP).apply { topMargin = dp(12) }
        val top = Ui.hbox(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(iconBtn(R.drawable.ic5_arrow_left, tr(R.string.s_back)) { finish() }, lp(dp(44), dp(44)).apply { marginEnd = dp(10) })
        top.addView(text("AI 연결·모델", 22f, c(R.color.ink), true), lp(0, WRAP, 1f))
        box.addView(top)
        box.addView(text("쓸 AI 를 고르고 내 계정이나 키로 연결해요. 쓴 만큼 그 회사에 직접 내요.", 14f, c(R.color.sub)), gap())
        var saveOpenAi: (() -> Unit)? = null
        // 🧠 AI 고르기: GPT 말고 제미나이·클로드·딥시크(각자 API 키, 폰 금고에만)
        box.addView(text(tr(R.string.s_ai), 14f, c(R.color.sub), true), gap().apply { topMargin = dp(4) })
        val prov = Ui.hbox(this)
        AiProviders.ALL.forEach { p ->
            val on = AiProviders.current(this) == p.id
            // 로고 + 이름 버튼
            val b = Ui.vbox(this).apply {
                gravity = android.view.Gravity.CENTER; setPadding(dp(6), dp(10), dp(6), dp(8))
                background = round(if (on) c(R.color.soft) else c(R.color.card), dp(16).toFloat(), if (on) c(R.color.brand) else c(R.color.line), if (on) dp(2) else dp(1))
                setOnClickListener { AiProviders.setCurrent(this@AiModelActivity, p.id); draw() }
            }
            b.addView(android.widget.ImageView(this).apply { setImageResource(p.logo); scaleType = android.widget.ImageView.ScaleType.FIT_CENTER }, Ui.lp(dp(34), dp(34)))
            b.addView(text(p.label, 13f, c(R.color.ink), on).apply { gravity = android.view.Gravity.CENTER; setPadding(0, dp(4), 0, 0) })
            prov.addView(b, Ui.lp(0, -2, 1f).apply { marginEnd = dp(6) })
        }
        box.addView(prov, gap())
        if (AiProviders.current(this) == "openai") {
            box.addView(text("ChatGPT 연결", 14f, c(R.color.sub), true), gap().apply { topMargin = dp(20) })
            if (oauthLoggedIn) {
                box.addView(text("✔ ${if (demo) tr(R.string.s_connected) else oauthEmail.ifEmpty { tr(R.string.s_connected) }}", 16f, c(R.color.ok), true), gap())
                box.addView(pill(tr(R.string.s_logout), c(R.color.card), c(R.color.sub)) { OAuthManager.logout(this); draw() }, gap())
            } else {
                box.addView(pill(tr(R.string.s_chatgpt_login), c(R.color.brand), 0xFFFFFFFF.toInt()) {
                    OAuthManager.login(this) { ok, msg ->
                        runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show(); draw() }
                    }
                }, gap())
            }
            val saved = gptKey
            val key = field(if (saved.isNotEmpty()) tr(R.string.s_key_saved, saved.takeLast(4)) else tr(R.string.s_key_or), "", secret = true)
            box.addView(key, gap())
            if (saved.isNotEmpty()) box.addView(pill(tr(R.string.s_key_clear), c(R.color.card), c(R.color.sub)) { gptKey = ""; draw() }, gap())
            box.addView(text(tr(R.string.s_model), 14f, c(R.color.sub), true), gap())
            // 모델 드롭다운: 로그인·키로 쓸 수 있는 목록을 받아 채운다
            val models = (listOf(gptModel) + ModelList.DEFAULTS).distinct().toMutableList()
            val adapter = android.widget.ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, models)
            val model = android.widget.Spinner(this).apply {
                this.adapter = adapter
                background = round(c(R.color.card), dp(14).toFloat(), c(R.color.line), dp(1))
                setPadding(dp(6), dp(6), dp(6), dp(6))
            }
            box.addView(model, gap().apply { height = dp(52) })
            Thread {
                val list = ModelList.fetch(this)
                runOnUiThread {
                    if (isFinishing) return@runOnUiThread
                    val cur = model.selectedItem as? String ?: gptModel
                    models.clear(); models.addAll((listOf(cur) + ModelList.DEFAULTS + list.sortedDescending()).distinct())
                    adapter.notifyDataSetChanged()
                    model.setSelection(models.indexOf(cur).coerceAtLeast(0))
                }
            }.start()
            saveOpenAi = { key.text.toString().trim().takeIf { it.isNotEmpty() }?.let { gptKey = it }; gptModel = (model.selectedItem as? String)?.ifEmpty { null } ?: "gpt-6.1-terra" }
        }
        val cur = AiProviders.ALL.first { it.id == AiProviders.current(this) }
        if (cur.id != "openai") {
            val savedK = AiProviders.key(this, cur.id)
            val pk = field(if (savedK.isNotEmpty()) tr(R.string.s_pkey_saved, cur.label, savedK.takeLast(4)) else tr(R.string.s_pkey, cur.label, cur.keyHint), "", secret = true)
            box.addView(pk, gap())
            // 엑사원: 키를 스크립트로 자동 발급(가입·로그인만 사용자, AI 는 끼지 않음). 한 달 만료 때도 여기서 다시
            if (cur.id == "exaone") box.addView(Ui.run { pill(tr(R.string.ex_auto_btn), c(R.color.brand), 0xFFFFFFFF.toInt()) {
                startActivity(ExaoneSetup.startIntent(this@AiModelActivity)); finish()
            } }, gap())
            // 제미나이·클로드·딥시크: 키 화면을 열고, 복사하면 알아서 연결(AiKeyAssist). 이미 복사해 뒀으면 한 번에 붙여 넣어 연결
            if (AiKeyAssist.supports(cur.id)) {
                box.addView(text(tr(R.string.ak_steps, cur.label), 13f, c(R.color.sub)), gap())
                box.addView(pill(tr(R.string.ak_btn), c(R.color.brand), 0xFFFFFFFF.toInt()) { AiKeyAssist.begin(this, cur.id); finish() }, gap())
                box.addView(pill(tr(R.string.ak_paste), c(R.color.card), c(R.color.ink)) {
                    val k = AiKeyAssist.fromClipboard(this, cur.id)
                    if (k == null) Toast.makeText(this, tr(R.string.ak_paste_none, cur.label), Toast.LENGTH_LONG).show()
                    else AiKeyAssist.connect(this, cur.id, k) { ok, model ->
                        if (ok) getSystemService(android.content.ClipboardManager::class.java)?.let { AiKeyAssist.clearClip(it) }
                        Toast.makeText(this, if (ok) tr(R.string.ak_done, cur.label, model) else tr(R.string.ak_fail, cur.label), Toast.LENGTH_LONG).show(); draw()
                    }
                }, gap())
            }
            // 모델 드롭다운: 키로 받은 목록, 최신이 맨 위
            box.addView(text(tr(R.string.s_pmodel, cur.label), 13f, c(R.color.sub), true), gap())
            val mlist = (listOf(AiProviders.model(this, cur.id)) + AiProviders.defaults(cur.id)).distinct().toMutableList()
            val madapter = android.widget.ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, mlist)
            var userPicked = false
            val pm = android.widget.Spinner(this).apply {
                this.adapter = madapter; background = round(c(R.color.card), dp(14).toFloat(), c(R.color.line), dp(1)); setPadding(dp(6), dp(6), dp(6), dp(6))
                onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(p: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                        if (!userPicked) { userPicked = true; return }
                        AiProviders.setModel(this@AiModelActivity, cur.id, mlist[pos]); AiProviders.setManual(this@AiModelActivity, cur.id, true); Toast.makeText(this@AiModelActivity, tr(R.string.s_model_toast, mlist[pos]), Toast.LENGTH_SHORT).show()
                    }
                    override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
                }
            }
            box.addView(pm, gap().apply { height = dp(52) })
            if (AiProviders.key(this, cur.id).isNotEmpty()) Thread {
                val l = AiProviders.sortedModels(cur.id, AiProviders.models(this, cur.id))
                runOnUiThread {
                    if (isFinishing || l.isEmpty()) return@runOnUiThread
                    val sel = AiProviders.model(this, cur.id)
                    mlist.clear(); mlist.addAll((l + AiProviders.defaults(cur.id) + sel).distinct()); madapter.notifyDataSetChanged()
                    userPicked = false; pm.setSelection(mlist.indexOf(sel).coerceAtLeast(0))
                }
            }.start()
            val r = Ui.hbox(this)
            r.addView(pill(tr(R.string.s_key_model_save), c(R.color.ink), c(R.color.bg)) {
                pk.text.toString().trim().takeIf { it.isNotEmpty() }?.let { AiProviders.setKey(this, cur.id, it) }
                val typedModel = AiProviders.isManual(this, cur.id)
                Thread {
                    val l = AiProviders.models(this, cur.id)
                    // 모델을 직접 바꾸지 않았으면 그 회사의 최신 모델로
                    val newest = if (!typedModel) AiProviders.latest(cur.id, l) else null
                    newest?.let { AiProviders.setModel(this, cur.id, it) }
                    runOnUiThread {
                        Toast.makeText(this, if (l.isEmpty()) tr(R.string.s_key_check_fail) else tr(R.string.s_key_check_ok, AiProviders.model(this, cur.id)), Toast.LENGTH_LONG).show(); draw()
                    }
                }.start()
            }, Ui.lp(0, -2, 1f).apply { marginEnd = dp(6) })
            r.addView(pill(tr(R.string.s_key_where), c(R.color.card), c(R.color.ink)) { Browser.openInternal(this, cur.keyUrl) }, Ui.lp(0, -2, 1f))
            box.addView(r, gap())
            box.addView(text(tr(R.string.s_ai_note), 12f, c(R.color.sub)), gap())
        }


        val page = Ui.vbox(this).apply { setBackgroundColor(c(R.color.bg)); fitsSystemWindows = true }
        page.addView(ScrollView(this).apply { addView(box) }, lp(MATCH, 0, 1f))
        saveOpenAi?.let { save ->
            page.addView(pill(tr(R.string.s_save), c(R.color.brand), 0xFFFFFFFF.toInt()) { save(); Toast.makeText(this, tr(R.string.s_saved), Toast.LENGTH_SHORT).show(); finish() },
                lp(MATCH, dp(52)).apply { setMargins(dp(20), dp(10), dp(20), dp(12)) })
        }
        setContentView(page)
    }
}

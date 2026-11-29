package com.kekestudio.kimchi

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.os.Handler
import android.os.Looper
import java.util.Locale

/**
 * 무료 음성 대화: 폰에 들어 있는 음성 인식(SpeechRecognizer)과 음성 합성(TextToSpeech)만 쓴다.
 * 외부 유료 음성 API 없음. 대화 모드에서는 답을 읽어 준 뒤 다시 듣는다.
 */
class Voice(
    private val ctx: Context,
    private val onHeard: (String) -> Unit,
    private val onState: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private var rec: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    var talkMode = false
        private set

    init {
        tts = TextToSpeech(ctx) { st ->
            if (st == TextToSpeech.SUCCESS) {
                VoiceStyle.apply(ctx, tts)
                ttsReady = true
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) { main.post { onState("speaking") } }
            override fun onDone(id: String?) { main.post { onState("idle"); if (talkMode) listen() } }
            @Deprecated("old") override fun onError(id: String?) { main.post { onState("idle") } }
        })
    }

    fun setTalkMode(on: Boolean) {
        talkMode = on
        if (on) listen() else { stopListening(false); tts?.stop(); onState("idle") }
    }

    /** 이어서 듣는 동안 모은 말(폰 인식기는 잠깐 쉬면 끊으므로 여러 번 이어 듣는다) */
    private val buf = StringBuilder()
    private var emptyTries = 0
    private var active = false
    /** 한 토막을 받은 뒤 이만큼 새 말이 없으면 끝난 걸로 보고 보낸다 */
    private val GAP_MS = 2200L
    private val doneIfQuiet = Runnable { if (active && buf.isNotEmpty()) { rec?.cancel(); finish() } }

    fun listen() {
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) { onState("unavailable"); return }
        tts?.stop()
        buf.clear(); emptyTries = 0; active = true
        startRec()
        onState("listening")
    }

    private fun startRec() {
        if (rec == null) rec = SpeechRecognizer.createSpeechRecognizer(ctx).apply { setRecognitionListener(listener) }
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Lang.speechTag(ctx))
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            // 말 사이 쉼을 길게 봐 달라고 요청(무시하는 기기도 있어 아래에서 이어 듣기로 한 번 더 막는다)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 4000L)
        rec?.cancel()
        rec?.startListening(i)
    }

    /** 모은 말을 보낸다 */
    private fun finish() {
        main.removeCallbacks(doneIfQuiet)
        active = false
        val said = buf.toString().trim(); buf.clear()
        onState("idle")
        when {
            said.isEmpty() -> if (talkMode) main.postDelayed({ if (talkMode) listen() }, 400)
            talkMode && (said == "그만" || said.startsWith("대화 끝") || said == "종료") -> setTalkMode(false)
            else -> onHeard(said)
        }
    }

    /** send=true 면 지금까지 들은 말을 보낸다(마이크를 다시 눌러 끝낼 때) */
    fun stopListening(send: Boolean = true) {
        main.removeCallbacks(doneIfQuiet)
        rec?.cancel()
        if (send && active && buf.isNotEmpty()) finish() else { active = false; buf.clear(); onState("idle") }
    }

    fun speak(text: String) {
        VoiceStyle.apply(ctx, tts)
        if (!ttsReady || text.isBlank()) { if (talkMode) listen(); return }
        // 이모지·기호는 빼고 읽는다
        val clean = text.replace(Regex("[\\p{So}\\p{Cn}✔✕➤]"), " ").replace(Regex("\\s+"), " ").trim()
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "say-${System.currentTimeMillis()}")
    }

    fun release() { rec?.destroy(); rec = null; tts?.shutdown(); tts = null }

    private val listener = object : RecognitionListener {
        override fun onResults(b: Bundle?) {
            if (!active) return
            val said = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
            if (said.isNotEmpty()) { if (buf.isNotEmpty()) buf.append(' '); buf.append(said); emptyTries = 0 }
            if (buf.isEmpty()) { finish(); return }
            // 한 토막 받음: 이어서 더 듣고, 잠깐(약 2초) 새 말이 없으면 보낸다
            onState("partial:$buf")
            startRec()
            main.removeCallbacks(doneIfQuiet); main.postDelayed(doneIfQuiet, GAP_MS)
        }
        override fun onPartialResults(b: Bundle?) {
            val p = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (p.isBlank()) return
            main.removeCallbacks(doneIfQuiet)   // 다시 말하는 중
            onState("partial:" + (if (buf.isEmpty()) p else "$buf $p"))
        }
        override fun onError(error: Int) {
            if (!active) return
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { active = false; onState("noperm"); return }
            val quiet = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            when {
                buf.isNotEmpty() -> finish()                       // 이어 듣다 조용해짐 → 보냄
                quiet && emptyTries < 2 -> { emptyTries++; startRec() }   // 아직 말을 시작 안 함 → 조금 더 기다림
                else -> finish()
            }
        }
        override fun onReadyForSpeech(p: Bundle?) {}
        override fun onBeginningOfSpeech() { main.removeCallbacks(doneIfQuiet) }
        override fun onRmsChanged(v: Float) {}
        override fun onBufferReceived(b: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(t: Int, p: Bundle?) {}
    }
}

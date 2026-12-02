package com.kekestudio.kimchi

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kekestudio.kimchi.pc.PcComms
import com.kekestudio.kimchi.pc.PcLink
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * PC↔폰 실제 왕복 시험을 위한 준비(직접 설치판 시험폰에서만 손으로 돌린다. 자동 시험 묶음에 넣지 않는다).
 * QR 은 카메라로 찍어야 짝이 맺어지는데 시험에서는 찍을 수 없어, 시험 코드가 같은 함수(PcLink.link)를 부른다.
 *   -e do ai -e key <키>        : 시험용 AI(딥시크) 연결
 *   -e do pair -e code <8자> -e pc <PC 아이디>
 *   -e do allow -e pc <PC 아이디> [-e on false]
 *   -e do unpair -e pc <PC 아이디>
 *   -e do name -e value <이름>   : 사용자 이름 되돌리기
 *   -e do list
 */
@RunWith(AndroidJUnit4::class)
class PcE2eSetup {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun arg(k: String) = InstrumentationRegistry.getArguments().getString(k).orEmpty()
    private fun out(s: String) { val b = android.os.Bundle(); b.putString("e2e", s); InstrumentationRegistry.getInstrumentation().sendStatus(0, b) }

    @Test fun run() {
        assumeTrue("do 인자가 없으면 아무것도 하지 않는다", arg("do").isNotEmpty())
        try { when (arg("do")) {
            "ai" -> { AiProviders.setKey(ctx, "deepseek", arg("key")); AiProviders.setCurrent(ctx, "deepseek")
                val l = AiProviders.models(ctx, "deepseek"); AiProviders.latest("deepseek", l)?.let { AiProviders.setModel(ctx, "deepseek", it) }
                out("ai connected=" + AiProviders.connected(ctx) + " models=" + l.size + " model=" + AiProviders.model(ctx, "deepseek")) }
            "pair" -> { val pc = PcLink.link(ctx, arg("code"), arg("pc")); out("paired " + pc.name + " code=" + PcLink.safetyCode(ctx, pc.id)) }
            "allow" -> { PcComms.setAllowed(ctx, arg("pc"), arg("on") != "false"); out("allowed=" + PcComms.allowed(ctx, arg("pc")) + " canSend=" + Sms.canSend(ctx) + " canRead=" + Sms.canRead(ctx) + " canCall=" + PcComms.canCall(ctx) + " aitel=" + AiTel.configured(ctx)) }
            "unpair" -> { PcLink.unlink(ctx, arg("pc")); out("left=" + PcLink.list(ctx).size) }
            // 시험 중 대화가 처음 설정의 "이름"으로 잘못 들어갔을 때 되돌린다
            "name" -> { Prefs.run { ctx.userName = arg("value") }; out("name=[" + Prefs.run { ctx.userName } + "]") }
            "list" -> out(PcLink.list(ctx).joinToString { it.id + ":" + it.name + ":" + PcComms.allowed(ctx, it.id) }.ifEmpty { "(없음)" } + " ai=" + AiProviders.connected(ctx) + ":" + AiProviders.current(ctx))
        } } finally {
            // 설정 저장(apply)은 뒤에서 쓰인다: 시험 프로세스가 끝나기 전에 디스크에 내려가게 한다
            ctx.getSharedPreferences("kimchi_prefs", android.content.Context.MODE_PRIVATE).edit().commit(); Thread.sleep(800)
        }
    }
}

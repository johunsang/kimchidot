package com.kekestudio.kimchi

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** 막힌 방법을 되풀이하면 앱이 알려 주고, 시간이 끝나면 바로 알린 뒤 오래 기다리지 않고 끝낸다(가짜 AI, 실제 AI·인터넷 안 씀) */
@RunWith(AndroidJUnit4::class)
class AgentStuckTest {
    @After fun reset() { TestFlags.fakeAi = null; TestFlags.timeDiv = 1 }

    @Test fun repeatedSameCallIsToldToChangeAndTimeUpEndsQuickly() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val seen = java.util.concurrent.CopyOnWriteArrayList<String>()
        var n = 0; var wrapAsked = 0L
        TestFlags.timeDiv = 30   // 210초 → 7초, 마무리 기다림 40초 → 1초
        TestFlags.fakeAi = { input, withTools ->
            seen.add(input.toString())
            if (!withTools) { wrapAsked = SystemClock.elapsedRealtime(); SystemClock.sleep(60000); JSONArray() }   // 마무리 답이 안 오는 상황
            else { SystemClock.sleep(1000); JSONArray().put(JSONObject().put("type", "function_call").put("name", "zz_no_such_tool").put("call_id", "c" + (n++)).put("arguments", "{}")) }
        }
        val steps = java.util.concurrent.CopyOnWriteArrayList<String>()
        val t0 = SystemClock.elapsedRealtime()
        val reply = Agent(ctx, Store(ctx)).run(listOf(Msg("user", "시험: 같은 일을 되풀이해 봐"))) { steps.add(it) }
        val took = SystemClock.elapsedRealtime() - t0
        android.util.Log.i("KB", "stuck test took=$took say=${reply.say} steps=$steps calls=$n")
        assertTrue("같은 호출을 여러 번 했어야 함: $n", n >= 3)
        assertTrue("두 번째 똑같은 결과에 방법을 바꾸라는 알림이 없음", seen.any { it.contains("이 방법은 통하지 않는다") })
        assertTrue("세 번째부터 그만하라는 알림이 없음", seen.any { it.contains("더 되풀이하지 말 것") })
        assertTrue("시간 끝 안내가 단계로 안 나옴: $steps", steps.contains(ctx.getString(R.string.agent_time_up)))
        assertTrue("마무리 요청이 안 감", wrapAsked > 0)
        assertTrue("마무리를 오래 기다림: ${SystemClock.elapsedRealtime() - wrapAsked}ms", took < 20000)
        assertTrue("끝맺는 말이 비었음", reply.say.isNotBlank())
        assertTrue("시간 끝에 '이어서 해 줘' 단추가 없음: ${reply.actions}", reply.actions.toString().contains("이어서 해 줘"))
    }

    /** 일이 나아가고 있으면(매번 다른 호출) 시간이 다 돼도 알아서 두 번 더 주고, 그래도 안 끝나면 이어서 할지 묻는다 */
    @Test fun progressingWorkGetsMoreTimeThenAsks() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        var n = 0
        TestFlags.timeDiv = 30   // 210초 → 7초
        TestFlags.fakeAi = { _, withTools ->
            if (!withTools) JSONArray().put(JSONObject().put("type", "message").put("content", JSONArray().put(JSONObject().put("type", "output_text").put("text", "여기까지 했어요"))))
            else { SystemClock.sleep(1500); JSONArray().put(JSONObject().put("type", "function_call").put("name", "zz_no_such_tool").put("call_id", "c" + n).put("arguments", "{\"i\":${n++}}")) }
        }
        val steps = java.util.concurrent.CopyOnWriteArrayList<String>()
        val t0 = SystemClock.elapsedRealtime()
        val reply = Agent(ctx, Store(ctx)).run(listOf(Msg("user", "시험: 오래 걸리는 일"))) { steps.add(it) }
        val took = SystemClock.elapsedRealtime() - t0
        android.util.Log.i("KB", "extend test took=$took say=${reply.say} calls=$n")
        assertEquals("시간을 두 번 늘렸어야 함: $steps", 2, steps.count { it == ctx.getString(R.string.agent_time_more) })
        assertTrue("늘린 만큼 더 일하지 않음: ${took}ms", took in 20000..40000)
        assertTrue("끝내 시간 끝 안내가 없음", steps.contains(ctx.getString(R.string.agent_time_up)))
        assertTrue("'이어서 해 줘' 단추가 없음", reply.actions.toString().contains("이어서 해 줘"))
    }
}

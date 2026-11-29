package com.kekestudio.kimchi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/** ChatGPT 로그인 결과 기다리기: 브라우저가 미리 연 빈 연결·다른 요청이 먼저 와도 진짜 결과를 받는다(2026-11-26 "로그인 시간 초과") */
class OAuthCallbackTest {
    private val lo = InetAddress.getByName("127.0.0.1")

    @Test fun realCallbackArrivesAfterIdleAndOtherRequests() {
        ServerSocket(0, 16, lo).use { server ->
            val port = server.localPort
            val idle = Socket(lo, port)                                   // 아무것도 보내지 않는 빈 연결(preconnect)
            Thread {
                Thread.sleep(300)
                Socket(lo, port).use { it.getOutputStream().write("GET /favicon.ico HTTP/1.1\r\n\r\n".toByteArray()); it.getOutputStream().flush(); runCatching { it.getInputStream().read() } }
                Thread.sleep(300)
                Socket(lo, port).use { it.getOutputStream().write("GET /auth/callback?code=abc&state=xyz&client_id=c1 HTTP/1.1\r\n\r\n".toByteArray()); it.getOutputStream().flush(); runCatching { it.getInputStream().read() } }
            }.start()
            val t0 = System.currentTimeMillis()
            val cb = OAuthManager.awaitCallback(server, 30)
            idle.close()
            assertEquals("abc", cb?.code); assertEquals("xyz", cb?.state); assertEquals("c1", cb?.clientId)
            assert(System.currentTimeMillis() - t0 < 12_000) { "빈 연결 때문에 너무 오래 걸림" }
        }
    }

    @Test fun timesOutWhenNothingComes() {
        ServerSocket(0, 16, lo).use { server -> assertNull(OAuthManager.awaitCallback(server, 2)) }
    }

    @Test fun retriesWhenNetworkIsBlockedThenSucceeds() {
        var n = 0
        val out = OAuthManager.retryNet(longArrayOf(1, 1, 1)) {
            n++; if (n < 3) throw java.net.UnknownHostException("auth.openai.com") else "ok"
        }
        org.junit.Assert.assertEquals("ok", out); org.junit.Assert.assertEquals(3, n)
    }

    @Test fun givesUpAfterAllWaitsAndDoesNotRetryServerAnswers() {
        var n = 0
        val r = runCatching { OAuthManager.retryNet(longArrayOf(1, 1)) { n++; throw java.net.UnknownHostException("x") } }
        org.junit.Assert.assertTrue(r.exceptionOrNull() is java.io.IOException); org.junit.Assert.assertEquals(3, n)
        var m = 0
        org.junit.Assert.assertEquals("거절", OAuthManager.retryNet(longArrayOf(1, 1)) { m++; "거절" }); org.junit.Assert.assertEquals(1, m)
    }

    @Test fun stopsWaitingAtOnceWhenANewLoginClosesTheOldOne() {
        val server = java.net.ServerSocket(0, 16, java.net.InetAddress.getByName("127.0.0.1"))
        val t0 = System.currentTimeMillis()
        Thread { Thread.sleep(300); server.close() }.start()
        org.junit.Assert.assertNull(OAuthManager.awaitCallback(server, 60))
        org.junit.Assert.assertTrue("닫힌 뒤에도 기다림", System.currentTimeMillis() - t0 < 5000)
    }
}

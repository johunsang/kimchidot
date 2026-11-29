package com.kekestudio.kimchi

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 밖에서 들어오는 입구(공유·실행 신호) 막기(2026-11-27 보안 점검) */
class EntryGuardTest {
    @Test fun shareTakesOnlyOtherAppsContent() {
        val pkg = "com.kekestudio.kimchi.one"
        assertTrue(Share.sharable("content", "media", pkg))
        assertTrue(Share.sharable("content", "com.sec.android.gallery3d.provider", pkg))
        assertTrue(Share.sharable("CONTENT", "0@media", pkg))
        // 파일 경로로 김치닷 내부 파일을 넘기는 것
        assertFalse(Share.sharable("file", null, pkg))
        assertFalse(Share.sharable("file", "", pkg))
        assertFalse(Share.sharable(null, "media", pkg))
        // 김치닷 자신의 저장소(직접 설치판·스토어판 모두)
        assertFalse(Share.sharable("content", "com.kekestudio.kimchi.one.files", pkg))
        assertFalse(Share.sharable("content", "com.kekestudio.kimchi.files", pkg))
        assertFalse(Share.sharable("content", "com.kekestudio.kimchi", "com.kekestudio.kimchi"))
        assertFalse(Share.sharable("content", "10@com.kekestudio.kimchi.files", pkg))
        assertFalse(Share.sharable("content", "", pkg))
    }

    @Test fun launchMarkMustMatchExactly() {
        val want = "0f8fad5b-d9cb-469f-a165-70867728950e"
        assertTrue(Trusted.same(want, want))
        assertFalse(Trusted.same(null, want))
        assertFalse(Trusted.same("", want))
        assertFalse(Trusted.same(want.dropLast(1), want))
        assertFalse(Trusted.same(want.replace('0', '1'), want))
    }
}

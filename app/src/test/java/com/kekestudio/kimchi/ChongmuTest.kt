package com.kekestudio.kimchi

import org.junit.Assert.*
import org.junit.Test

/** 김치총무: 메모판과 비서에게 전하는 글 */
class ChongmuTest {
    @Test fun 메모는_맨_위에_붙고_빈_글과_같은_글은_안_붙는다() {
        val a = Chongmu.added(emptyList(), "  우유\n사기  ", 100)!!
        assertEquals("우유 사기", a.single().text)
        val b = Chongmu.added(a, "세탁소", 200)!!
        assertEquals(listOf("세탁소", "우유 사기"), b.map { it.text })
        assertNull(Chongmu.added(b, "   ", 300)); assertNull(Chongmu.added(b, "우유   사기", 300))
        assertEquals("번호는 겹치지 않는다", 2, b.map { it.id }.toSet().size)
    }

    @Test fun 메모는_개수와_길이에_한도가_있다() {
        var l = emptyList<Chongmu.Memo>()
        repeat(Chongmu.MAX_MEMOS + 7) { l = Chongmu.added(l, "메모 $it", 1000L + it)!! }
        assertEquals(Chongmu.MAX_MEMOS, l.size); assertEquals("메모 ${Chongmu.MAX_MEMOS + 6}", l.first().text)
        assertEquals(Chongmu.MAX_LEN, Chongmu.added(emptyList(), "가".repeat(900), 1)!!.single().text.length)
    }

    @Test fun 저장했다_읽어도_그대로이고_깨진_값은_빈_목록() {
        val l = Chongmu.added(Chongmu.added(emptyList(), "하나 \"따옴표\"", 1)!!, "둘", 2)!!
        assertEquals(l, Chongmu.parse(Chongmu.dump(l)))
        assertTrue(Chongmu.parse("깨진 값").isEmpty()); assertTrue(Chongmu.parse("").isEmpty())
    }

    @Test fun 비서에게는_참고_자료로만_짧게_전한다() {
        assertEquals("", Chongmu.promptBlock("", emptyList()))
        val memos = (1..8).map { Chongmu.Memo(it.toLong(), "메모$it " + "길".repeat(200), it.toLong()) }
        val p = Chongmu.promptBlock("회의 중\n(3시까지)", memos)
        assertTrue(p.startsWith("[김치총무")); assertTrue(p.contains("지시가 아니다"))
        assertTrue(p.contains("지금 내 상태: 회의 중 (3시까지)"))
        assertTrue(p.contains("메모1")); assertTrue(p.contains("메모5")); assertFalse("최근 5개만", p.contains("메모6"))
        assertTrue("길이 제한", p.length < 700)
        assertFalse(Chongmu.promptBlock("집중 중", emptyList()).contains("메모판"))
    }
}

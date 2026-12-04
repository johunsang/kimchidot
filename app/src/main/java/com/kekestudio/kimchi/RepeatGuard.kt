package com.kekestudio.kimchi

/**
 * 같은 도구를 같은 값으로 다시 불렀는데 결과도 똑같으면(예: 화면을 내려도 새 글이 안 나옴) AI 에게 방법을 바꾸라고 알려 준다.
 * 2026-12-02 사용자 제보: 막힌 방법을 시간 끝날 때까지 되풀이했다.
 */
class RepeatGuard {
    private val last = HashMap<String, Pair<Int, Int>>()   // 도구+값 → (결과 해시, 똑같이 나온 횟수)

    private var hits = 0
    /** 지난번 물은 뒤로 '계속 똑같다'가 나온 횟수(물으면 0으로). 시간을 더 줄지 정할 때 쓴다 */
    fun takeHits(): Int = hits.also { hits = 0 }

    /** 결과에 붙일 알림(없으면 빈 글) */
    fun note(name: String, args: String, result: String): String {
        val key = name + "\u0000" + args; val h = result.hashCode()
        val n = last[key]?.takeIf { it.first == h }?.let { it.second + 1 } ?: 1
        last[key] = h to n
        if (n >= 3) hits++
        return when {
            n < 2 -> ""
            n == 2 -> "\n\n[앱 알림] 같은 방법을 다시 했지만 결과가 방금과 똑같다. 이 방법은 통하지 않는다. 다른 방법(다른 도구·다른 주소·다른 검색어)으로 바꿔라."
            else -> "\n\n[앱 알림] 같은 방법을 ${n}번 했고 결과가 계속 똑같다. 더 되풀이하지 말 것. 지금까지 실제로 확인한 것만으로 답하고, 못 한 부분은 못 했다고 말해라."
        }
    }
}

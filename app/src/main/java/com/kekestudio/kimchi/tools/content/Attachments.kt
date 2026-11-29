package com.kekestudio.kimchi.tools.content

import com.kekestudio.kimchi.Browser

/**
 * 첨부 사진(📎). 파일 칸에 넣는 일은 폰 기능 쪽이 Browser 의 WebChromeClient(onShowFileChooser)에서 한다.
 * 여기서는 그 목록이 있는지·몇 장인지만 본다. 속성 이름이 아직 없거나 달라도 빌드가 깨지지 않게 리플렉션으로 찾는다.
 */
object Attachments {
    private val NAMES = listOf("pendingFiles", "attachedFiles", "pendingUris")

    fun count(): Int? {
        for (n in NAMES) {
            val v = runCatching {
                val getter = "get" + n.replaceFirstChar { it.uppercase() }
                Browser::class.java.methods.firstOrNull { it.name == getter && it.parameterCount == 0 }?.invoke(Browser)
                    ?: Browser::class.java.getDeclaredField(n).apply { isAccessible = true }.get(Browser)
            }.getOrNull() ?: continue
            return when (v) {
                is Collection<*> -> v.size
                is Array<*> -> v.size
                else -> 1
            }
        }
        return null   // 첨부 기능이 아직 없음
    }

    /** 도구 결과에 붙일 한 줄 */
    fun status(): String = when (val n = count()) {
        null -> "이 김치에는 아직 첨부 사진을 웹페이지에 넣는 기능이 없음. 사용자에게 화면(🌐)의 사진 버튼을 직접 눌러 사진을 골라 달라고 할 것"
        0 -> "첨부한 사진이 없음. 사진을 넣으려면 사용자에게 📎 로 사진을 먼저 붙여 달라고 할 것"
        else -> "첨부 사진 ${n}장 준비됨"
    }
}

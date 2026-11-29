package com.kekestudio.kimchi

/** 실기 시험(계측 시험)만 켜는 값. 앱 안에서는 아무도 바꾸지 않고, 인텐트·설정으로도 못 바꾼다(같은 프로세스에서 도는 시험 코드만 쓴다). */
object TestFlags {
    /** 전화·문자 예약·알람을 실제로 하지 않고 성공한 것으로 친다 */
    @Volatile var dry = false
    /** AI 가 연결돼 있지 않은 폰처럼 군다(예약 모드의 AI 없는 읽기 시험) */
    @Volatile var noAi = false
    /** 쓴 도구 이름을 시험이 받아 간다 */
    @Volatile var onTool: ((String) -> Unit)? = null
}

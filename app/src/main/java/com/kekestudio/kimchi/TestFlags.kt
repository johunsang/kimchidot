package com.kekestudio.kimchi

/** 실기 시험(계측 시험)만 켜는 값. 앱 안에서는 아무도 바꾸지 않고, 인텐트·설정으로도 못 바꾼다(같은 프로세스에서 도는 시험 코드만 쓴다). */
object TestFlags {
    /** 전화·문자 예약·알람을 실제로 하지 않고 성공한 것으로 친다 */
    @Volatile var dry = false
    /** AI 가 연결돼 있지 않은 폰처럼 군다(예약 모드의 AI 없는 읽기 시험) */
    @Volatile var noAi = false
    /** 쓴 도구 이름을 시험이 받아 간다 */
    @Volatile var onTool: ((String) -> Unit)? = null
    /** AI 대신 답하는 가짜(시간 초과·반복 시험). 인자: 보낸 대화, 도구를 줬는지 */
    @Volatile var fakeAi: ((org.json.JSONArray, Boolean) -> org.json.JSONArray)? = null
    /** 작업 시간 제한을 이 값으로 나눈다(시험에서 210초를 몇 초로 줄인다) */
    @Volatile var timeDiv = 1
}

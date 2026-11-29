package com.kekestudio.kimchi

/** 서비스 지도: 서비스별 안내(services/)를 모아 김치 지시문에 넣는다 */
object SiteMap {
    val TEXT: String get() = com.kekestudio.kimchi.services.ServiceRegistry.text()
}

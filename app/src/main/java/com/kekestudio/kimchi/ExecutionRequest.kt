package com.kekestudio.kimchi

/** Search results and informational cards are intermediate evidence for an action request. */
internal object ExecutionRequest {
    private val action = Regex("""(?:사|담아|보내|걸어|만들어|취소해|변경해|저장해|등록해|예약해|구매해|결제해|주문해|추가해|작성해|신청해|잡아|넣어|옮겨|올려|설정해|고쳐|수정해)\s*(?:줘|주세요|봐)|(?:해\s*줘|해주세요)$""")
    private val actionNoun = Regex("""(?:예약|결제|발송|등록|추가|작성|저장|주문|취소|변경|설정|공유|수정|전송|구매)\s*$""")
    private val generalEnding = Regex("""(?:해\s*줘|해주세요)$""")
    private val readOnly = setOf("browser_open","browser_read","browser_back","browser_scroll","browser_products","web_read",
        "compare_sellers","where_am_i","map_places","data_lookup","shop_profile","delivery_orders","phone_more",
        "taste_get","medical_find","site_status","notion_read","kskill","more_tools")
    fun matches(text: String): Boolean {
        val request = text.trim().trimEnd('!', '.', '?')
        val verb = action.find(request) ?: return false
        return !generalEnding.matches(verb.value) || actionNoun.containsMatchIn(request.substring(0, verb.range.first))
    }
    fun isLookup(name: String) = name in readOnly || name.startsWith("search_") || name.endsWith("_search") ||
        name.endsWith("_read") || name.endsWith("_list") || (name.startsWith("show_") && name != "show_draft")
}

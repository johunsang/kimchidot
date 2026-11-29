package com.kekestudio.kimchi.cards

import android.view.View
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject

/** 카드 한 종류 = 클래스 하나 */
interface CardRenderer {
    val type: String
    fun render(a: JSONObject): View
}

/** 카드가 화면에 부탁하는 것들(저장·다시 그리기·대화 보내기·주소 열기 등) */
interface CardHost {
    val act: AppCompatActivity
    fun save()
    fun refresh()
    fun send(text: String)
    fun readWorkspace(service: com.kekestudio.kimchi.GoogleWorkspace, query: String, days: Int)
    fun openUrl(u: String)
    fun prepareProductOrder(offer: JSONObject, onAccepted: () -> Unit = {})
    fun openInBrowser(url: String)
    fun watchDialog(p: JSONObject)
    fun img(res: Int): ImageView
}

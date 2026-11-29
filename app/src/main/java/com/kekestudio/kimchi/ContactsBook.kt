package com.kekestudio.kimchi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** 연락처 읽기만 한다 */
object ContactsBook {
    fun list(ctx: Context, q: String, limit: Int): String {
        if (ctx.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return "연락처 권한이 없음"
        val P = android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val sel = if (q.isBlank()) null else android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?"
        val out = JSONArray(); val seen = HashSet<String>()
        ctx.contentResolver.query(P, arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
            sel, if (q.isBlank()) null else arrayOf("%$q%"), android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC")?.use { c ->
            while (c.moveToNext() && out.length() < limit) {
                val num = (c.getString(1) ?: "").filter { it.isDigit() }
                if (num.length < 9 || !seen.add(num)) continue
                out.put(JSONObject().put("name", c.getString(0) ?: "").put("number", num))
            }
        }
        return out.toString()
    }

    fun find(ctx: Context, name: String): String {
        if (ctx.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            return "연락처 권한이 없음. 사용자에게 허용해 달라고 말할 것"
        val out = StringBuilder()
        ctx.contentResolver.query(android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
            android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?", arrayOf("%$name%"), null)?.use { c ->
            var n = 0
            while (c.moveToNext() && n < 15) { out.append("${c.getString(0)}: ${c.getString(1)}\n"); n++ }
        }
        return out.toString().ifEmpty { "(연락처에 '$name' 없음)" }
    }

}

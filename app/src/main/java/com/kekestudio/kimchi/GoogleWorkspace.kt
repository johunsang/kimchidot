package com.kekestudio.kimchi

import android.content.Context
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Request
import org.json.JSONObject
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

enum class GoogleWorkspace(val label: String, val scope: String) {
    CALENDAR("Google Calendar", "https://www.googleapis.com/auth/calendar.events.readonly"),
    GMAIL("Gmail", "https://www.googleapis.com/auth/gmail.readonly"),
    DRIVE("Google Drive", "https://www.googleapis.com/auth/drive.metadata.readonly"),
    DOCS("Google Docs", "https://www.googleapis.com/auth/drive.file"),
    TASKS("Google Tasks", "https://www.googleapis.com/auth/tasks.readonly");

    private val scopes get() = if (this == DOCS) listOf(scope, DRIVE.scope) else listOf(scope)
    fun hasScopes(granted: List<String>) = granted.containsAll(scopes)

    fun request(): AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(scopes.map(::Scope)).build()

    fun linked(ctx: Context) = ctx.getSharedPreferences("workspace_connections", Context.MODE_PRIVATE)
        .getBoolean(name, false)

    fun setLinked(ctx: Context, value: Boolean) {
        ctx.getSharedPreferences("workspace_connections", Context.MODE_PRIVATE).edit().putBoolean(name, value).apply()
    }

    /** Obtain a fresh grant from Play services. Interactive consent only starts from the connect button. */
    fun read(ctx: Context, query: String = "", days: Int = 7, grantedToken: String? = null): String {
        if (!linked(ctx)) return ctx.getString(R.string.workspace_connect_first, label)
        val rows = authorized(ctx, grantedToken) { token ->
            fetchRows(query, days) { path, params -> get(ctx, token, path, params) }
        } ?: return ctx.getString(R.string.workspace_connect_first, label)
        return rows.joinToString("\n").ifBlank { ctx.getString(R.string.workspace_empty) }
    }

    private fun <T : Any> authorized(ctx: Context, grantedToken: String?, work: (String) -> T): T? {
        val client = Identity.getAuthorizationClient(ctx)
        return readWithRefresh(grantedToken, obtain = {
            val auth = Tasks.await(client.authorize(request()), 30, TimeUnit.SECONDS)
            auth.accessToken?.takeIf { it.isNotBlank() && !auth.hasResolution() && hasScopes(auth.grantedScopes) }
        }, discard = { expired ->
            Tasks.await(client.clearToken(ClearTokenRequest.builder().setToken(expired).build()), 15, TimeUnit.SECONDS)
        }, fetch = work).also { if (it == null) setLinked(ctx, false) }
    }

    private fun get(ctx: Context, token: String, path: String, params: Map<String, String>): JSONObject {
        val url = path.toHttpUrl().newBuilder()
        params.forEach { (key, value) -> url.addQueryParameter(key, value) }
        return execute(ctx, token, Request.Builder().url(url.build()))
    }

    private fun execute(ctx: Context, token: String, request: Request.Builder): JSONObject {
        val call = request.header("Authorization", "Bearer $token").build()
        val client = if (call.method == "POST") createHttp else http
        client.newCall(call).execute().use { response ->
            if (response.code == 401) throw ExpiredToken()
            if (!response.isSuccessful) error(ctx.getString(R.string.workspace_api_error, label, response.code))
            return JSONObject(response.body?.string().orEmpty())
        }
    }

    data class DriveFile(val name: String, val modified: String, val link: String,
                         val id: String, val authorized: Boolean, val editable: Boolean)

    enum class FileView(val labelId: Int) {
        RECENT(R.string.workspace_recent), STARRED(R.string.workspace_starred), SHARED(R.string.workspace_shared)
    }

    fun files(ctx: Context, query: String, grantedToken: String?, view: FileView) = authorized(ctx, grantedToken) { token ->
        listFiles(query, view) { path, params -> get(ctx, token, path, params) }
    }

    internal fun listFiles(query: String, view: FileView = FileView.RECENT, get: (String, Map<String, String>) -> JSONObject): List<DriveFile> {
        val terms = mutableListOf("trashed = false")
        when (view) {
            FileView.STARRED -> terms += "starred = true"
            FileView.SHARED -> terms += "sharedWithMe"
            FileView.RECENT -> Unit
        }
        if (this == DOCS) terms += "mimeType = 'application/vnd.google-apps.document'"
        if (query.isNotBlank()) terms += "name contains '${escapeDriveQuery(query)}'"
        val files = get("https://www.googleapis.com/drive/v3/files", mapOf(
            "q" to terms.joinToString(" and "), "orderBy" to "modifiedTime desc", "pageSize" to "15",
            "fields" to "files(id,name,modifiedTime,webViewLink,isAppAuthorized,capabilities/canEdit)")).getJSONArray("files")
        return (0 until files.length()).map { i ->
            val f = files.getJSONObject(i)
            DriveFile(f.optString("name"), f.optString("modifiedTime"), f.optString("webViewLink"),
                f.optString("id"), f.optBoolean("isAppAuthorized"), f.optJSONObject("capabilities")?.optBoolean("canEdit") == true)
        }
    }

    fun createDocument(ctx: Context, title: String): String? {
        require(this == DOCS && title.isNotBlank())
        return authorized(ctx, null) { token ->
            val body = JSONObject().put("title", title).toString().toRequestBody("application/json".toMediaType())
            val response = execute(ctx, token, Request.Builder().url("https://docs.googleapis.com/v1/documents").post(body))
            val id = response.getString("documentId")
            "https://docs.google.com/document/d/${android.net.Uri.encode(id)}/edit"
        }
    }

    fun appendParagraph(ctx: Context, file: DriveFile, text: String): Boolean {
        require(this == DOCS && file.authorized && file.editable && file.id.isNotBlank() && text.isNotBlank())
        val url = "https://docs.googleapis.com/v1/documents/".toHttpUrl().newBuilder()
            .addPathSegment(file.id + ":batchUpdate").build()
        val insertion = JSONObject().put("endOfSegmentLocation", JSONObject()).put("text", text + "\n")
        val body = JSONObject().put("requests", org.json.JSONArray().put(JSONObject().put("insertText", insertion)))
        return authorized(ctx, null) { token ->
            val result = execute(ctx, token, Request.Builder().url(url)
                .post(body.toString().toRequestBody("application/json".toMediaType())))
            result.optJSONArray("replies")?.length() == 1
        } == true
    }

    internal class ExpiredToken : Exception()

    internal fun <T : Any> readWithRefresh(grantedToken: String?, obtain: () -> String?, discard: (String) -> Unit,
                                 fetch: (String) -> T): T? {
        val first = grantedToken ?: obtain() ?: return null
        try {
            return fetch(first)
        } catch (_: ExpiredToken) {
            discard(first)
        }
        val fresh = obtain() ?: return null
        return try {
            fetch(fresh)
        } catch (_: ExpiredToken) {
            discard(fresh)
            null
        }
    }

    internal fun fetchRows(query: String, days: Int, get: (String, Map<String, String>) -> JSONObject): List<String> =
        when (this) {
            CALENDAR -> {
                val now = Instant.now()
                val params = mutableMapOf("timeMin" to now.toString(),
                    "timeMax" to now.plus(days.coerceIn(1, 90).toLong(), ChronoUnit.DAYS).toString(),
                    "singleEvents" to "true", "orderBy" to "startTime", "maxResults" to "15")
                if (query.isNotBlank()) params["q"] = query
                val events = get("https://www.googleapis.com/calendar/v3/calendars/primary/events", params).getJSONArray("items")
                (0 until events.length()).map { i ->
                    val event = events.getJSONObject(i)
                    val start = event.optJSONObject("start")
                    val time = start?.optString("dateTime")?.ifBlank { start.optString("date") }.orEmpty()
                    "$time  ${event.optString("summary")}"
                }
            }
            DRIVE, DOCS -> listFiles(query, get = get).map { file ->
                listOf(file.name, file.modified, file.link).filter(String::isNotBlank).joinToString(" · ")
            }
            TASKS -> {
                val tasks = get("https://tasks.googleapis.com/tasks/v1/lists/@default/tasks", mapOf(
                    "showCompleted" to "false", "maxResults" to "100", "fields" to "items(title,due)")).optJSONArray("items")
                (0 until (tasks?.length() ?: 0)).map { tasks!!.getJSONObject(it) }
                    .filter { it.optString("title").contains(query, ignoreCase = true) }.take(15)
                    .map { listOf(it.optString("title"), it.optString("due").take(10)).filter(String::isNotBlank).joinToString(" · ") }
            }
            GMAIL -> {
                val api = "https://gmail.googleapis.com/gmail/v1/users/me/messages"
                val params = mutableMapOf("maxResults" to "5")
                if (query.isNotBlank()) params["q"] = query else params["labelIds"] = "INBOX"
                val ids = get(api, params).optJSONArray("messages")
                (0 until (ids?.length() ?: 0)).map { i ->
                    val id = ids!!.getJSONObject(i).getString("id")
                    val mail = get("$api/$id", mapOf("format" to "metadata", "fields" to "payload/headers"))
                    val headers = mail.optJSONObject("payload")?.optJSONArray("headers")
                    val selected = (0 until (headers?.length() ?: 0)).map { headers!!.getJSONObject(it) }
                        .associate { it.optString("name").lowercase() to it.optString("value") }
                    listOfNotNull(selected["date"], selected["from"], selected["subject"]).joinToString(" · ")
                }
            }
        }

    companion object {
        private val http = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
        private val createHttp = http.newBuilder().retryOnConnectionFailure(false).build()
        internal fun escapeDriveQuery(query: String) = query.replace("\\", "\\\\").replace("'", "\\'")
        fun named(text: String) = when (text.trim().lowercase().replace(" ", "")) {
            "지메일", "gmail" -> GMAIL
            "구글드라이브", "googledrive", "google_drive", "drive" -> DRIVE
            "구글독스", "구글닥스", "구글문서", "googledocs", "google_docs", "docs" -> DOCS
            "구글태스크", "구글할일", "googletasks", "google_tasks" -> TASKS
            "구글캘린더", "구글칼렌더", "googlecalendar", "google_calendar" -> CALENDAR
            else -> null
        }
    }
}

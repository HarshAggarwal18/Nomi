package io.github.harshaggarwal18.nomi.core

import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/** One HTTP request. The app sends it over HTTPS; tests answer it themselves. */
class HttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
) {
    val bodyText: String get() = body?.toString(Charsets.UTF_8).orEmpty()
}

class HttpResponse(val code: Int, val body: String)

fun interface Http {
    /** Throws [IOException] when there is no answer at all (no internet, timeout). */
    fun send(request: HttpRequest): HttpResponse
}

/** The backup file Nomi keeps in Drive. */
class DriveFile(val id: String, val modifiedTime: String?)

/**
 * Nomi's backup in the person's Google Drive, in the hidden app data folder: only Nomi can see
 * it, it does not clutter their files, and it reaches every phone where they link the same
 * account. Plain Drive API v3 calls; getting the access token is the app's job.
 */
class DriveAppData(private val http: Http, private val api: String = "https://www.googleapis.com") {

    /** The token was refused: it expired or access was taken back. Get a fresh one and try again. */
    class Unauthorized : IOException("Google refused the sign-in token")

    /** Google answered with an error. [reason] is Drive's own reason, such as "accessNotConfigured". */
    class DriveError(val code: Int, val reason: String?, message: String) : IOException(message)

    /** The newest Nomi backup in this account's app data folder, or null if there is none yet. */
    fun find(token: String): DriveFile? {
        val q = URLEncoder.encode("name = '$FILE_NAME' and trashed = false", "UTF-8")
        val fields = URLEncoder.encode("files(id,modifiedTime)", "UTF-8")
        val url = "$api/drive/v3/files?spaces=appDataFolder&q=$q&fields=$fields&orderBy=modifiedTime%20desc&pageSize=1"
        val res = call(HttpRequest("GET", url, auth(token)))
        val files = JSONObject(res.body).optJSONArray("files") ?: return null
        val first = files.optJSONObject(0) ?: return null
        return DriveFile(first.getString("id"), first.optString("modifiedTime").takeIf { it.isNotEmpty() })
    }

    fun download(token: String, file: DriveFile): String =
        call(HttpRequest("GET", "$api/drive/v3/files/${file.id}?alt=media", auth(token))).body

    /** Replaces the backup's contents, or creates the file the first time. */
    fun upload(token: String, json: String): DriveFile {
        val existing = find(token)
        val res = if (existing != null) {
            // Java's HTTP client has no PATCH, so it asks Google to treat this POST as one.
            call(
                HttpRequest(
                    "POST",
                    "$api/upload/drive/v3/files/${existing.id}?uploadType=media&fields=id,modifiedTime",
                    auth(token) + mapOf("X-HTTP-Method-Override" to "PATCH", "Content-Type" to "application/json; charset=UTF-8"),
                    json.toByteArray(),
                )
            )
        } else {
            val metadata = JSONObject().put("name", FILE_NAME).put("parents", org.json.JSONArray().put("appDataFolder")).toString()
            val body = buildString {
                append("--").append(BOUNDARY).append("\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(metadata).append("\r\n")
                append("--").append(BOUNDARY).append("\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(json).append("\r\n")
                append("--").append(BOUNDARY).append("--")
            }
            call(
                HttpRequest(
                    "POST",
                    "$api/upload/drive/v3/files?uploadType=multipart&fields=id,modifiedTime",
                    auth(token) + mapOf("Content-Type" to "multipart/related; boundary=$BOUNDARY"),
                    body.toByteArray(),
                )
            )
        }
        val o = JSONObject(res.body)
        return DriveFile(o.getString("id"), o.optString("modifiedTime").takeIf { it.isNotEmpty() })
    }

    /** The account's email address, to show which account is linked. Needs the "email" scope. */
    fun email(token: String): String? =
        JSONObject(call(HttpRequest("GET", "$api/oauth2/v3/userinfo", auth(token))).body).optString("email").takeIf { it.isNotEmpty() }

    private fun auth(token: String) = mapOf("Authorization" to "Bearer $token")

    private fun call(request: HttpRequest): HttpResponse {
        val res = http.send(request)
        if (res.code == 401) throw Unauthorized()
        if (res.code !in 200..299) {
            val error = runCatching { JSONObject(res.body).optJSONObject("error") }.getOrNull()
            val reason = error?.optJSONArray("errors")?.optJSONObject(0)?.optString("reason")?.takeIf { it.isNotEmpty() }
                ?: error?.optJSONArray("details")?.optJSONObject(0)?.optString("reason")?.takeIf { it.isNotEmpty() }
            throw DriveError(res.code, reason, error?.optString("message")?.takeIf { it.isNotEmpty() } ?: "Google Drive answered ${res.code}")
        }
        return res
    }

    companion object {
        const val FILE_NAME = "Nomi backup.json"
        const val SCOPE_APP_DATA = "https://www.googleapis.com/auth/drive.appdata"
        const val SCOPE_EMAIL = "email"
        private const val BOUNDARY = "nomi-backup-boundary"
    }
}

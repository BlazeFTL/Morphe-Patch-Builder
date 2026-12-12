package app.ftl.mppbuilder

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.Base64
import javax.net.ssl.SSLException

data class CbUser(val login: String, val email: String)

data class CbRepo(
    val name: String,
    val fullName: String,
    val cloneUrl: String,
    val isPrivate: Boolean,
    val description: String,
    val defaultBranch: String,
    val updated: String,
    val empty: Boolean
)

data class CbRelease(
    val id: Long,
    val tag: String,
    val draft: Boolean,
    val htmlUrl: String,
    val assetNames: List<String>
)

data class CbFile(val sha: String, val text: String)

class FileEdit(val path: String, val text: String, val sha: String?)

private class HttpFail(val code: Int, val detail: String) : Exception("HTTP $code")

private class Resp(val code: Int, val body: String)

object Codeberg {
    private const val API = "https://$CB_HOST/api/v1"

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun encPath(p: String): String = p.split('/').joinToString("/") { enc(it) }

    private fun send(
        method: String,
        url: String,
        token: String,
        body: ByteArray? = null,
        contentType: String? = null
    ): Resp {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15000
            c.readTimeout = 60000
            c.setRequestProperty("Authorization", "token $token")
            c.setRequestProperty("Accept", "application/json")
            if (body != null) {
                c.doOutput = true
                c.setFixedLengthStreamingMode(body.size)
                if (contentType != null) c.setRequestProperty("Content-Type", contentType)
                c.outputStream.use { it.write(body) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            return Resp(code, text)
        } finally {
            c.disconnect()
        }
    }

    private fun ok(r: Resp): Resp {
        if (r.code !in 200..299) {
            val detail = runCatching { JSONObject(r.body).optString("message") }.getOrDefault("")
            throw HttpFail(r.code, detail)
        }
        return r
    }

    private fun explain(e: Throwable): String = when {
        e is HttpFail && e.code == 401 -> "Token rejected (HTTP 401). Create a new token on Codeberg."
        e is HttpFail && e.code == 403 -> "Token lacks permission (HTTP 403). Enable repository read and write, and user read."
        e is HttpFail && e.code == 404 -> "Not found (HTTP 404). Check that the repository exists and the token can access it."
        e is HttpFail && e.code == 409 -> "Already exists (HTTP 409). ${e.detail}".trim()
        e is HttpFail -> "Codeberg returned HTTP ${e.code}. ${e.detail}".trim()
        e is UnknownHostException || e is ConnectException || e is SocketTimeoutException ->
            "Cannot reach $CB_HOST. Check network, VPN or DPI bypass."
        e is SSLException -> "TLS error talking to $CB_HOST. Check date, network or DPI bypass."
        else -> e.message ?: "Request failed."
    }

    private suspend fun <T> call(block: () -> T): Result<T> = withContext(Dispatchers.IO) {
        try {
            Result.success(block())
        } catch (e: Exception) {
            Result.failure(Exception(explain(e)))
        }
    }

    suspend fun user(token: String): Result<CbUser> = call {
        val o = JSONObject(ok(send("GET", "$API/user", token)).body)
        val login = o.optString("login")
        if (login.isEmpty()) throw Exception("Unexpected response from $CB_HOST.")
        CbUser(login, o.optString("email").ifEmpty { "$login@noreply.$CB_HOST" })
    }

    suspend fun repos(token: String): Result<List<CbRepo>> = call {
        val out = ArrayList<CbRepo>()
        var page = 1
        while (page <= 20) {
            val arr = JSONArray(ok(send("GET", "$API/user/repos?limit=50&page=$page", token)).body)
            if (arr.length() == 0) break
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    CbRepo(
                        name = o.optString("name"),
                        fullName = o.optString("full_name"),
                        cloneUrl = o.optString("clone_url"),
                        isPrivate = o.optBoolean("private"),
                        description = o.optString("description"),
                        defaultBranch = o.optString("default_branch"),
                        updated = o.optString("updated_at"),
                        empty = o.optBoolean("empty")
                    )
                )
            }
            page++
        }
        out.filter { it.cloneUrl.isNotEmpty() }.sortedByDescending { it.updated }
    }

    private fun release(o: JSONObject): CbRelease {
        val a = o.optJSONArray("assets")
        val names = if (a == null) emptyList() else List(a.length()) { a.getJSONObject(it).optString("name") }
        return CbRelease(o.optLong("id"), o.optString("tag_name"), o.optBoolean("draft"), o.optString("html_url"), names)
    }

    suspend fun releases(token: String, owner: String, repo: String): Result<List<CbRelease>> = call {
        val arr = JSONArray(ok(send("GET", "$API/repos/${enc(owner)}/${enc(repo)}/releases?limit=10", token)).body)
        List(arr.length()) { release(arr.getJSONObject(it)) }
    }

    suspend fun tagExists(token: String, owner: String, repo: String, tag: String): Result<Boolean> = call {
        val r = send("GET", "$API/repos/${enc(owner)}/${enc(repo)}/tags/${enc(tag)}", token)
        when (r.code) {
            200 -> true
            404 -> false
            else -> {
                ok(r)
                false
            }
        }
    }

    suspend fun createRelease(
        token: String,
        owner: String,
        repo: String,
        tag: String,
        target: String,
        name: String,
        body: String,
        prerelease: Boolean
    ): Result<CbRelease> = call {
        val o = JSONObject()
            .put("tag_name", tag)
            .put("target_commitish", target)
            .put("name", name)
            .put("body", body)
            .put("draft", false)
            .put("prerelease", prerelease)
        val r = ok(
            send(
                "POST",
                "$API/repos/${enc(owner)}/${enc(repo)}/releases",
                token,
                o.toString().toByteArray(Charsets.UTF_8),
                "application/json"
            )
        )
        release(JSONObject(r.body))
    }

    suspend fun uploadAsset(
        token: String,
        owner: String,
        repo: String,
        releaseId: Long,
        name: String,
        bytes: ByteArray
    ): Result<String> = call {
        val boundary = "----mppb" + System.currentTimeMillis()
        val safeName = name.replace("\"", "_").replace("\r", "_").replace("\n", "_")
        val head = "--$boundary\r\nContent-Disposition: form-data; name=\"attachment\"; filename=\"$safeName\"\r\n" +
            "Content-Type: application/octet-stream\r\n\r\n"
        val tail = "\r\n--$boundary--\r\n"
        val out = ByteArrayOutputStream(bytes.size + 512)
        out.write(head.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.write(tail.toByteArray(Charsets.UTF_8))
        val r = ok(
            send(
                "POST",
                "$API/repos/${enc(owner)}/${enc(repo)}/releases/$releaseId/assets?name=${enc(name)}",
                token,
                out.toByteArray(),
                "multipart/form-data; boundary=$boundary"
            )
        )
        JSONObject(r.body).optString("browser_download_url")
    }

    suspend fun deleteRelease(token: String, owner: String, repo: String, id: Long): Result<Unit> = call {
        ok(send("DELETE", "$API/repos/${enc(owner)}/${enc(repo)}/releases/$id", token))
        Unit
    }

    suspend fun deleteTag(token: String, owner: String, repo: String, tag: String): Result<Unit> = call {
        ok(send("DELETE", "$API/repos/${enc(owner)}/${enc(repo)}/tags/${enc(tag)}", token))
        Unit
    }

    suspend fun getFile(token: String, owner: String, repo: String, path: String, ref: String): Result<CbFile?> = call {
        val r = send("GET", "$API/repos/${enc(owner)}/${enc(repo)}/contents/${encPath(path)}?ref=${enc(ref)}", token)
        if (r.code == 404) {
            null
        } else {
            val o = JSONObject(ok(r).body)
            CbFile(
                o.optString("sha"),
                String(Base64.getMimeDecoder().decode(o.optString("content")), Charsets.UTF_8)
            )
        }
    }

    suspend fun putFile(
        token: String,
        owner: String,
        repo: String,
        path: String,
        branch: String,
        message: String,
        text: String,
        sha: String?
    ): Result<Unit> = call {
        val o = JSONObject()
            .put("content", Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8)))
            .put("message", message)
            .put("branch", branch)
        if (!sha.isNullOrEmpty()) o.put("sha", sha)
        ok(
            send(
                if (sha.isNullOrEmpty()) "POST" else "PUT",
                "$API/repos/${enc(owner)}/${enc(repo)}/contents/${encPath(path)}",
                token,
                o.toString().toByteArray(Charsets.UTF_8),
                "application/json"
            )
        )
        Unit
    }

    suspend fun tagCommit(token: String, owner: String, repo: String, tag: String): Result<String?> = call {
        val r = send("GET", "$API/repos/${enc(owner)}/${enc(repo)}/tags/${enc(tag)}", token)
        if (r.code == 404) null else JSONObject(ok(r).body).optJSONObject("commit")?.optString("sha")
    }

    suspend fun commits(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        stopSha: String
    ): Result<List<CbCommit>> = call {
        val out = ArrayList<CbCommit>()
        var page = 1
        var done = false
        while (!done && page <= 4) {
            val url = "$API/repos/${enc(owner)}/${enc(repo)}/commits?sha=${enc(branch)}&limit=50&page=$page" +
                "&stat=false&verification=false&files=false"
            val arr = JSONArray(ok(send("GET", url, token)).body)
            if (arr.length() == 0) break
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val sha = o.optString("sha")
                if (stopSha.isNotEmpty() && sha == stopSha) {
                    done = true
                    break
                }
                val msg = o.optJSONObject("commit")?.optString("message").orEmpty()
                out.add(CbCommit(sha, msg, o.optString("html_url")))
            }
            page++
        }
        out
    }

    suspend fun changeFiles(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        message: String,
        edits: List<FileEdit>
    ): Result<Unit> = call {
        val files = JSONArray()
        for (e in edits) {
            val o = JSONObject()
                .put("operation", if (e.sha.isNullOrEmpty()) "create" else "update")
                .put("path", e.path)
                .put("content", Base64.getEncoder().encodeToString(e.text.toByteArray(Charsets.UTF_8)))
            if (!e.sha.isNullOrEmpty()) o.put("sha", e.sha)
            files.put(o)
        }
        val body = JSONObject().put("branch", branch).put("message", message).put("files", files)
        ok(
            send(
                "POST",
                "$API/repos/${enc(owner)}/${enc(repo)}/contents",
                token,
                body.toString().toByteArray(Charsets.UTF_8),
                "application/json"
            )
        )
        Unit
    }
}

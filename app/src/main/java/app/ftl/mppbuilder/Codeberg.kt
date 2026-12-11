package app.ftl.mppbuilder

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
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

private class HttpFail(val code: Int) : Exception("HTTP $code")

object Codeberg {
    private const val API = "https://$CB_HOST/api/v1"

    private fun get(url: String, token: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15000
            c.readTimeout = 25000
            c.setRequestProperty("Authorization", "token $token")
            c.setRequestProperty("Accept", "application/json")
            val code = c.responseCode
            if (code !in 200..299) throw HttpFail(code)
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun explain(e: Throwable): String = when {
        e is HttpFail && e.code == 401 -> "Token rejected (HTTP 401). Create a new token on Codeberg."
        e is HttpFail && e.code == 403 -> "Token lacks permission (HTTP 403). Enable repository read/write and user read."
        e is HttpFail -> "Codeberg returned HTTP ${e.code}."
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
        val o = JSONObject(get("$API/user", token))
        val login = o.optString("login")
        if (login.isEmpty()) throw Exception("Unexpected response from $CB_HOST.")
        CbUser(login, o.optString("email").ifEmpty { "$login@noreply.$CB_HOST" })
    }

    suspend fun repos(token: String): Result<List<CbRepo>> = call {
        val out = ArrayList<CbRepo>()
        var page = 1
        while (page <= 20) {
            val arr = JSONArray(get("$API/user/repos?limit=50&page=$page", token))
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
}

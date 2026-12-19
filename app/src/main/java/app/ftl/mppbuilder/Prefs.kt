package app.ftl.mppbuilder

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

const val LOG_DIR = "/storage/emulated/0/MppBuilder/logs"
const val DEFAULT_OUT = "/storage/emulated/0/Download/MppBuilder"
const val DEFAULT_REPOS = "/storage/emulated/0/MppBuilder/repos"
const val CB_HOST = "codeberg.org"
const val GIT_LOG = "git.log"
const val GIT_STATUS = "git-status.txt"
const val GIT_OUT = "git-out.txt"
const val GIT_PLAN = "git-plan.txt"
const val DEFAULT_ZIP = "/storage/emulated/0/Download/MppBuilder/zips"

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("mppb", Context.MODE_PRIVATE)

    private fun str(key: String, set: String) = sp.edit().putString(key, set).apply()

    var src: String
        get() = sp.getString("src", "") ?: ""
        set(v) = str("src", v)

    var out: String
        get() = sp.getString("out", "") ?: ""
        set(v) = str("out", v)

    var task: String
        get() = sp.getString("task", "") ?: ""
        set(v) = str("task", v)

    var version: String
        get() = sp.getString("version", "") ?: ""
        set(v) = str("version", v)

    var user: String
        get() = sp.getString("user", "") ?: ""
        set(v) = str("user", v)

    var token: String
        get() = sp.getString("token", "") ?: ""
        set(v) = str("token", v)

    var active: String
        get() = sp.getString("active", "") ?: ""
        set(v) = str("active", v)

    var reposDir: String
        get() = sp.getString("reposDir", "") ?: ""
        set(v) = str("reposDir", v)

    var cbUser: String
        get() = sp.getString("cbUser", "") ?: ""
        set(v) = str("cbUser", v)

    var cbEmail: String
        get() = sp.getString("cbEmail", "") ?: ""
        set(v) = str("cbEmail", v)

    var cbToken: String
        get() = sp.getString("cbToken", "") ?: ""
        set(v) = str("cbToken", v)

    var lastMpp: String
        get() = sp.getString("lastMpp", "") ?: ""
        set(v) = str("lastMpp", v)

    var zipOut: String
        get() = sp.getString("zipOut", "") ?: ""
        set(v) = str("zipOut", v)

    var zipPatch: Boolean
        get() = sp.getBoolean("zipPatch", true)
        set(v) = sp.edit().putBoolean("zipPatch", v).apply()

    var zipExt: Boolean
        get() = sp.getBoolean("zipExt", true)
        set(v) = sp.edit().putBoolean("zipExt", v).apply()

    var theme: ThemeSettings
        get() = ThemeSettings.parse(sp.getString("theme", "") ?: "")
        set(v) = str("theme", v.toJson())

    var repos: List<RepoEntry>
        get() = runCatching {
            val a = JSONArray(sp.getString("repos", "[]") ?: "[]")
            List(a.length()) { i ->
                val o = a.getJSONObject(i)
                RepoEntry(
                    name = o.optString("name"),
                    path = o.optString("path"),
                    url = o.optString("url"),
                    task = o.optString("task").ifEmpty { DEFAULT_TASK },
                    version = o.optString("version"),
                    localOnly = o.optBoolean("localOnly"),
                    autoSync = o.optBoolean("autoSync"),
                    autoMinutes = o.optInt("autoMinutes", 15).coerceIn(1, 1440),
                    pins = o.optJSONArray("pins")?.let { arr ->
                        List(arr.length()) { j -> arr.optString(j) }.filter { x -> x.isNotEmpty() }
                    } ?: emptyList()
                )
            }.filter { it.path.isNotEmpty() }
        }.getOrDefault(emptyList())
        set(v) {
            val a = JSONArray()
            v.forEach {
                a.put(
                    JSONObject()
                        .put("name", it.name)
                        .put("path", it.path)
                        .put("url", it.url)
                        .put("task", it.task)
                        .put("version", it.version)
                        .put("localOnly", it.localOnly)
                        .put("autoSync", it.autoSync)
                        .put("autoMinutes", it.autoMinutes)
                        .put("pins", JSONArray(it.pins))
                )
            }
            str("repos", a.toString())
        }
}

package app.ftl.mppbuilder

import android.content.Context

const val LOG_DIR = "/storage/emulated/0/MppBuilder/logs"
const val DEFAULT_OUT = "/storage/emulated/0/Download/MppBuilder"

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("mppb", Context.MODE_PRIVATE)

    var src: String
        get() = sp.getString("src", "") ?: ""
        set(v) = sp.edit().putString("src", v).apply()

    var out: String
        get() = sp.getString("out", "") ?: ""
        set(v) = sp.edit().putString("out", v).apply()

    var task: String
        get() = sp.getString("task", "") ?: ""
        set(v) = sp.edit().putString("task", v).apply()

    var version: String
        get() = sp.getString("version", "") ?: ""
        set(v) = sp.edit().putString("version", v).apply()

    var user: String
        get() = sp.getString("user", "") ?: ""
        set(v) = sp.edit().putString("user", v).apply()

    var token: String
        get() = sp.getString("token", "") ?: ""
        set(v) = sp.edit().putString("token", v).apply()
}

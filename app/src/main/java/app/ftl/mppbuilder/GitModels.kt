package app.ftl.mppbuilder

import java.io.File

const val DEFAULT_TASK = ":patches:buildAndroid"

data class RepoEntry(
    val name: String,
    val path: String,
    val url: String = "",
    val task: String = DEFAULT_TASK,
    val version: String = "",
    val localOnly: Boolean = false,
    val autoSync: Boolean = false,
    val autoMinutes: Int = 15,
    val pins: List<String> = emptyList()
)

data class GitChange(val code: String, val path: String)

data class MirrorPlan(
    val branch: String,
    val isNew: Boolean = false,
    val same: Boolean = false,
    val added: Int = 0,
    val changed: Int = 0,
    val deleted: Int = 0,
    val files: List<GitChange> = emptyList()
)

data class GitInfo(
    val path: String,
    val isRepo: Boolean = true,
    val broken: Boolean = false,
    val branch: String = "",
    val head: String = "",
    val last: String = "",
    val remote: String = "",
    val upstream: String = "",
    val ahead: Int = 0,
    val behind: Int = 0,
    val changeTotal: Int = 0,
    val changes: List<GitChange> = emptyList(),
    val local: List<String> = emptyList(),
    val remoteBranches: List<String> = emptyList()
) {
    val dirty: Boolean get() = changeTotal > 0
    val remoteName: String get() = RemoteUrl.label(remote)
    val remoteShort: String get() = RemoteUrl.short(remote)
    val branches: List<String> get() = (local + remoteBranches).distinct().sorted()
}

object GitParse {
    fun info(text: String): GitInfo? {
        if (text.isBlank()) return null
        var path = ""
        var notRepo = false
        var broken = false
        var branch = ""
        var head = ""
        var last = ""
        var remote = ""
        var upstream = ""
        var ahead = 0
        var behind = 0
        var total = 0
        val changes = ArrayList<GitChange>()
        val local = ArrayList<String>()
        val remotes = ArrayList<String>()
        for (raw in text.lineSequence()) {
            val line = raw.trimEnd('\r')
            val i = line.indexOf('|')
            if (i <= 0) continue
            val v = line.substring(i + 1)
            when (line.substring(0, i)) {
                "PATH" -> path = v.trim()
                "NOTREPO" -> notRepo = true
                "BROKEN" -> broken = true
                "BRANCH" -> branch = v.trim()
                "HEAD" -> head = v.trim()
                "LAST" -> last = v.trim()
                "REMOTE" -> remote = v.trim()
                "UPSTREAM" -> upstream = v.trim()
                "AHEAD" -> ahead = v.trim().toIntOrNull() ?: 0
                "BEHIND" -> behind = v.trim().toIntOrNull() ?: 0
                "CT" -> total = v.trim().toIntOrNull() ?: 0
                "L" -> if (v.isNotBlank()) local.add(v.trim())
                "R" -> if (v.isNotBlank()) remotes.add(v.trim())
                "C" -> change(v)?.let { changes.add(it) }
            }
        }
        if (path.isEmpty()) return null
        return GitInfo(
            path = path,
            isRepo = !notRepo,
            broken = broken,
            branch = branch,
            head = head,
            last = last,
            remote = remote,
            upstream = upstream,
            ahead = ahead,
            behind = behind,
            changeTotal = total,
            changes = changes,
            local = local,
            remoteBranches = remotes
        )
    }

    fun plan(text: String): MirrorPlan? {
        if (text.isBlank()) return null
        var branch = ""
        var isNew = false
        var same = false
        var added = 0
        var changed = 0
        var deleted = 0
        val files = ArrayList<GitChange>()
        for (raw in text.lineSequence()) {
            val line = raw.trimEnd('\r')
            val i = line.indexOf('|')
            if (i <= 0) continue
            val key = line.substring(0, i)
            val v = line.substring(i + 1)
            when (key) {
                "BR" -> branch = v.trim()
                "NEW" -> isNew = true
                "SAME" -> same = true
                "NA" -> added = v.trim().toIntOrNull() ?: 0
                "NM" -> changed = v.trim().toIntOrNull() ?: 0
                "ND" -> deleted = v.trim().toIntOrNull() ?: 0
                "A", "M", "D" -> if (v.isNotEmpty()) files.add(GitChange(key, v))
            }
        }
        if (branch.isEmpty()) return null
        return MirrorPlan(branch, isNew, same, added, changed, deleted, files)
    }

    private fun change(v: String): GitChange? {
        if (v.length < 4) return null
        val xy = v.substring(0, 2)
        val p = v.substring(3).trim().removeSurrounding("\"")
        val code = when {
            xy == "??" -> "?"
            'D' in xy -> "D"
            'R' in xy -> "R"
            'A' in xy -> "A"
            else -> "M"
        }
        return GitChange(code, p)
    }
}

object RepoNames {
    fun normalize(url: String): String {
        val u = url.trim()
        return if (u.isEmpty() || u.contains("://") || u.startsWith("git@")) u else "https://$u"
    }

    fun fromUrl(url: String): String =
        url.trim().trimEnd('/').substringAfterLast('/').substringAfterLast(':').removeSuffix(".git").ifEmpty { "repo" }

    fun folder(name: String): String =
        name.trim().replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.').ifEmpty { "repo" }
}

object TreeWatch {
    private val skip = setOf(".git", "build", ".gradle", ".kotlin", ".idea", ".cxx", "node_modules")

    fun fingerprint(root: File): Long {
        var acc = 0L
        var n = 0
        val stack = ArrayList<File>()
        stack.add(root)
        while (stack.isNotEmpty() && n < 30000) {
            val dir = stack.removeAt(stack.size - 1)
            val kids = dir.listFiles() ?: continue
            for (f in kids) {
                if (f.name in skip) continue
                n++
                if (f.isDirectory) stack.add(f)
                acc += mix(f.name.hashCode().toLong() * 31 + f.lastModified() * 17 + f.length())
            }
        }
        return acc * 31 + n
    }

    private fun mix(a: Long): Long {
        var x = a * -7046029254386353131L
        x = x xor (x ushr 32)
        x *= -4658895280553007687L
        return x xor (x ushr 29)
    }
}

object RemoteUrl {
    class Ref(val host: String, val owner: String, val repo: String)

    private val pattern = Regex("^[A-Za-z+.-]+://(?:[^/@]*@)?([^/:]+)(?::\\d+)?/([^/]+)/([^/]+?)(?:\\.git)?/?$")

    fun parse(url: String): Ref? {
        val m = pattern.find(url.trim()) ?: return null
        return Ref(m.groupValues[1], m.groupValues[2], m.groupValues[3])
    }

    fun short(url: String): String {
        val u = url.trim()
        if (u.isEmpty()) return ""
        val r = parse(u) ?: return u.replace(Regex("://[^/@]*@"), "://")
        return "${r.host}/${r.owner}/${r.repo}"
    }

    fun label(url: String): String {
        val h = parse(url)?.host ?: return "remote"
        return when {
            h.equals("codeberg.org", true) -> "Codeberg"
            h.equals("github.com", true) -> "GitHub"
            else -> h
        }
    }
}

object Versions {
    private val core = Regex("(\\d+)\\.(\\d+)\\.(\\d+)")
    private val file = Regex("(\\d+\\.\\d+\\.\\d+[0-9A-Za-z.+-]*?)\\.mpp$", RegexOption.IGNORE_CASE)

    fun parse(v: String): List<Int>? =
        core.find(v)?.groupValues?.drop(1)?.map { it.toIntOrNull() ?: 0 }

    fun gt(a: String, b: String): Boolean {
        val x = parse(a) ?: return false
        val y = parse(b) ?: return true
        for (i in 0..2) if (x[i] != y[i]) return x[i] > y[i]
        return false
    }

    fun next(v: String): String? {
        val x = parse(v) ?: return null
        return "${x[0]}.${x[1]}.${x[2] + 1}"
    }

    fun fromFileName(name: String): String? = file.find(name)?.groupValues?.get(1)

    fun assetName(latestAsset: String, latestVersion: String, version: String, repo: String): String =
        if (latestAsset.isNotEmpty() && latestVersion.isNotEmpty() && latestAsset.contains(latestVersion)) {
            latestAsset.replace(latestVersion, version)
        } else {
            "$repo-$version.mpp"
        }
}

object BundleJson {
    fun render(createdAt: String, description: String, downloadUrl: String, signatureUrl: String, version: String): String =
        "{\n" +
            "  \"created_at\": ${q(createdAt)},\n" +
            "  \"description\": ${q(description)},\n" +
            "  \"download_url\": ${q(downloadUrl)},\n" +
            "  \"signature_download_url\": ${q(signatureUrl)},\n" +
            "  \"version\": ${q(version)}\n" +
            "}\n"

    private fun q(s: String): String {
        val b = StringBuilder("\"")
        for (c in s) {
            when {
                c == '"' -> b.append("\\\"")
                c == '\\' -> b.append("\\\\")
                c == '\n' -> b.append("\\n")
                c == '\r' -> b.append("\\r")
                c == '\t' -> b.append("\\t")
                c < ' ' -> b.append(String.format("\\u%04x", c.code))
                else -> b.append(c)
            }
        }
        return b.append('"').toString()
    }
}

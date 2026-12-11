package app.ftl.mppbuilder

import java.io.File

const val DEFAULT_TASK = ":patches:buildAndroid"

data class RepoEntry(
    val name: String,
    val path: String,
    val url: String = "",
    val task: String = DEFAULT_TASK,
    val version: String = ""
)

data class GitChange(val code: String, val path: String)

data class GitInfo(
    val path: String,
    val isRepo: Boolean = true,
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
    val branches: List<String> get() = (local + remoteBranches).distinct().sorted()
}

object GitParse {
    fun info(text: String): GitInfo? {
        if (text.isBlank()) return null
        var path = ""
        var notRepo = false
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

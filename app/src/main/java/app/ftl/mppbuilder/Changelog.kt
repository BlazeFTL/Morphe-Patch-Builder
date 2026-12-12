package app.ftl.mppbuilder

data class CbCommit(val sha: String, val message: String, val url: String)

object Changelog {
    class Parsed(val type: String, val scope: String, val breaking: Boolean, val subject: String)

    private val conv = Regex("^(\\w+)(?:\\(([^)]*)\\))?(!)?:\\s*(.+)$")

    private val sections = listOf(
        "fix" to "🐛 Bug Fixes",
        "feat" to "✨ New Features",
        "bump" to "🚀 Updated App Support",
        "perf" to "🔧 Improvements"
    )

    fun parse(message: String): Parsed? {
        val first = message.lineSequence().firstOrNull()?.trim().orEmpty()
        val m = conv.find(first) ?: return null
        val breaking = m.groupValues[3].isNotEmpty() || message.contains("BREAKING CHANGE")
        return Parsed(m.groupValues[1].lowercase(), m.groupValues[2].trim(), breaking, m.groupValues[4].trim())
    }

    private fun level(p: Parsed): Int = when {
        p.breaking -> 3
        p.type == "feat" -> 2
        p.type == "fix" || p.type == "bump" || p.type == "perf" -> 1
        p.type == "build" && p.scope == "Needs bump" -> 1
        else -> 0
    }

    fun nextVersion(prev: String, commits: List<CbCommit>): String? {
        val v = Versions.parse(prev) ?: return null
        val top = commits.mapNotNull { parse(it.message) }.maxOfOrNull { level(it) } ?: 0
        return when (maxOf(1, top)) {
            3 -> "${v[0] + 1}.0.0"
            2 -> "${v[0]}.${v[1] + 1}.0"
            else -> "${v[0]}.${v[1]}.${v[2] + 1}"
        }
    }

    fun listed(commits: List<CbCommit>): Int =
        commits.count { c -> parse(c.message)?.let { p -> sections.any { it.first == p.type } } == true }

    fun notes(
        version: String,
        prevTag: String,
        tag: String,
        repoUrl: String,
        date: String,
        commits: List<CbCommit>
    ): String {
        val patch = Versions.parse(version)?.get(2) ?: 1
        val hashes = if (patch != 0) "##" else "#"
        val title = if (prevTag.isNotEmpty()) "[$version]($repoUrl/compare/$prevTag...$tag)" else version
        val sb = StringBuilder("$hashes $title ($date)")
        val parsed = commits.mapNotNull { c -> parse(c.message)?.let { c to it } }
        var any = false
        for ((type, label) in sections) {
            val items = parsed
                .filter { it.second.type == type }
                .sortedWith(compareBy({ it.second.scope }, { it.second.subject }))
            if (items.isEmpty()) continue
            any = true
            sb.append("\n\n### ").append(label).append("\n")
            for ((c, p) in items) {
                sb.append("\n* ")
                if (p.scope.isNotEmpty()) sb.append("**").append(p.scope).append(":** ")
                val url = c.url.ifEmpty { "$repoUrl/commit/${c.sha}" }
                sb.append(p.subject).append(" ([").append(c.sha.take(7)).append("](").append(url).append("))")
            }
        }
        if (!any) sb.append("\n\nNo user-facing changes.")
        return sb.toString()
    }
}

object RepoFiles {
    private val gradle = Regex("(?m)^(version\\s*=\\s*)[^\\r\\n]*")
    private val listVer = Regex("(\"version\"\\s*:\\s*\")[^\"]*(\")")

    private fun splice(text: String, m: MatchResult, replacement: String): String =
        text.substring(0, m.range.first) + replacement + text.substring(m.range.last + 1)

    fun gradleVersion(text: String, version: String): String? {
        val m = gradle.find(text) ?: return null
        return splice(text, m, m.groupValues[1] + version)
    }

    fun listVersion(text: String, version: String): String? {
        val m = listVer.find(text) ?: return null
        return splice(text, m, m.groupValues[1] + version + m.groupValues[2])
    }

    fun prependChangelog(existing: String, notes: String): String =
        notes.trimEnd() + "\n\n" + existing.trimStart('\n', '\r')
}

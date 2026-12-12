package app.ftl.mppbuilder

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class ReleasePlan(
    val owner: String,
    val repo: String,
    val branch: String,
    val tag: String,
    val version: String,
    val notes: String,
    val prerelease: Boolean,
    val assetName: String,
    val bytes: ByteArray,
    val updateBundle: Boolean,
    val bundlePath: String
)

class ReleaseDone(
    val releaseUrl: String,
    val downloadUrl: String,
    val bundleUpdated: Boolean,
    val bundleError: String
)

class ReleaseForm(
    val owner: String,
    val repo: String,
    val remoteOk: Boolean,
    val fileName: String,
    val fileVersion: String?,
    val version: String,
    val tag: String,
    val assetName: String,
    val branch: String,
    val notes: String,
    val autoNotes: String,
    val commitCount: Int,
    val listedCount: Int
)

object Releaser {
    private fun now(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())

    private fun today(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())

    fun form(s: UiState): ReleaseForm {
        val r = s.rel
        val url = (s.git?.remote?.takeIf { it.isNotEmpty() } ?: s.active?.url).orEmpty()
        val ref = RemoteUrl.parse(url)
        val fileName = if (r.fileUri.isNotEmpty()) r.fileName else s.lastMpp.substringAfterLast('/')
        val fileVersion = Versions.fromFileName(fileName)
        val latestVersion = r.latestTag.trimStart('v', 'V')
        val prefix = r.latestTag.takeWhile { !it.isDigit() }.ifEmpty { "v" }
        val next = Changelog.nextVersion(latestVersion, r.commits)
        val suggested = when {
            fileVersion != null && (latestVersion.isEmpty() || Versions.gt(fileVersion, latestVersion)) -> fileVersion
            next != null -> next
            else -> fileVersion ?: "1.0.0"
        }
        val version = r.version.trim().ifEmpty { suggested }
        val tag = r.tag.trim().ifEmpty { prefix + version }
        val repoUrl = if (ref != null) "https://${ref.host}/${ref.owner}/${ref.repo}" else ""
        val auto = Changelog.notes(version, r.latestTag, tag, repoUrl, today(), r.commits)
        return ReleaseForm(
            owner = ref?.owner.orEmpty(),
            repo = ref?.repo.orEmpty(),
            remoteOk = ref != null && ref.host.equals(CB_HOST, true),
            fileName = fileName,
            fileVersion = fileVersion,
            version = version,
            tag = tag,
            assetName = r.assetName.trim().ifEmpty {
                Versions.assetName(r.latestAsset, latestVersion, version, ref?.repo ?: "patches")
            },
            branch = r.branch.trim().ifEmpty { s.git?.branch?.takeIf { it.isNotEmpty() } ?: "main" },
            notes = r.notes.trim().ifEmpty { auto },
            autoNotes = auto,
            commitCount = r.commits.size,
            listedCount = Changelog.listed(r.commits)
        )
    }

    suspend fun publish(token: String, p: ReleasePlan, step: (String) -> Unit): Result<ReleaseDone> {
        step("Checking tag ${p.tag}")
        val existed = Codeberg.tagExists(token, p.owner, p.repo, p.tag).getOrElse { return Result.failure(it) }
        if (existed) return Result.failure(Exception("Tag ${p.tag} already exists. Choose another version."))
        step("Creating release ${p.tag}")
        val rel = Codeberg.createRelease(token, p.owner, p.repo, p.tag, p.branch, p.tag, p.notes, p.prerelease)
            .getOrElse { return Result.failure(it) }
        step("Uploading ${p.assetName}")
        val url = Codeberg.uploadAsset(token, p.owner, p.repo, rel.id, p.assetName, p.bytes).getOrElse { e ->
            Codeberg.deleteRelease(token, p.owner, p.repo, rel.id)
            Codeberg.deleteTag(token, p.owner, p.repo, p.tag)
            return Result.failure(Exception("Upload failed, release removed. ${e.message}"))
        }
        val download = url.ifEmpty {
            "https://$CB_HOST/${p.owner}/${p.repo}/releases/download/${p.tag}/${p.assetName}"
        }
        if (!p.updateBundle) return Result.success(ReleaseDone(rel.htmlUrl, download, false, ""))
        step("Updating ${p.bundlePath}")
        val err = updateBundle(token, p, download)
        return Result.success(ReleaseDone(rel.htmlUrl, download, err == null, err.orEmpty()))
    }

    suspend fun updateBundle(token: String, p: ReleasePlan, downloadUrl: String): String? {
        val edits = ArrayList<FileEdit>()
        val bundle = Codeberg.getFile(token, p.owner, p.repo, p.bundlePath, p.branch)
            .getOrElse { return it.message ?: "Cannot read ${p.bundlePath}." }
        val sig = bundle?.let {
            runCatching { JSONObject(it.text).optString("signature_download_url") }.getOrDefault("")
        }.orEmpty()
        edits.add(
            FileEdit(p.bundlePath, BundleJson.render(now(), p.notes, downloadUrl, sig, p.version), bundle?.sha)
        )
        val log = Codeberg.getFile(token, p.owner, p.repo, "CHANGELOG.md", p.branch)
            .getOrElse { return it.message ?: "Cannot read CHANGELOG.md." }
        if (log != null) edits.add(FileEdit("CHANGELOG.md", RepoFiles.prependChangelog(log.text, p.notes), log.sha))
        val gradle = Codeberg.getFile(token, p.owner, p.repo, "gradle.properties", p.branch)
            .getOrElse { return it.message ?: "Cannot read gradle.properties." }
        val gradleText = gradle?.let { RepoFiles.gradleVersion(it.text, p.version) }
        if (gradle != null && gradleText != null && gradleText != gradle.text) {
            edits.add(FileEdit("gradle.properties", gradleText, gradle.sha))
        }
        val list = Codeberg.getFile(token, p.owner, p.repo, "patches-list.json", p.branch)
            .getOrElse { return it.message ?: "Cannot read patches-list.json." }
        val listText = list?.let { RepoFiles.listVersion(it.text, p.version) }
        if (list != null && listText != null && listText != list.text) {
            edits.add(FileEdit("patches-list.json", listText, list.sha))
        }
        val message = "chore: Release ${p.tag} [skip ci]\n\n${p.notes}"
        val batch = Codeberg.changeFiles(token, p.owner, p.repo, p.branch, message, edits)
        if (batch.isSuccess) return null
        var failure: String? = null
        for (e in edits) {
            val r = Codeberg.putFile(token, p.owner, p.repo, e.path, p.branch, message, e.text, e.sha)
            if (r.isFailure && failure == null) failure = r.exceptionOrNull()?.message ?: "Cannot update ${e.path}."
        }
        return failure
    }
}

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
    val notes: String
)

object Releaser {
    private fun now(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())

    fun form(s: UiState): ReleaseForm {
        val r = s.rel
        val url = (s.git?.remote?.takeIf { it.isNotEmpty() } ?: s.active?.url).orEmpty()
        val ref = RemoteUrl.parse(url)
        val fileName = if (r.fileUri.isNotEmpty()) r.fileName else s.lastMpp.substringAfterLast('/')
        val fileVersion = Versions.fromFileName(fileName)
        val latestVersion = r.latestTag.trimStart('v', 'V')
        val prefix = r.latestTag.takeWhile { !it.isDigit() }.ifEmpty { "v" }
        val next = Versions.next(latestVersion)
        val suggested = when {
            fileVersion != null && (latestVersion.isEmpty() || Versions.gt(fileVersion, latestVersion)) -> fileVersion
            next != null -> next
            else -> fileVersion ?: "1.0.0"
        }
        val version = r.version.trim().ifEmpty { suggested }
        return ReleaseForm(
            owner = ref?.owner.orEmpty(),
            repo = ref?.repo.orEmpty(),
            remoteOk = ref != null && ref.host.equals(CB_HOST, true),
            fileName = fileName,
            fileVersion = fileVersion,
            version = version,
            tag = r.tag.trim().ifEmpty { prefix + version },
            assetName = r.assetName.trim().ifEmpty {
                Versions.assetName(r.latestAsset, latestVersion, version, ref?.repo ?: "patches")
            },
            branch = r.branch.trim().ifEmpty { s.git?.branch?.takeIf { it.isNotEmpty() } ?: "main" },
            notes = r.notes.trim().ifEmpty { "Release $version" }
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
        val cur = Codeberg.getFile(token, p.owner, p.repo, p.bundlePath, p.branch)
            .getOrElse { return it.message ?: "Cannot read ${p.bundlePath}." }
        val sig = cur?.let {
            runCatching { JSONObject(it.text).optString("signature_download_url") }.getOrDefault("")
        }.orEmpty()
        val text = BundleJson.render(now(), p.notes, downloadUrl, sig, p.version)
        return Codeberg.putFile(
            token, p.owner, p.repo, p.bundlePath, p.branch, "Update ${p.bundlePath}", text, cur?.sha
        ).exceptionOrNull()?.message
    }
}

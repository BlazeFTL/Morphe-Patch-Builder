package app.ftl.mppbuilder

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RepoLayout(
    val patchRoot: String,
    val extRoot: String,
    val resRoot: String,
    val apps: List<String>,
    val exts: List<String>
) {
    fun extsFor(name: String): List<String> = RepoZip.extsFor(name, exts)
}

class ZipJob(val files: List<Pair<String, File>>, val extNames: List<String>)

class ZipDone(val path: String, val size: Long, val count: Int, val extNames: List<String>)

object RepoZip {
    private const val FTL_PATCH_ROOT = "patches/src/main/kotlin/app/ftl/patches"
    private const val KOTLIN_ROOT = "patches/src/main/kotlin"
    private const val EXT_ROOT = "extensions"
    private const val RES_ROOT = "patches/src/main/resources"

    private val skipDirs = setOf(".git", ".gradle", ".kotlin", ".idea", ".cxx", "node_modules")
    private val aliases = mapOf(
        "addsavedata" to listOf("addsave", "toast"),
        "customdpi" to listOf("dpi"),
        "spoofsignature" to listOf("signature")
    )
    private val extendWith = Regex("extendWith\\(\\s*\"extensions/([^\"]+?)\\.mpe\"\\s*\\)")

    fun safeName(s: String): String =
        s.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.').ifEmpty { "folder" }

    fun rel(root: File, f: File): String = f.relativeTo(root).invariantSeparatorsPath

    private fun skipDir(root: File, d: File): Boolean {
        if (d.name in skipDirs) return true
        if (d.name == "build") {
            val p = d.parentFile ?: return false
            return p == root || File(p, "build.gradle.kts").exists() || File(p, "build.gradle").exists()
        }
        return false
    }

    fun listDirs(root: File, rel: String): List<String> {
        val dir = if (rel.isEmpty()) root else File(root, rel)
        val kids = dir.listFiles() ?: return emptyList()
        return kids
            .filter { it.isDirectory && !skipDir(root, it) }
            .map { it.name }
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    fun extsFor(name: String, exts: List<String>): List<String> {
        val lower = name.lowercase()
        val set = LinkedHashSet<String>()
        exts.firstOrNull { it.lowercase() == lower }?.let { set.add(it) }
        aliases[lower]?.forEach { set.add(it) }
        return set.filter { it in exts }
    }

    fun detect(root: File): RepoLayout {
        val patchRoot = findPatchRoot(root)
        val extRoot = if (File(root, EXT_ROOT).isDirectory) EXT_ROOT else ""
        val resRoot = if (File(root, RES_ROOT).isDirectory) RES_ROOT else ""
        return RepoLayout(
            patchRoot = patchRoot,
            extRoot = extRoot,
            resRoot = resRoot,
            apps = if (patchRoot.isEmpty()) emptyList() else listDirs(root, patchRoot),
            exts = if (extRoot.isEmpty()) emptyList() else listDirs(root, extRoot)
        )
    }

    private fun findPatchRoot(root: File): String {
        if (File(root, FTL_PATCH_ROOT).isDirectory) return FTL_PATCH_ROOT
        val kt = File(root, KOTLIN_ROOT)
        if (!kt.isDirectory) return ""
        var level: List<File> = listOf(kt)
        for (depth in 0 until 6) {
            val next = ArrayList<File>()
            for (d in level) {
                val kids = d.listFiles { f -> f.isDirectory }?.sortedBy { it.name } ?: continue
                for (k in kids) {
                    if (k.name == "patches") return rel(root, k)
                    next.add(k)
                }
            }
            level = next
        }
        return ""
    }

    private fun addTree(root: File, relDir: String, exclude: File?, into: MutableMap<String, File>) {
        val start = if (relDir.isEmpty()) root else File(root, relDir)
        if (!start.isDirectory) return
        val excludePath = exclude?.absolutePath
        val stack = ArrayList<File>()
        stack.add(start)
        while (stack.isNotEmpty()) {
            val dir = stack.removeAt(stack.size - 1)
            val kids = dir.listFiles() ?: continue
            for (f in kids) {
                if (f.name == ".git") continue
                if (f.isDirectory) {
                    if (skipDir(root, f)) continue
                    if (excludePath != null && f.absolutePath == excludePath) continue
                    stack.add(f)
                } else if (f.isFile) {
                    if (f.name == "local.properties" && f.parentFile == root) continue
                    into[rel(root, f)] = f
                }
            }
        }
    }

    private fun job(map: Map<String, File>, extNames: List<String>): ZipJob =
        ZipJob(map.entries.sortedBy { it.key }.map { it.key to it.value }, extNames)

    fun tree(root: File, relDir: String, exclude: File?): ZipJob {
        val m = LinkedHashMap<String, File>()
        addTree(root, relDir, exclude, m)
        return job(m, emptyList())
    }

    fun app(
        root: File,
        layout: RepoLayout,
        name: String,
        withPatch: Boolean,
        withExt: Boolean,
        exclude: File?
    ): ZipJob {
        val out = LinkedHashMap<String, File>()
        val patchFiles = LinkedHashMap<String, File>()
        addTree(root, "${layout.patchRoot}/$name", exclude, patchFiles)
        val extNames = LinkedHashSet<String>()
        extNames.addAll(layout.extsFor(name))
        for ((path, f) in patchFiles) {
            if (!path.endsWith(".kt")) continue
            val text = runCatching { f.readText() }.getOrDefault("")
            for (m in extendWith.findAll(text)) extNames.add(m.groupValues[1])
        }
        if (withPatch) {
            out.putAll(patchFiles)
            if (layout.resRoot.isNotEmpty()) {
                File(root, layout.resRoot).listFiles()
                    ?.filter { it.isDirectory && it.name.equals(name, ignoreCase = true) }
                    ?.forEach { addTree(root, "${layout.resRoot}/${it.name}", exclude, out) }
            }
        }
        val used = ArrayList<String>()
        if (withExt && layout.extRoot.isNotEmpty()) {
            for (e in extNames) {
                if (File(root, "${layout.extRoot}/$e").isDirectory) {
                    addTree(root, "${layout.extRoot}/$e", exclude, out)
                    used.add(e)
                }
            }
        }
        return job(out, used)
    }

    fun write(files: List<Pair<String, File>>, dest: File, onProgress: (Int, Int) -> Unit): Long {
        val dir = dest.parentFile ?: throw IllegalStateException("Bad output folder.")
        if (!dir.isDirectory && !dir.mkdirs()) {
            throw IllegalStateException("Cannot create ${dir.path}. Grant All files access in Setup.")
        }
        val tmp = File(dir, dest.name + ".part")
        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(tmp), 64 * 1024)).use { zip ->
                zip.setLevel(6)
                var n = 0
                for ((path, f) in files) {
                    n++
                    if (!f.isFile) continue
                    val e = ZipEntry(path)
                    e.time = f.lastModified()
                    zip.putNextEntry(e)
                    FileInputStream(f).use { it.copyTo(zip, 64 * 1024) }
                    zip.closeEntry()
                    if (n % 25 == 0 || n == files.size) onProgress(n, files.size)
                }
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
        return dest.length()
    }
}

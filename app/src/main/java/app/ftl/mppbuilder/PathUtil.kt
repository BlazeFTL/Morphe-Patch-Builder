package app.ftl.mppbuilder

import android.net.Uri
import android.provider.DocumentsContract
import java.io.File

object PathUtil {
    fun treeToPath(uri: Uri): String? = runCatching {
        val id = DocumentsContract.getTreeDocumentId(uri)
        val vol = id.substringBefore(':')
        val rel = id.substringAfter(':', "")
        val base = if (vol.equals("primary", true)) "/storage/emulated/0" else "/storage/$vol"
        if (rel.isEmpty()) base else "$base/$rel"
    }.getOrNull()
}

object ProjectScanner {
    private val skip = setOf("build", "node_modules", "docs", "research")

    fun tasks(root: File): List<String> {
        val out = mutableListOf<String>()
        fun walk(dir: File, depth: Int, path: String) {
            if (depth > 3) return
            val children = dir.listFiles()?.sortedBy { it.name } ?: return
            for (f in children) {
                if (!f.isDirectory || f.name in skip || f.name.startsWith(".")) continue
                val p = "$path:${f.name}"
                val gradle = File(f, "build.gradle.kts")
                val isPatches = gradle.isFile && runCatching { gradle.readText().contains("patches {") }.getOrDefault(false)
                if (isPatches) out += "$p:buildAndroid"
                walk(f, depth + 1, p)
            }
        }
        walk(root, 1, "")
        return out
    }
}

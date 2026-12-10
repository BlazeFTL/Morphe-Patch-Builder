package app.ftl.mppbuilder

import android.app.Application
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile

enum class Phase { IDLE, QUEUED, RUNNING, SUCCESS, FAILED }

enum class JobKind(val logName: String, val statusName: String) {
    BUILD("build.log", "status.txt"),
    SETUP("setup.log", "setup-status.txt")
}

data class UiState(
    val src: String = "",
    val out: String = DEFAULT_OUT,
    val task: String = ":patches:buildAndroid",
    val version: String = "",
    val user: String = "",
    val token: String = "",
    val tasks: List<String> = emptyList(),
    val termuxInstalled: Boolean = false,
    val termuxPermission: Boolean = false,
    val allFiles: Boolean = false,
    val kind: JobKind = JobKind.BUILD,
    val phase: Phase = Phase.IDLE,
    val log: String = "",
    val result: String = "",
    val error: String = "",
    val elapsed: Long = 0
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val _state = MutableStateFlow(
        UiState(
            src = prefs.src,
            out = prefs.out.ifEmpty { DEFAULT_OUT },
            task = prefs.task.ifEmpty { ":patches:buildAndroid" },
            version = prefs.version,
            user = prefs.user,
            token = prefs.token
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()
    private var pollJob: Job? = null

    init {
        refreshEnv()
        if (prefs.src.isNotEmpty()) scan(prefs.src, keepTask = true)
        val status = File(LOG_DIR, JobKind.BUILD.statusName)
        if (status.isFile && runCatching { status.readText().trim() }.getOrDefault("") == "RUNNING") {
            poll(JobKind.BUILD)
        }
    }

    fun refreshEnv() {
        val c = getApplication<Application>()
        _state.update {
            it.copy(
                termuxInstalled = TermuxBridge.installed(c),
                termuxPermission = TermuxBridge.hasPermission(c),
                allFiles = Environment.isExternalStorageManager()
            )
        }
    }

    fun setSrc(path: String) {
        prefs.src = path
        _state.update { it.copy(src = path) }
        scan(path, keepTask = false)
    }

    fun setOut(v: String) {
        prefs.out = v
        _state.update { it.copy(out = v) }
    }

    fun setTask(v: String) {
        prefs.task = v
        _state.update { it.copy(task = v) }
    }

    fun setVersion(v: String) {
        prefs.version = v
        _state.update { it.copy(version = v) }
    }

    fun setUser(v: String) {
        prefs.user = v
        _state.update { it.copy(user = v) }
    }

    fun setToken(v: String) {
        prefs.token = v
        _state.update { it.copy(token = v) }
    }

    private fun scan(path: String, keepTask: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val tasks = ProjectScanner.tasks(File(path))
            _state.update { s ->
                val task = when {
                    keepTask -> s.task
                    tasks.isNotEmpty() && s.task !in tasks -> tasks.first()
                    else -> s.task
                }
                prefs.task = task
                s.copy(tasks = tasks, task = task)
            }
        }
    }

    fun startSetup() {
        val ctx = getApplication<Application>()
        val dir = File(LOG_DIR)
        val ok = runCatching {
            dir.mkdirs()
            File(dir, JobKind.SETUP.logName).writeText("")
            File(dir, JobKind.SETUP.statusName).writeText("QUEUED")
        }.isSuccess
        if (!ok) return fail(JobKind.SETUP, "Cannot write to shared storage. Grant All files access.")
        val script = ctx.assets.open("setup.sh").bufferedReader().use { it.readText() }
        TermuxBridge.run(ctx, script, listOf(LOG_DIR))
            .onFailure { return fail(JobKind.SETUP, "Termux call failed: ${it.message}") }
        poll(JobKind.SETUP)
    }

    fun startBuild() {
        val s = _state.value
        if (s.src.isBlank()) return fail(JobKind.BUILD, "Pick the project folder first.")
        val ctx = getApplication<Application>()
        val dir = File(LOG_DIR)
        val ok = runCatching {
            dir.mkdirs()
            File(dir, JobKind.BUILD.logName).writeText("")
            File(dir, JobKind.BUILD.statusName).writeText("QUEUED")
        }.isSuccess
        if (!ok) return fail(JobKind.BUILD, "Cannot write to shared storage. Grant All files access.")
        val script = ctx.assets.open("build.sh").bufferedReader().use { it.readText() }
        val args = listOf(
            s.src, File(s.src).name, s.out.ifBlank { DEFAULT_OUT }, s.task.trim(),
            s.version.trim(), s.user.trim(), s.token.trim(), LOG_DIR
        )
        TermuxBridge.run(ctx, script, args)
            .onFailure { return fail(JobKind.BUILD, "Termux call failed: ${it.message}") }
        poll(JobKind.BUILD)
    }

    fun cancel() {
        val ctx = getApplication<Application>()
        val script = ctx.assets.open("cancel.sh").bufferedReader().use { it.readText() }
        TermuxBridge.run(ctx, script, listOf(LOG_DIR))
    }

    private fun fail(kind: JobKind, msg: String) {
        _state.update { it.copy(kind = kind, phase = Phase.FAILED, error = msg, result = "", log = "") }
    }

    private fun poll(kind: JobKind) {
        pollJob?.cancel()
        val t0 = System.currentTimeMillis()
        _state.update { it.copy(kind = kind, phase = Phase.QUEUED, log = "", result = "", error = "", elapsed = 0) }
        pollJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                val status = runCatching { File(LOG_DIR, kind.statusName).readText().trim() }.getOrDefault("")
                val log = tail(File(LOG_DIR, kind.logName), 24_000)
                val elapsed = (System.currentTimeMillis() - t0) / 1000
                var phase = Phase.QUEUED
                var result = ""
                var err = ""
                when {
                    status.startsWith("SUCCESS") -> {
                        phase = Phase.SUCCESS
                        result = status.substringAfter('|', "")
                    }
                    status.startsWith("FAILED") -> {
                        phase = Phase.FAILED
                        err = status.substringAfter('|', "")
                    }
                    status.startsWith("RUNNING") -> phase = Phase.RUNNING
                    elapsed > 25 -> {
                        phase = Phase.FAILED
                        err = "Termux did not start the job. Finish the one-time Termux setup (allow-external-apps, storage) and try again."
                    }
                }
                _state.update { it.copy(phase = phase, log = log, result = result, error = err, elapsed = elapsed) }
                if (phase == Phase.SUCCESS || phase == Phase.FAILED) break
                delay(700)
            }
        }
    }

    private fun tail(f: File, max: Int): String {
        if (!f.isFile) return ""
        return runCatching {
            RandomAccessFile(f, "r").use { r ->
                val len = r.length()
                val start = (len - max).coerceAtLeast(0)
                r.seek(start)
                val buf = ByteArray((len - start).toInt())
                r.readFully(buf)
                val s = String(buf, Charsets.UTF_8)
                if (start > 0) s.substringAfter('\n', s) else s
            }
        }.getOrDefault("")
    }
}

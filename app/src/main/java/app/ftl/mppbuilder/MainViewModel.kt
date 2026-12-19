package app.ftl.mppbuilder

import android.app.Application
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap

enum class Phase { IDLE, QUEUED, RUNNING, SUCCESS, FAILED }

enum class JobKind(val logName: String, val statusName: String) {
    BUILD("build.log", "status.txt"),
    SETUP("setup.log", "setup-status.txt")
}

data class ReleaseUi(
    val loading: Boolean = false,
    val loadedFor: String = "",
    val loadError: String = "",
    val latestTag: String = "",
    val latestAsset: String = "",
    val version: String = "",
    val notes: String = "",
    val tag: String = "",
    val assetName: String = "",
    val branch: String = "",
    val bundlePath: String = "patches-bundle.json",
    val updateBundle: Boolean = true,
    val prerelease: Boolean = false,
    val fileUri: String = "",
    val fileName: String = "",
    val busy: Boolean = false,
    val step: String = "",
    val error: String = "",
    val doneUrl: String = "",
    val doneMsg: String = "",
    val bundleError: String = "",
    val commits: List<CbCommit> = emptyList(),
    val commitsFor: String = "",
    val commitsLoading: Boolean = false
)

data class ZipUi(
    val busy: Boolean = false,
    val label: String = "",
    val done: Int = 0,
    val total: Int = 0,
    val path: String = "",
    val size: Long = 0,
    val note: String = "",
    val error: String = ""
)

data class UiState(
    val repos: List<RepoEntry> = emptyList(),
    val activePath: String = "",
    val out: String = DEFAULT_OUT,
    val reposDir: String = DEFAULT_REPOS,
    val user: String = "",
    val token: String = "",
    val cbUser: String = "",
    val cbEmail: String = "",
    val cbToken: String = "",
    val cbBusy: Boolean = false,
    val cbError: String = "",
    val cbRepos: List<CbRepo> = emptyList(),
    val cbLoaded: Boolean = false,
    val tasks: List<String> = emptyList(),
    val termuxInstalled: Boolean = false,
    val termuxPermission: Boolean = false,
    val allFiles: Boolean = false,
    val kind: JobKind = JobKind.BUILD,
    val phase: Phase = Phase.IDLE,
    val log: String = "",
    val result: String = "",
    val error: String = "",
    val elapsed: Long = 0,
    val git: GitInfo? = null,
    val gitRunning: Boolean = false,
    val gitLabel: String = "",
    val gitLog: String = "",
    val gitError: String = "",
    val lastCheck: Long = 0,
    val autoNote: String = "",
    val lastMpp: String = "",
    val rel: ReleaseUi = ReleaseUi(),
    val zip: ZipUi = ZipUi(),
    val zipOut: String = DEFAULT_ZIP,
    val zipPatch: Boolean = true,
    val zipExt: Boolean = true,
    val layout: RepoLayout? = null,
    val layoutFor: String = "",
    val mirror: MirrorPlan? = null
) {
    val active: RepoEntry? get() = repos.firstOrNull { it.path == activePath }
    val task: String get() = active?.task ?: DEFAULT_TASK
    val version: String get() = active?.version.orEmpty()
    val buildBusy: Boolean get() = phase == Phase.QUEUED || phase == Phase.RUNNING
    val busy: Boolean get() = buildBusy || gitRunning
    val ready: Boolean get() = termuxInstalled && termuxPermission && allFiles
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<UiState> = _state.asStateFlow()
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()
    private var pollJob: Job? = null
    private var gitPollJob: Job? = null
    private var watchJob: Job? = null
    private val gitLock = Any()
    private val lastAutoAt = ConcurrentHashMap<String, Long>()

    @Volatile
    private var baseline = 0L

    @Volatile
    private var probeFailed = false

    init {
        refreshEnv()
        _state.value.active?.let { scan(it.path, keepTask = true) }
        val status = File(LOG_DIR, JobKind.BUILD.statusName)
        if (status.isFile && runCatching { status.readText().trim() }.getOrDefault("") == "RUNNING") {
            poll(JobKind.BUILD)
        }
    }

    private fun load(): UiState {
        if (prefs.repos.isEmpty() && prefs.src.isNotEmpty()) {
            val p = prefs.src
            prefs.repos = listOf(
                RepoEntry(File(p).name, p, "", prefs.task.ifEmpty { DEFAULT_TASK }, prefs.version)
            )
            prefs.active = p
            prefs.src = ""
        }
        val repos = prefs.repos
        val active = repos.firstOrNull { it.path == prefs.active }?.path
            ?: repos.firstOrNull()?.path.orEmpty()
        return UiState(
            repos = repos,
            activePath = active,
            out = prefs.out.ifEmpty { DEFAULT_OUT },
            reposDir = prefs.reposDir.ifEmpty { DEFAULT_REPOS },
            user = prefs.user,
            token = prefs.token,
            cbUser = prefs.cbUser,
            cbEmail = prefs.cbEmail,
            cbToken = prefs.cbToken,
            lastMpp = prefs.lastMpp,
            zipOut = prefs.zipOut.ifEmpty { DEFAULT_ZIP },
            zipPatch = prefs.zipPatch,
            zipExt = prefs.zipExt
        )
    }

    fun refreshEnv() {
        val c = getApplication<Application>()
        probeFailed = false
        _state.update {
            it.copy(
                termuxInstalled = TermuxBridge.installed(c),
                termuxPermission = TermuxBridge.hasPermission(c),
                allFiles = Environment.isExternalStorageManager()
            )
        }
    }

    fun setForeground(fg: Boolean) {
        if (fg) {
            startWatch()
        } else {
            watchJob?.cancel()
            watchJob = null
        }
    }

    private fun startWatch() {
        watchJob?.cancel()
        watchJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                val s = _state.value
                val a = s.active
                if (a != null && s.ready && !s.busy) {
                    val g = s.git
                    if (g == null) {
                        if (!probeFailed) runGit("state", a.path)
                    } else if (g.isRepo && !a.localOnly) {
                        val fp = TreeWatch.fingerprint(File(a.path))
                        if (baseline == 0L) {
                            baseline = fp
                        } else if (fp != baseline) {
                            baseline = fp
                            runGit("state", a.path)
                        } else if (a.autoSync && g.upstream.isNotEmpty()) {
                            autoCheck(a)
                        }
                    }
                }
                delay(3500)
            }
        }
    }

    private fun autoCheck(a: RepoEntry) {
        val now = System.currentTimeMillis()
        val last = lastAutoAt[a.path] ?: 0L
        if (now - last < a.autoMinutes * 60_000L) return
        val started = runGit("autosync", a.path) { msg ->
            _state.update { it.copy(lastCheck = System.currentTimeMillis(), autoNote = msg) }
            if (msg.startsWith("Auto-synced")) {
                scan(a.path, keepTask = true)
                bumpCommits()
                _events.tryEmit(msg)
            }
        }
        if (started) lastAutoAt[a.path] = now
    }

    fun setAutoSync(v: Boolean) {
        lastAutoAt.remove(_state.value.activePath)
        updateActive { it.copy(autoSync = v) }
        _state.update { it.copy(autoNote = "", lastCheck = 0) }
    }

    fun setAutoMinutes(v: Int) = updateActive { it.copy(autoMinutes = v) }

    fun setOut(v: String) {
        prefs.out = v
        _state.update { it.copy(out = v) }
    }

    fun setReposDir(v: String) {
        prefs.reposDir = v
        _state.update { it.copy(reposDir = v) }
    }

    fun setUser(v: String) {
        prefs.user = v
        _state.update { it.copy(user = v) }
    }

    fun setToken(v: String) {
        prefs.token = v
        _state.update { it.copy(token = v) }
    }

    fun setTask(v: String) = updateActive { it.copy(task = v) }

    fun setVersion(v: String) = updateActive { it.copy(version = v) }

    private fun updateActive(f: (RepoEntry) -> RepoEntry) {
        val s = _state.value
        val a = s.active ?: return
        val repos = s.repos.map { if (it.path == a.path) f(it) else it }
        prefs.repos = repos
        _state.update { it.copy(repos = repos) }
    }

    private fun updateRepoUrl(path: String, url: String) {
        val repos = _state.value.repos.map { if (it.path == path) it.copy(url = url, localOnly = false) else it }
        prefs.repos = repos
        _state.update { it.copy(repos = repos) }
    }

    private fun scan(path: String, keepTask: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val tasks = ProjectScanner.tasks(File(path))
            _state.update { if (it.activePath == path) it.copy(tasks = tasks) else it }
            val a = _state.value.repos.firstOrNull { it.path == path }
            if (a != null && !keepTask && tasks.isNotEmpty() && a.task !in tasks) {
                val repos = _state.value.repos.map { if (it.path == path) it.copy(task = tasks.first()) else it }
                prefs.repos = repos
                _state.update { it.copy(repos = repos) }
            }
        }
    }

    fun selectRepo(path: String) {
        if (path == _state.value.activePath) return
        prefs.active = path
        baseline = 0L
        probeFailed = false
        _state.update {
            it.copy(activePath = path, git = null, gitError = "", gitLog = "", tasks = emptyList(), rel = ReleaseUi(), lastCheck = 0, autoNote = "", layout = null, layoutFor = "", mirror = null, zip = ZipUi())
        }
        scan(path, keepTask = true)
        gitRefresh()
    }

    fun addFolder(path: String) {
        val p = path.trimEnd('/')
        if (p.isEmpty()) return
        registerRepo(File(p).name, p, "")
        gitRefresh()
    }

    private fun registerRepo(name: String, path: String, url: String) {
        val s = _state.value
        val existing = s.repos.any { it.path == path }
        val repos = if (existing) s.repos else s.repos + RepoEntry(name, path, url)
        prefs.repos = repos
        prefs.active = path
        baseline = 0L
        probeFailed = false
        _state.update {
            it.copy(repos = repos, activePath = path, git = null, gitError = "", gitLog = "", tasks = emptyList(), rel = ReleaseUi(), lastCheck = 0, autoNote = "", layout = null, layoutFor = "", mirror = null, zip = ZipUi())
        }
        scan(path, keepTask = existing)
    }

    fun removeActive() {
        val s = _state.value
        val repos = s.repos.filter { it.path != s.activePath }
        val next = repos.firstOrNull()?.path.orEmpty()
        prefs.repos = repos
        prefs.active = next
        baseline = 0L
        _state.update {
            it.copy(repos = repos, activePath = next, git = null, gitError = "", gitLog = "", tasks = emptyList(), rel = ReleaseUi(), lastCheck = 0, autoNote = "", layout = null, layoutFor = "", mirror = null, zip = ZipUi())
        }
        if (next.isNotEmpty()) {
            scan(next, keepTask = true)
            gitRefresh()
        }
    }

    fun setCbToken(v: String) {
        prefs.cbToken = v
        _state.update { it.copy(cbToken = v, cbError = "") }
    }

    fun connectCodeberg() {
        val t = _state.value.cbToken.trim()
        if (t.isEmpty()) return
        _state.update { it.copy(cbBusy = true, cbError = "") }
        viewModelScope.launch {
            Codeberg.user(t)
                .onSuccess { u ->
                    prefs.cbToken = t
                    prefs.cbUser = u.login
                    prefs.cbEmail = u.email
                    _state.update {
                        it.copy(cbBusy = false, cbToken = t, cbUser = u.login, cbEmail = u.email, cbError = "", cbLoaded = false)
                    }
                    loadCbRepos()
                }
                .onFailure { e ->
                    _state.update { it.copy(cbBusy = false, cbUser = "", cbError = e.message.orEmpty()) }
                }
        }
    }

    fun disconnectCodeberg() {
        prefs.cbToken = ""
        prefs.cbUser = ""
        prefs.cbEmail = ""
        _state.update {
            it.copy(cbToken = "", cbUser = "", cbEmail = "", cbRepos = emptyList(), cbLoaded = false, cbError = "")
        }
    }

    fun loadCbRepos() {
        val t = _state.value.cbToken.trim()
        if (t.isEmpty() || _state.value.cbBusy) return
        _state.update { it.copy(cbBusy = true, cbError = "") }
        viewModelScope.launch {
            Codeberg.repos(t)
                .onSuccess { list ->
                    _state.update { it.copy(cbBusy = false, cbRepos = list, cbLoaded = true) }
                }
                .onFailure { e ->
                    _state.update { it.copy(cbBusy = false, cbError = e.message.orEmpty(), cbLoaded = true) }
                }
        }
    }

    fun cloneRepo(rawUrl: String, nameHint: String, branch: String) {
        val s = _state.value
        val url = RepoNames.normalize(rawUrl)
        if (url.isEmpty()) return
        val name = RepoNames.folder(nameHint.ifBlank { RepoNames.fromUrl(url) })
        val dest = s.reposDir.trimEnd('/') + "/" + name
        if (s.repos.any { it.path == dest }) {
            selectRepo(dest)
            _events.tryEmit("Already added")
            return
        }
        runGit("clone", dest, url, branch.trim(), "Cloning $name") { registerRepo(name, dest, url) }
    }

    fun linkActive(rawUrl: String, branch: String) {
        val r = _state.value.active ?: return
        val url = RepoNames.normalize(rawUrl)
        if (url.isEmpty()) return
        runGit("link", r.path, url, branch.trim(), "Connecting") {
            updateRepoUrl(r.path, url)
            scan(r.path, keepTask = true)
            bumpCommits()
            _state.update { it.copy(mirror = null, lastCheck = 0, autoNote = "") }
        }
    }

    fun gitRefresh() {
        val r = _state.value.active ?: return
        runGit("state", r.path)
    }

    fun gitSync() {
        val r = _state.value.active ?: return
        runGit("pull", r.path, label = "Syncing") {
            scan(r.path, keepTask = true)
            bumpCommits()
        }
    }

    fun gitFetch() {
        val r = _state.value.active ?: return
        runGit("fetch", r.path, label = "Fetching")
    }

    fun gitPush(message: String) {
        val r = _state.value.active ?: return
        runGit("push", r.path, message.trim(), label = "Pushing") { bumpCommits() }
    }

    fun gitCheckout(branch: String) {
        val r = _state.value.active ?: return
        runGit("checkout", r.path, branch, label = "Switching to $branch") { scan(r.path, keepTask = true) }
    }

    fun gitDiscard() {
        val r = _state.value.active ?: return
        runGit("discard", r.path, label = "Resetting") {
            scan(r.path, keepTask = true)
            bumpCommits()
        }
    }

    private fun runGit(
        op: String,
        dest: String,
        a1: String = "",
        a2: String = "",
        label: String = "",
        onOk: (String) -> Unit = {}
    ): Boolean {
        val quiet = label.isEmpty()
        val ctx = getApplication<Application>()
        synchronized(gitLock) {
            val s = _state.value
            if (s.gitRunning || s.buildBusy) return false
            _state.update {
                it.copy(gitRunning = true, gitLabel = label, gitError = if (quiet) it.gitError else "")
            }
        }
        val dir = File(LOG_DIR)
        val prepared = runCatching {
            dir.mkdirs()
            File(dir, GIT_LOG).writeText("")
            File(dir, GIT_OUT).delete()
            File(dir, GIT_PLAN).delete()
            File(dir, GIT_STATUS).writeText("QUEUED")
        }.isSuccess
        if (!prepared) {
            gitFailed(quiet, "Cannot write to shared storage. Grant All files access.")
            return false
        }
        val script = ctx.assets.open("git.sh").bufferedReader().use { it.readText() }
        val st = _state.value
        val args = listOf(
            LOG_DIR, op, dest, a1, a2,
            CB_HOST, st.cbUser.ifEmpty { "token" }, st.cbToken.trim(), st.cbUser, st.cbEmail
        )
        TermuxBridge.run(ctx, script, args)
            .onFailure {
                gitFailed(quiet, "Termux call failed: ${it.message}")
                return false
            }
        pollGit(quiet, dest, onOk)
        return true
    }

    private fun gitFailed(quiet: Boolean, msg: String) {
        if (quiet) probeFailed = true
        _state.update {
            it.copy(gitRunning = false, gitLabel = "", gitError = if (quiet) it.gitError else msg)
        }
    }

    private fun pollGit(quiet: Boolean, dest: String, onOk: (String) -> Unit) {
        gitPollJob?.cancel()
        val t0 = System.currentTimeMillis()
        gitPollJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                val status = runCatching { File(LOG_DIR, GIT_STATUS).readText().trim() }.getOrDefault("")
                val log = tail(File(LOG_DIR, GIT_LOG), 16_000)
                val elapsed = (System.currentTimeMillis() - t0) / 1000
                when {
                    status.startsWith("SUCCESS") -> {
                        finishGit(true, status.substringAfter('|', ""), quiet, dest, log, onOk)
                        break
                    }
                    status.startsWith("FAILED") -> {
                        finishGit(false, status.substringAfter('|', ""), quiet, dest, log) {}
                        break
                    }
                    status.startsWith("RUNNING") -> _state.update { it.copy(gitLog = log) }
                    elapsed > 25 -> {
                        finishGit(
                            false,
                            "Termux did not start the job. Finish the one-time Termux setup (allow-external-apps, storage) and try again.",
                            quiet, dest, log
                        ) {}
                        break
                    }
                }
                delay(350)
            }
        }
    }

    private fun finishGit(ok: Boolean, msg: String, quiet: Boolean, dest: String, log: String, onOk: (String) -> Unit) {
        val info = runCatching { GitParse.info(File(LOG_DIR, GIT_OUT).readText()) }.getOrNull()
        if (ok) {
            probeFailed = false
            onOk(msg)
        } else if (quiet) {
            probeFailed = true
        }
        if (dest == _state.value.activePath) baseline = TreeWatch.fingerprint(File(dest))
        _state.update { s ->
            s.copy(
                git = if (info != null && info.path == s.activePath) info else s.git,
                gitRunning = false,
                gitLabel = "",
                gitLog = log,
                gitError = when {
                    ok -> ""
                    quiet -> s.gitError
                    else -> msg
                }
            )
        }
        if (!quiet && msg.isNotBlank()) _events.tryEmit(msg)
    }

    private fun bumpCommits() = editRelease { it.copy(commitsFor = "") }

    fun gitMirrorPlan() {
        val r = _state.value.active ?: return
        runGit("mirrorplan", r.path, label = "Comparing with the remote") {
            val plan = runCatching { GitParse.plan(File(LOG_DIR, GIT_PLAN).readText()) }.getOrNull()
            _state.update { it.copy(mirror = plan) }
        }
    }

    fun gitMirror(message: String) {
        val r = _state.value.active ?: return
        _state.update { it.copy(mirror = null) }
        runGit("mirror", r.path, message.trim(), label = "Making the remote match") {
            scan(r.path, keepTask = true)
            bumpCommits()
        }
    }

    fun dismissMirror() {
        _state.update { it.copy(mirror = null) }
    }

    private fun syncAfterRelease() {
        val s = _state.value
        val a = s.active ?: return
        val g = s.git ?: return
        if (a.localOnly || !g.isRepo) return
        if (g.ahead > 0 || g.changes.any { it.code != "?" }) return
        runGit("pull", a.path, label = "Getting the release commit") {
            scan(a.path, keepTask = true)
            bumpCommits()
        }
    }

    fun setZipOut(v: String) {
        prefs.zipOut = v
        _state.update { it.copy(zipOut = v) }
    }

    fun setZipPatch(v: Boolean) {
        prefs.zipPatch = v
        _state.update { it.copy(zipPatch = v) }
    }

    fun setZipExt(v: Boolean) {
        prefs.zipExt = v
        _state.update { it.copy(zipExt = v) }
    }

    fun togglePin(rel: String) {
        if (rel.isEmpty()) return
        updateActive { r -> r.copy(pins = if (rel in r.pins) r.pins - rel else r.pins + rel) }
    }

    fun loadLayout(force: Boolean = false) {
        val a = _state.value.active ?: return
        if (!force && _state.value.layout != null && _state.value.layoutFor == a.path) return
        viewModelScope.launch(Dispatchers.IO) {
            val l = RepoZip.detect(File(a.path))
            _state.update { if (it.activePath == a.path) it.copy(layout = l, layoutFor = a.path) else it }
        }
    }

    fun zipApp(name: String) {
        val s = _state.value
        val layout = s.layout ?: return
        val withPatch = s.zipPatch
        val withExt = s.zipExt
        if (!withPatch && !withExt) {
            _events.tryEmit("Tick Patch and/or Ext")
            return
        }
        runZip(name, RepoZip.safeName(name) + ".zip") { root, out ->
            RepoZip.app(root, layout, name, withPatch, withExt, out)
        }
    }

    fun zipExtension(name: String) {
        val extRoot = _state.value.layout?.extRoot?.ifEmpty { null } ?: "extensions"
        runZip(name, RepoZip.safeName(name) + "-extension.zip") { root, out ->
            RepoZip.tree(root, "$extRoot/$name", out)
        }
    }

    fun zipFolder(rel: String) {
        val repo = _state.value.active ?: return
        val label = if (rel.isEmpty()) repo.name else rel.substringAfterLast('/')
        runZip(label, RepoZip.safeName(label) + ".zip") { root, out -> RepoZip.tree(root, rel, out) }
    }

    fun zipRepo() {
        val repo = _state.value.active ?: return
        val name = File(repo.path).name
        runZip(name, RepoZip.safeName(name) + ".zip") { root, out -> RepoZip.tree(root, "", out) }
    }

    private fun runZip(label: String, fileName: String, build: (File, File) -> ZipJob) {
        val s = _state.value
        val repo = s.active ?: return
        if (s.zip.busy) return
        val root = File(repo.path)
        val outDir = File(s.zipOut.ifBlank { DEFAULT_ZIP })
        _state.update { it.copy(zip = ZipUi(busy = true, label = label)) }
        viewModelScope.launch(Dispatchers.IO) {
            val r = runCatching {
                if (!root.isDirectory) throw IllegalStateException("Folder not found: ${repo.path}")
                val job = build(root, outDir)
                if (job.files.isEmpty()) throw IllegalStateException("Nothing to zip here.")
                val dest = File(outDir, fileName)
                val size = RepoZip.write(job.files, dest) { d, t ->
                    _state.update { st -> st.copy(zip = st.zip.copy(done = d, total = t)) }
                }
                ZipDone(dest.absolutePath, size, job.files.size, job.extNames)
            }
            r.onSuccess { d ->
                val note = buildString {
                    append(d.count).append(" files")
                    if (d.extNames.isNotEmpty()) append(", ext: ").append(d.extNames.joinToString(", "))
                }
                _state.update { it.copy(zip = ZipUi(path = d.path, size = d.size, note = note)) }
                _events.tryEmit("Saved " + File(d.path).name)
            }
            r.onFailure { e ->
                _state.update { it.copy(zip = ZipUi(error = e.message ?: "Zip failed.")) }
            }
        }
    }

    fun setLocalOnly(v: Boolean) = updateActive { it.copy(localOnly = v) }

    fun editRelease(f: (ReleaseUi) -> ReleaseUi) {
        _state.update { it.copy(rel = f(it.rel)) }
    }

    fun pickMpp(uri: Uri) {
        val ctx = getApplication<Application>()
        val name = runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file.mpp"
        editRelease { it.copy(fileUri = uri.toString(), fileName = name, error = "", doneUrl = "", doneMsg = "") }
    }

    fun loadReleases(force: Boolean = false) {
        val s = _state.value
        val f = Releaser.form(s)
        val key = "${f.owner}/${f.repo}"
        if (!f.remoteOk || s.cbToken.isBlank() || s.rel.loading) return
        if (!force && s.rel.loadedFor == key) return
        editRelease { it.copy(loading = true, loadError = "") }
        viewModelScope.launch {
            Codeberg.releases(s.cbToken.trim(), f.owner, f.repo)
                .onSuccess { list ->
                    val l = list.firstOrNull { !it.draft }
                    editRelease {
                        it.copy(
                            loading = false,
                            loadedFor = key,
                            latestTag = l?.tag.orEmpty(),
                            latestAsset = l?.assetNames?.firstOrNull { n -> n.endsWith(".mpp", true) }
                                ?: l?.assetNames?.firstOrNull().orEmpty()
                        )
                    }
                }
                .onFailure { e ->
                    editRelease { it.copy(loading = false, loadedFor = key, loadError = e.message.orEmpty()) }
                }
        }
    }

    fun loadCommits() {
        val s = _state.value
        val f = Releaser.form(s)
        val r = s.rel
        val repoKey = "${f.owner}/${f.repo}"
        val key = "$repoKey@${f.branch}>${r.latestTag}"
        if (!f.remoteOk || s.cbToken.isBlank() || r.loadedFor != repoKey || r.commitsLoading || r.commitsFor == key) return
        editRelease { it.copy(commitsLoading = true) }
        viewModelScope.launch {
            val t = s.cbToken.trim()
            val stop = if (r.latestTag.isEmpty()) "" else Codeberg.tagCommit(t, f.owner, f.repo, r.latestTag).getOrNull().orEmpty()
            Codeberg.commits(t, f.owner, f.repo, f.branch, stop)
                .onSuccess { list ->
                    editRelease { it.copy(commitsLoading = false, commitsFor = key, commits = list) }
                }
                .onFailure { e ->
                    editRelease {
                        it.copy(commitsLoading = false, commitsFor = key, commits = emptyList(), loadError = e.message.orEmpty())
                    }
                }
        }
    }

    private var lastPlan: ReleasePlan? = null
    private var lastDownload: String = ""

    private fun readMpp(s: UiState): ByteArray? = runCatching {
        val ctx = getApplication<Application>()
        val bytes = if (s.rel.fileUri.isNotEmpty()) {
            ctx.contentResolver.openInputStream(Uri.parse(s.rel.fileUri))?.use { it.readBytes() }
        } else {
            File(s.lastMpp).takeIf { it.isFile }?.readBytes()
        }
        bytes?.takeIf { it.isNotEmpty() && it.size < 120_000_000 }
    }.getOrNull()

    fun publishRelease() {
        val s = _state.value
        val f = Releaser.form(s)
        if (s.rel.busy || s.busy) return
        if (!f.remoteOk) return editRelease { it.copy(error = "This folder is not linked to a Codeberg repository.") }
        if (s.cbToken.isBlank()) return editRelease { it.copy(error = "Connect Codeberg in Setup first.") }
        viewModelScope.launch {
            editRelease {
                it.copy(busy = true, step = "Reading file", error = "", doneUrl = "", doneMsg = "", bundleError = "")
            }
            val bytes = withContext(Dispatchers.IO) { readMpp(s) }
            if (bytes == null) {
                editRelease { it.copy(busy = false, error = "Cannot read the .mpp file. Build one or choose a file.") }
                return@launch
            }
            val plan = ReleasePlan(
                owner = f.owner, repo = f.repo, branch = f.branch, tag = f.tag, version = f.version,
                notes = f.notes, prerelease = s.rel.prerelease, assetName = f.assetName, bytes = bytes,
                updateBundle = s.rel.updateBundle, bundlePath = s.rel.bundlePath.trim().ifEmpty { "patches-bundle.json" }
            )
            Releaser.publish(s.cbToken.trim(), plan) { st -> editRelease { it.copy(step = st) } }
                .onSuccess { d ->
                    lastPlan = plan
                    lastDownload = d.downloadUrl
                    editRelease {
                        it.copy(
                            busy = false,
                            doneUrl = d.releaseUrl,
                            doneMsg = "Published ${plan.tag}",
                            bundleError = d.bundleError,
                            version = "", tag = "", assetName = "", notes = ""
                        )
                    }
                    loadReleases(force = true)
                    if (d.bundleUpdated) syncAfterRelease()
                }
                .onFailure { e -> editRelease { it.copy(busy = false, error = e.message.orEmpty()) } }
        }
    }

    fun retryBundle() {
        val s = _state.value
        val p = lastPlan ?: return
        if (s.rel.busy) return
        viewModelScope.launch {
            editRelease { it.copy(busy = true, step = "Updating ${p.bundlePath}", bundleError = "") }
            val err = Releaser.updateBundle(s.cbToken.trim(), p, lastDownload)
            editRelease { it.copy(busy = false, bundleError = err.orEmpty()) }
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
        val a = s.active ?: return fail(JobKind.BUILD, "Add a repository first.")
        if (s.gitRunning) return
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
            a.path, File(a.path).name, s.out.ifBlank { DEFAULT_OUT }, a.task.trim(),
            a.version.trim(), s.user.trim(), s.token.trim(), LOG_DIR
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
                val mpp = if (phase == Phase.SUCCESS && kind == JobKind.BUILD && result.isNotEmpty()) result else null
                if (mpp != null) prefs.lastMpp = mpp
                _state.update {
                    it.copy(
                        phase = phase, log = log, result = result, error = err, elapsed = elapsed,
                        lastMpp = mpp ?: it.lastMpp
                    )
                }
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

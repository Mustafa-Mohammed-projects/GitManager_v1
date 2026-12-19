package com.gitmanager.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.gitmanager.app.data.local.*
import com.gitmanager.app.data.remote.*
import com.gitmanager.app.data.repository.GitHubRepository
import com.gitmanager.app.domain.TestResult
import com.gitmanager.app.domain.UploadFile
import com.gitmanager.app.domain.UploadJob
import com.gitmanager.app.work.UploadWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject

// ============================================================ المصادقة
@HiltViewModel
class AuthViewModel @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val repo: GitHubRepository,
    private val store: TokenStore,
    private val drafts: DraftStore,
    private val jobs: UploadJobStore,
    private val settings: SettingsStore
) : BaseVm() {
    var token by mutableStateOf("")
    var result by mutableStateOf<TestResult?>(null)
        private set
    val accounts = store.accounts
    val active = store.active

    fun resetResult() { result = null; error = null }

    fun test() = launch {
        result = null
        result = repo.testToken(token)
    }

    fun save(onDone: () -> Unit) {
        val r = result ?: return
        store.add(Account(r.user.login, token.trim(), r.user.name, r.user.avatarUrl))
        token = ""
        result = null
        onDone()
    }

    fun switchTo(login: String) = store.setActive(login)
    fun remove(login: String) = store.remove(login)

    /** تسجيل خروج آمن: يمسح التوكنات، المسودات، مهام الرفع، الإعدادات والكاش. */
    fun logoutAll(onDone: () -> Unit) {
        store.clearAll()
        drafts.clear()
        jobs.clear()
        WorkManager.getInstance(ctx).cancelAllWork()
        ctx.cacheDir.deleteRecursively()
        viewModelScope.launch { settings.clear() }
        onDone()
    }
}

// ============================================================ المستودعات
@HiltViewModel
class ReposViewModel @Inject constructor(
    private val repo: GitHubRepository,
    private val store: TokenStore,
    private val settings: SettingsStore
) : BaseVm() {
    companion object { val FILTERS = listOf("الكل", "عامة", "خاصة", "مؤرشفة") }

    var repos by mutableStateOf<List<Repo>>(emptyList())
        private set
    var query by mutableStateOf("")
    var filter by mutableStateOf("الكل")
        private set
    val account get() = store.currentAccount

    init {
        viewModelScope.launch { settings.filter.collect { filter = it } }
        load()
    }

    fun load() = launch { repos = repo.repos() }

    fun changeFilter(v: String) {
        filter = v
        viewModelScope.launch { settings.setFilter(v) }
    }

    val filtered: List<Repo>
        get() = repos.filter { r ->
            (query.isBlank() || r.name.contains(query, true) || (r.description ?: "").contains(query, true)) &&
                when (filter) {
                    "عامة" -> !r.isPrivate && !r.archived
                    "خاصة" -> r.isPrivate
                    "مؤرشفة" -> r.archived
                    else -> true
                }
        }
}

@HiltViewModel
class CreateRepoViewModel @Inject constructor(private val repo: GitHubRepository) : BaseVm() {
    fun create(
        name: String, desc: String, priv: Boolean, readme: Boolean, gitignore: String?, license: String?,
        onDone: (Repo) -> Unit
    ) = act {
        val r = repo.createRepo(name.trim(), desc, priv, readme, gitignore, license)
        onDone(r)
    }
}

@HiltViewModel
class RepoViewModel @Inject constructor(h: SavedStateHandle, private val repo: GitHubRepository) : BaseVm() {
    val owner = h.get<String>("owner")!!
    val repoName = h.get<String>("repo")!!
    var info by mutableStateOf<Repo?>(null)
        private set
    var languages by mutableStateOf<Map<String, Long>>(emptyMap())
        private set
    var branches by mutableStateOf<List<Branch>>(emptyList())
        private set
    var branch by mutableStateOf("")

    init { refresh() }

    fun refresh() = launch {
        val r = repo.repo(owner, repoName)
        info = r
        if (branch.isEmpty()) branch = r.defaultBranch
        languages = runCatching { repo.languages(owner, repoName) }.getOrDefault(emptyMap())
        branches = runCatching { repo.branches(owner, repoName) }.getOrDefault(emptyList())
    }

    fun saveSettings(desc: String, priv: Boolean, archived: Boolean) = act {
        info = repo.updateRepo(owner, repoName, desc, priv, archived)
        toast = "تم حفظ الإعدادات"
    }

    fun delete(onDone: () -> Unit) = act {
        repo.deleteRepo(owner, repoName)
        onDone()
    }
}

// ============================================================ الملفات
@HiltViewModel
class FilesViewModel @Inject constructor(h: SavedStateHandle, private val repo: GitHubRepository) : BaseVm() {
    val owner = h.get<String>("owner")!!
    val repoName = h.get<String>("repo")!!
    var path by mutableStateOf("")
        private set
    var items by mutableStateOf<List<ContentItem>>(emptyList())
        private set
    val selected = mutableStateListOf<String>()
    private var branch = ""

    fun load(branch: String, newPath: String = path) {
        this.branch = branch
        launch {
            path = newPath
            selected.clear()
            items = repo.listDir(owner, repoName, newPath, branch)
        }
    }

    fun refresh() = load(branch, path)
    fun open(item: ContentItem) = load(branch, item.path)
    fun up() = load(branch, path.substringBeforeLast('/', ""))
    fun toggle(p: String) { if (p in selected) selected.remove(p) else selected.add(p) }
    fun clearSel() { selected.clear() }
    fun selectedItems(): List<ContentItem> = items.filter { it.path in selected }

    fun deleteSelected() = act {
        val sel = selectedItems()
        repo.deleteItems(owner, repoName, branch, sel, "Delete ${sel.size} item(s)")
        toast = "تم الحذف (commit واحد)"
        refresh()
    }

    fun moveSelected(newPath: String) = act {
        val first = selectedItems().first()
        repo.moveItem(owner, repoName, branch, first, newPath.trim('/'), "Move ${first.name}")
        toast = "تم النقل / إعادة التسمية"
        refresh()
    }

    fun newFolder(n: String) = act {
        val p = (if (path.isEmpty()) "" else "$path/") + n.trim('/') + "/.gitkeep"
        repo.saveText(owner, repoName, p, branch, "\n", null, "Create folder $n")
        toast = "تم إنشاء المجلد"
        refresh()
    }

    fun downloadSelected(tree: Uri) = act {
        val count = repo.downloadItems(owner, repoName, branch, path, selectedItems(), tree)
        toast = "تم تنزيل $count ملف"
        clearSel()
    }
}

// ============================================================ المحرر
data class ConflictInfo(val remote: String, val diff: List<Pair<Char, String>>?)

@HiltViewModel
class EditorViewModel @Inject constructor(
    h: SavedStateHandle,
    private val repo: GitHubRepository,
    private val drafts: DraftStore
) : BaseVm() {
    companion object { val IMAGE_EXT = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp") }

    val owner = h.get<String>("owner")!!
    val repoName = h.get<String>("repo")!!
    val path = h.get<String>("path") ?: ""
    val branch = h.get<String>("branch") ?: ""
    val isNew = h.get<Boolean>("new") ?: false
    val fileName: String get() = path.substringAfterLast('/')
    val ext: String get() = fileName.substringAfterLast('.', "")

    var text by mutableStateOf("")
    private var original by mutableStateOf("")
    private var sha: String? = null
    var binary by mutableStateOf(false)
        private set
    var image by mutableStateOf<ByteArray?>(null)
        private set
    var editing by mutableStateOf(false)
    var saving by mutableStateOf(false)
        private set
    var conflict by mutableStateOf<ConflictInfo?>(null)
    val dirty: Boolean get() = text != original
    private val draftKey get() = "$owner/$repoName/$branch/$path"

    init { load() }

    fun load() = launch {
        conflict = null
        editing = false
        binary = false
        image = null
        if (isNew) {
            original = ""
            text = drafts.get(draftKey) ?: ""
            editing = true
            return@launch
        }
        val meta = repo.fileMeta(owner, repoName, path, branch)
        sha = meta.sha
        if (meta.size > 2_000_000) { binary = true; return@launch }
        val bytes = repo.readBytes(owner, repoName, path, branch)
        if (ext.lowercase() in IMAGE_EXT) { image = bytes; binary = true; return@launch }
        if (bytes.take(8000).any { it.toInt() == 0 }) { binary = true; return@launch }
        original = String(bytes, Charsets.UTF_8)
        text = original
        drafts.get(draftKey)?.let { d ->
            if (d != original) {
                text = d
                editing = true
                toast = "تم استرجاع مسودة غير محفوظة"
            }
        }
    }

    fun autosave() { if (dirty) drafts.save(draftKey, text) }

    fun reloadFromServer() {
        drafts.remove(draftKey)
        load()
    }

    /** التعديل التزامني: SHA الحالي → تعديل → commit. عند 409 يُعرض diff ويُترك القرار للمستخدم. */
    fun save(message: String, force: Boolean = false) = act {
        saving = true
        try {
            val useSha = if (force) runCatching { repo.fileMeta(owner, repoName, path, branch).sha }.getOrNull() else sha
            sha = repo.saveText(owner, repoName, path, branch, text, useSha, message)
            original = text
            drafts.remove(draftKey)
            conflict = null
            toast = "تم الحفظ وعمل commit ✓"
        } catch (e: HttpException) {
            if (e.code() == 409 || e.code() == 422) {
                val remote = runCatching {
                    String(repo.readBytes(owner, repoName, path, branch), Charsets.UTF_8)
                }.getOrNull() ?: throw e
                conflict = ConflictInfo(remote, lineDiff(remote, text))
            } else throw e
        } finally {
            saving = false
        }
    }

    fun download(uri: Uri) = act {
        repo.downloadToUri(owner, repoName, path, branch, uri)
        toast = "تم التنزيل"
    }
}

// ============================================================ الرفع
@HiltViewModel
class UploadViewModel @Inject constructor(
    h: SavedStateHandle,
    @ApplicationContext private val ctx: Context,
    private val repo: GitHubRepository,
    private val jobs: UploadJobStore
) : BaseVm() {
    val owner = h.get<String>("owner")!!
    val repoName = h.get<String>("repo")!!
    var dir by mutableStateOf(h.get<String>("dir") ?: "")
    var branch by mutableStateOf(h.get<String>("branch") ?: "")
    var createNew by mutableStateOf(false)
    var newBranchName by mutableStateOf("")
    var message by mutableStateOf("")
    val files = mutableStateListOf<UploadFile>()
    var branches by mutableStateOf<List<String>>(emptyList())
        private set
    var workId by mutableStateOf<UUID?>(null)
        private set

    init {
        viewModelScope.launch {
            runCatching { repo.branches(owner, repoName) }.onSuccess { l -> branches = l.map { it.name } }
        }
    }

    fun addFiles(uris: List<Uri>) {
        for (u in uris) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            var n = "file"
            var s = -1L
            ctx.contentResolver.query(u, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0) n = c.getString(ni) ?: n
                    if (si >= 0 && !c.isNull(si)) s = c.getLong(si)
                }
            }
            if (files.none { it.repoPath == n }) files.add(UploadFile(u.toString(), n, n, s))
        }
    }

    private fun walk(doc: DocumentFile, prefix: String, out: MutableList<UploadFile>) {
        for (f in doc.listFiles()) {
            val n = f.name ?: continue
            if (f.isDirectory) walk(f, "$prefix$n/", out)
            else out += UploadFile(f.uri.toString(), "$prefix$n", n, f.length())
        }
    }

    fun addFolder(tree: Uri) {
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                val out = mutableListOf<UploadFile>()
                DocumentFile.fromTreeUri(ctx, tree)?.let { root -> walk(root, (root.name ?: "folder") + "/", out) }
                out
            }
            files.addAll(found.filter { f -> files.none { it.repoPath == f.repoPath } })
        }
    }

    fun start() {
        val base = dir.trim('/')
        val finalFiles = files.map { it.copy(repoPath = if (base.isEmpty()) it.repoPath else "$base/${it.repoPath}") }
        val target = if (createNew) newBranchName.trim() else branch
        val msg = message.ifBlank { if (files.size == 1) "Upload ${files[0].name}" else "Upload ${files.size} files" }
        val job = UploadJob(UUID.randomUUID().toString(), owner, repoName, target, if (createNew) branch else null, msg, finalFiles)
        jobs.save(job)
        val req = OneTimeWorkRequestBuilder<UploadWorker>()
            .setInputData(workDataOf(UploadWorker.KEY_JOB to job.id))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(ctx).enqueue(req)
        workId = req.id
    }

    fun workFlow(): Flow<WorkInfo?> =
        workId?.let { WorkManager.getInstance(ctx).getWorkInfoByIdFlow(it) } ?: flowOf(null)
}

// ============================================================ الفروع / السجل
@HiltViewModel
class BranchesViewModel @Inject constructor(h: SavedStateHandle, private val repo: GitHubRepository) : BaseVm() {
    val owner = h.get<String>("owner")!!
    val repoName = h.get<String>("repo")!!
    var items by mutableStateOf<List<Branch>>(emptyList())
        private set

    init { load() }

    fun load() = launch { items = repo.branches(owner, repoName) }

    fun create(name: String, from: String, onDone: () -> Unit) = act {
        repo.createBranch(owner, repoName, name.trim(), from)
        toast = "تم إنشاء الفرع"
        items = repo.branches(owner, repoName)
        onDone()
    }

    fun delete(name: String, onDone: () -> Unit) = act {
        repo.deleteBranch(owner, repoName, name)
        toast = "تم حذف الفرع"
        items = repo.branches(owner, repoName)
        onDone()
    }

    fun setDefault(name: String, onDone: () -> Unit) = act {
        repo.setDefaultBranch(owner, repoName, name)
        toast = "تم تغيير الفرع الافتراضي"
        onDone()
    }
}

@HiltViewModel
class CommitsViewModel @Inject constructor(h: SavedStateHandle, private val repo: GitHubRepository) : BaseVm() {
    val owner = h.get<String>("owner")!!
    val repoName = h.get<String>("repo")!!
    var items by mutableStateOf<List<CommitItem>>(emptyList())
        private set
    var more by mutableStateOf(false)
        private set
    private var page = 1
    private var br = ""
    private var pth = ""

    fun load(branch: String, path: String = "") {
        br = branch
        pth = path
        page = 1
        launch {
            val l = repo.commits(owner, repoName, br, pth, 1)
            items = l
            more = l.size >= 30
        }
    }

    fun loadMore() = act {
        page++
        val l = repo.commits(owner, repoName, br, pth, page)
        items = items + l
        more = l.size >= 30
    }
}

@HiltViewModel
class CommitViewModel @Inject constructor(h: SavedStateHandle, private val repo: GitHubRepository) : BaseVm() {
    private val owner = h.get<String>("owner")!!
    private val repoName = h.get<String>("repo")!!
    private val sha = h.get<String>("sha")!!
    var detail by mutableStateOf<CommitDetail?>(null)
        private set

    init { launch { detail = repo.commit(owner, repoName, sha) } }
}

@HiltViewModel
class CompareViewModel @Inject constructor(h: SavedStateHandle, private val repo: GitHubRepository) : BaseVm() {
    private val owner = h.get<String>("owner")!!
    private val repoName = h.get<String>("repo")!!
    val base = h.get<String>("base") ?: ""
    val head = h.get<String>("head") ?: ""
    var res by mutableStateOf<CompareResp?>(null)
        private set

    init { launch { res = repo.compare(owner, repoName, base, head) } }
}

// ============================================================ Pull Requests
@HiltViewModel
class PullsViewModel @Inject constructor(h: SavedStateHandle, private val repo: GitHubRepository) : BaseVm() {
    val owner = h.get<String>("owner")!!
    val repoName = h.get<String>("repo")!!
    var state by mutableStateOf("open")
        private set
    var items by mutableStateOf<List<Pull>>(emptyList())
        private set
    var branches by mutableStateOf<List<String>>(emptyList())
        private set

    init {
        load("open")
        viewModelScope.launch {
            runCatching { repo.branches(owner, repoName) }.onSuccess { l -> branches = l.map { it.name } }
        }
    }

    fun load(s: String = state) {
        state = s
        launch { items = repo.pulls(owner, repoName, s) }
    }

    fun create(title: String, body: String, head: String, base: String, onDone: (Int) -> Unit) = act {
        val p = repo.createPull(owner, repoName, title, body, head, base)
        toast = "تم إنشاء PR #${p.number}"
        items = repo.pulls(owner, repoName, state)
        onDone(p.number)
    }
}

@HiltViewModel
class PullViewModel @Inject constructor(h: SavedStateHandle, private val repo: GitHubRepository) : BaseVm() {
    val owner = h.get<String>("owner")!!
    val repoName = h.get<String>("repo")!!
    val number = h.get<Int>("number")!!
    var pull by mutableStateOf<Pull?>(null)
        private set
    var files by mutableStateOf<List<ChangedFile>>(emptyList())
        private set
    var comments by mutableStateOf<List<Comment>>(emptyList())
        private set
    var reviews by mutableStateOf<List<Review>>(emptyList())
        private set

    init { reload() }

    fun reload() = launch {
        pull = repo.pull(owner, repoName, number)
        files = repo.pullFiles(owner, repoName, number)
        comments = repo.comments(owner, repoName, number)
        reviews = repo.reviews(owner, repoName, number)
    }

    fun comment(text: String) = act {
        repo.addComment(owner, repoName, number, text)
        comments = repo.comments(owner, repoName, number)
    }

    fun review(event: String, body: String) = act {
        repo.createReview(owner, repoName, number, event, body)
        reviews = repo.reviews(owner, repoName, number)
        toast = "تم إرسال المراجعة"
    }

    fun setState(s: String) = act {
        pull = repo.updatePull(owner, repoName, number, jsonOf("state" to s))
        toast = if (s == "closed") "تم إغلاق الـ PR" else "تمت إعادة فتح الـ PR"
    }

    fun edit(title: String, body: String) = act {
        pull = repo.updatePull(owner, repoName, number, jsonOf("title" to title, "body" to body))
        toast = "تم التعديل"
    }

    fun merge(method: String) = act {
        val m = repo.mergePull(owner, repoName, number, method)
        toast = m.message ?: "تم الدمج"
        pull = repo.pull(owner, repoName, number)
    }
}

// ============================================================ Issues
@HiltViewModel
class IssuesViewModel @Inject constructor(h: SavedStateHandle, private val repo: GitHubRepository) : BaseVm() {
    val owner = h.get<String>("owner")!!
    val repoName = h.get<String>("repo")!!
    var state by mutableStateOf("open")
        private set
    var items by mutableStateOf<List<Issue>>(emptyList())
        private set
    var labels by mutableStateOf<List<Label>>(emptyList())
        private set

    init {
        load("open")
        viewModelScope.launch {
            runCatching { repo.labels(owner, repoName) }.onSuccess { labels = it }
        }
    }

    fun load(s: String = state) {
        state = s
        launch { items = repo.issues(owner, repoName, s) }
    }

    fun create(title: String, body: String, labels: List<String>, assignees: List<String>) = act {
        val i = repo.createIssue(owner, repoName, title, body, labels, assignees)
        toast = "تم إنشاء Issue #${i.number}"
        items = repo.issues(owner, repoName, state)
    }
}

@HiltViewModel
class IssueViewModel @Inject constructor(h: SavedStateHandle, private val repo: GitHubRepository) : BaseVm() {
    val owner = h.get<String>("owner")!!
    val repoName = h.get<String>("repo")!!
    val number = h.get<Int>("number")!!
    var issue by mutableStateOf<Issue?>(null)
        private set
    var comments by mutableStateOf<List<Comment>>(emptyList())
        private set
    var allLabels by mutableStateOf<List<Label>>(emptyList())
        private set

    init {
        launch {
            issue = repo.issue(owner, repoName, number)
            comments = repo.comments(owner, repoName, number)
            allLabels = runCatching { repo.labels(owner, repoName) }.getOrDefault(emptyList())
        }
    }

    fun comment(text: String) = act {
        repo.addComment(owner, repoName, number, text)
        comments = repo.comments(owner, repoName, number)
    }

    fun setState(s: String) = act {
        issue = repo.updateIssue(owner, repoName, number, jsonOf("state" to s))
        toast = if (s == "closed") "تم إغلاق الـ Issue" else "تمت إعادة فتح الـ Issue"
    }

    fun setLabels(l: List<String>) = act {
        issue = repo.updateIssue(owner, repoName, number, jsonOf("labels" to l))
    }

    fun setAssignees(a: List<String>) = act {
        issue = repo.updateIssue(owner, repoName, number, jsonOf("assignees" to a))
    }
}

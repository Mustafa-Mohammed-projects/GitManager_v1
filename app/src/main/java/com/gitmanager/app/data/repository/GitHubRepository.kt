package com.gitmanager.app.data.repository

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.documentfile.provider.DocumentFile
import com.gitmanager.app.data.remote.*
import com.gitmanager.app.domain.Change
import com.gitmanager.app.domain.TestResult
import com.google.gson.JsonArray
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import java.net.URLConnection
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GitHubRepository @Inject constructor(
    private val api: GitHubApi,
    @ApplicationContext private val ctx: Context
) {
    companion object {
        val REQUIRED_SCOPES = listOf("repo", "delete_repo", "workflow")
    }

    private fun enc(p: String) = p.split("/").joinToString("/") { Uri.encode(it) }

    // ================= المصادقة =================
    suspend fun testToken(token: String): TestResult {
        val resp = api.user("Bearer ${token.trim()}")
        if (!resp.isSuccessful) throw HttpException(resp)
        val header = resp.headers()["X-OAuth-Scopes"]
        val scopes = header?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
        val missing = if (scopes == null) emptyList() else REQUIRED_SCOPES.filter { it !in scopes }
        return TestResult(resp.body() ?: throw IOException("استجابة فارغة"), scopes, missing)
    }

    // ================= المستودعات =================
    suspend fun repos(): List<Repo> {
        val all = mutableListOf<Repo>()
        var page = 1
        while (page <= 10) {
            val batch = api.repos(page = page)
            all += batch
            if (batch.size < 100) break
            page++
        }
        return all
    }

    suspend fun repo(o: String, r: String) = api.repo(o, r)
    suspend fun languages(o: String, r: String) = api.languages(o, r)

    suspend fun createRepo(
        name: String, desc: String, priv: Boolean, readme: Boolean, gitignore: String?, license: String?
    ): Repo = api.createRepo(
        jsonOf(
            "name" to name,
            "description" to desc.ifBlank { null },
            "private" to priv,
            "auto_init" to (readme || gitignore != null || license != null),
            "gitignore_template" to gitignore,
            "license_template" to license
        )
    )

    suspend fun updateRepo(o: String, r: String, desc: String, priv: Boolean, archived: Boolean) =
        api.updateRepo(o, r, jsonOf("description" to desc, "private" to priv, "archived" to archived))

    suspend fun deleteRepo(o: String, r: String) = api.deleteRepo(o, r)

    // ================= الملفات =================
    suspend fun listDir(o: String, r: String, path: String, ref: String?): List<ContentItem> {
        val list = if (path.isEmpty()) api.root(o, r, ref) else api.dir(o, r, enc(path), ref)
        return list.sortedWith(compareBy({ it.type != "dir" }, { it.name.lowercase() }))
    }

    suspend fun fileMeta(o: String, r: String, path: String, ref: String?) = api.file(o, r, enc(path), ref)

    suspend fun readBytes(o: String, r: String, path: String, ref: String?): ByteArray =
        withContext(Dispatchers.IO) { api.raw(o, r, enc(path), ref).use { it.bytes() } }

    /** حفظ ملف نصي عبر Contents API (PUT) مع SHA. يعيد SHA الجديد. */
    suspend fun saveText(
        o: String, r: String, path: String, branch: String?, text: String, sha: String?, message: String
    ): String {
        val resp = api.putFile(
            o, r, enc(path),
            jsonOf(
                "message" to message,
                "content" to Base64.encodeToString(text.toByteArray(Charsets.UTF_8), Base64.NO_WRAP),
                "sha" to sha,
                "branch" to branch?.ifBlank { null }
            )
        )
        return resp.content?.sha ?: ""
    }

    suspend fun downloadToUri(o: String, r: String, path: String, ref: String?, out: Uri) =
        withContext(Dispatchers.IO) {
            api.raw(o, r, enc(path), ref).use { body ->
                val os = ctx.contentResolver.openOutputStream(out, "w") ?: throw IOException("تعذر الكتابة")
                os.use { body.byteStream().copyTo(it) }
            }
        }

    /** ينزّل العناصر (ملفات/مجلدات) إلى مجلد يختاره المستخدم مع الحفاظ على البنية. */
    suspend fun downloadItems(
        o: String, r: String, ref: String?, basePath: String, items: List<ContentItem>, tree: Uri
    ): Int {
        val root = DocumentFile.fromTreeUri(ctx, tree) ?: throw IOException("مجلد غير صالح")
        var count = 0
        for ((full, _) in expand(o, r, items)) {
            val parts = full.removePrefix(basePath).trimStart('/').split("/")
            var dir: DocumentFile = root
            for (p in parts.dropLast(1)) {
                dir = dir.findFile(p) ?: dir.createDirectory(p) ?: throw IOException("تعذر إنشاء المجلد $p")
            }
            val name = parts.last()
            val mime = URLConnection.guessContentTypeFromName(name) ?: "application/octet-stream"
            val target = dir.findFile(name)?.takeIf { it.isFile } ?: dir.createFile(mime, name)
                ?: throw IOException("تعذر إنشاء الملف $name")
            downloadToUri(o, r, full, ref, target.uri)
            count++
        }
        return count
    }

    /** يوسّع العناصر إلى قائمة (مسار كامل، blob sha) للملفات، ويفتح المجلدات بشكل متكرر. */
    suspend fun expand(o: String, r: String, items: List<ContentItem>): List<Pair<String, String>> =
        items.flatMap { item ->
            if (item.type == "dir") {
                api.tree(o, r, item.sha, 1).tree
                    .filter { it.type == "blob" }
                    .map { "${item.path}/${it.path}" to it.sha }
            } else listOf(item.path to item.sha)
        }

    // ================= Git Data API =================
    suspend fun ensureBranch(o: String, r: String, branch: String, createFrom: String?) {
        if (createFrom == null) return
        try {
            api.branchRef(o, r, enc(branch))
        } catch (e: HttpException) {
            if (e.code() == 404) createBranch(o, r, branch, createFrom) else throw e
        }
    }

    suspend fun fileSize(uri: Uri): Long =
        runCatching { ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } }.getOrNull() ?: -1L

    suspend fun uploadBlob(o: String, r: String, uri: Uri, onBytes: (Long) -> Unit): String =
        api.createBlob(o, r, Base64JsonBody(ctx, uri, fileSize(uri), onBytes)).sha

    /** commit واحد يضم كل التغييرات (إضافة/تعديل/حذف) على الفرع. */
    suspend fun commitChanges(o: String, r: String, branch: String, changes: List<Change>, message: String): String {
        if (changes.isEmpty()) throw IOException("لا توجد تغييرات")
        val ref = api.branchRef(o, r, enc(branch))
        val base = api.gitCommit(o, r, ref.obj.sha)
        val entries = JsonArray()
        for (c in changes) {
            entries.add(JsonObject().apply {
                addProperty("path", c.path)
                addProperty("mode", "100644")
                addProperty("type", "blob")
                if (c.sha == null) add("sha", JsonNull.INSTANCE) else addProperty("sha", c.sha)
            })
        }
        val tree = api.createTree(o, r, JsonObject().apply {
            addProperty("base_tree", base.tree.sha)
            add("tree", entries)
        })
        val commit = api.createGitCommit(
            o, r, jsonOf("message" to message, "tree" to tree.sha, "parents" to listOf(ref.obj.sha))
        )
        api.updateRef(o, r, enc(branch), jsonOf("sha" to commit.sha))
        return commit.sha
    }

    suspend fun deleteItems(o: String, r: String, branch: String, items: List<ContentItem>, message: String) {
        val files = expand(o, r, items)
        commitChanges(o, r, branch, files.map { Change(it.first, null) }, message)
    }

    /** إعادة تسمية/نقل ملف أو مجلد. */
    suspend fun moveItem(o: String, r: String, branch: String, item: ContentItem, newPath: String, message: String) {
        val files = expand(o, r, listOf(item))
        val changes = files.flatMap { (p, sha) ->
            listOf(Change(newPath + p.removePrefix(item.path), sha), Change(p, null))
        }
        commitChanges(o, r, branch, changes, message)
    }

    // ================= الفروع =================
    suspend fun branches(o: String, r: String) = api.branches(o, r)

    suspend fun createBranch(o: String, r: String, name: String, from: String) {
        val sha = api.branchRef(o, r, enc(from)).obj.sha
        api.createRef(o, r, jsonOf("ref" to "refs/heads/$name", "sha" to sha))
    }

    suspend fun deleteBranch(o: String, r: String, name: String) = api.deleteRef(o, r, enc(name))
    suspend fun setDefaultBranch(o: String, r: String, name: String) =
        api.updateRepo(o, r, jsonOf("default_branch" to name))

    suspend fun compare(o: String, r: String, base: String, head: String) =
        api.compare(o, r, "${enc(base)}...${enc(head)}")

    // ================= Commits =================
    suspend fun commits(o: String, r: String, branch: String?, path: String?, page: Int) =
        api.commits(o, r, branch?.ifBlank { null }, path?.ifBlank { null }, 30, page)

    suspend fun commit(o: String, r: String, sha: String) = api.commit(o, r, sha)

    // ================= Pull Requests =================
    suspend fun pulls(o: String, r: String, state: String) = api.pulls(o, r, state)
    suspend fun pull(o: String, r: String, n: Int) = api.pull(o, r, n)
    suspend fun createPull(o: String, r: String, title: String, body: String, head: String, base: String) =
        api.createPull(o, r, jsonOf("title" to title, "body" to body, "head" to head, "base" to base))
    suspend fun updatePull(o: String, r: String, n: Int, body: JsonObject) = api.updatePull(o, r, n, body)
    suspend fun mergePull(o: String, r: String, n: Int, method: String) =
        api.mergePull(o, r, n, jsonOf("merge_method" to method))
    suspend fun pullFiles(o: String, r: String, n: Int) = api.pullFiles(o, r, n)
    suspend fun reviews(o: String, r: String, n: Int) = api.reviews(o, r, n)
    suspend fun createReview(o: String, r: String, n: Int, event: String, body: String) =
        api.createReview(o, r, n, jsonOf("event" to event, "body" to body.ifBlank { null }))

    // ================= Issues =================
    suspend fun issues(o: String, r: String, state: String) =
        api.issues(o, r, state).filter { it.pullRequest == null }
    suspend fun issue(o: String, r: String, n: Int) = api.issue(o, r, n)
    suspend fun createIssue(o: String, r: String, title: String, body: String, labels: List<String>, assignees: List<String>) =
        api.createIssue(
            o, r,
            jsonOf(
                "title" to title, "body" to body.ifBlank { null },
                "labels" to labels.ifEmpty { null }, "assignees" to assignees.ifEmpty { null }
            )
        )
    suspend fun updateIssue(o: String, r: String, n: Int, body: JsonObject) = api.updateIssue(o, r, n, body)
    suspend fun comments(o: String, r: String, n: Int) = api.comments(o, r, n)
    suspend fun addComment(o: String, r: String, n: Int, text: String) =
        api.addComment(o, r, n, jsonOf("body" to text))
    suspend fun labels(o: String, r: String) = api.labels(o, r)
}

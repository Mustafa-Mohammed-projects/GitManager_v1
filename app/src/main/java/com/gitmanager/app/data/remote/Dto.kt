package com.gitmanager.app.data.remote

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName

/** يبني JSON للطلبات؛ القيم null تُتجاهل. */
fun jsonOf(vararg p: Pair<String, Any?>): JsonObject = JsonObject().apply {
    for ((k, v) in p) when (v) {
        null -> {}
        is String -> addProperty(k, v)
        is Boolean -> addProperty(k, v)
        is Number -> addProperty(k, v)
        is JsonElement -> add(k, v)
        is Collection<*> -> add(k, JsonArray().also { a -> v.forEach { x -> a.add(x.toString()) } })
        else -> addProperty(k, v.toString())
    }
}

data class User(
    val login: String = "",
    val name: String? = null,
    @SerializedName("avatar_url") val avatarUrl: String? = null
)

data class Owner(
    val login: String = "",
    @SerializedName("avatar_url") val avatarUrl: String? = null
)

data class Permissions(val admin: Boolean = false, val push: Boolean = false, val pull: Boolean = true)

data class Repo(
    val id: Long = 0,
    val name: String = "",
    @SerializedName("full_name") val fullName: String = "",
    val description: String? = null,
    @SerializedName("private") val isPrivate: Boolean = false,
    val owner: Owner = Owner(),
    @SerializedName("default_branch") val defaultBranch: String = "main",
    @SerializedName("stargazers_count") val stars: Int = 0,
    @SerializedName("forks_count") val forks: Int = 0,
    @SerializedName("open_issues_count") val openIssues: Int = 0,
    val language: String? = null,
    val archived: Boolean = false,
    @SerializedName("updated_at") val updatedAt: String? = null,
    val permissions: Permissions? = null
)

data class ContentItem(
    val name: String = "",
    val path: String = "",
    val sha: String = "",
    val size: Long = 0,
    val type: String = "file"
)

data class PutFileResp(val content: ContentItem? = null)

data class BranchCommit(val sha: String = "")
data class Branch(
    val name: String = "",
    val commit: BranchCommit = BranchCommit(),
    @SerializedName("protected") val isProtected: Boolean = false
)

data class GitAuthor(val name: String? = null, val date: String? = null)
data class CommitInfo(val message: String = "", val author: GitAuthor? = null)
data class CommitItem(val sha: String = "", val commit: CommitInfo = CommitInfo(), val author: Owner? = null)

data class ChangedFile(
    val filename: String = "",
    val status: String = "",
    val additions: Int = 0,
    val deletions: Int = 0,
    val patch: String? = null
)

data class CommitDetail(
    val sha: String = "",
    val commit: CommitInfo = CommitInfo(),
    val files: List<ChangedFile> = emptyList()
)

data class CompareResp(
    val status: String = "",
    @SerializedName("ahead_by") val aheadBy: Int = 0,
    @SerializedName("behind_by") val behindBy: Int = 0,
    @SerializedName("total_commits") val total: Int = 0,
    val commits: List<CommitItem> = emptyList(),
    val files: List<ChangedFile> = emptyList()
)

data class GitRef(val ref: String = "", val sha: String = "")

data class Pull(
    val number: Int = 0,
    val title: String = "",
    val body: String? = null,
    val state: String = "open",
    val draft: Boolean = false,
    val merged: Boolean = false,
    @SerializedName("merged_at") val mergedAt: String? = null,
    val user: Owner = Owner(),
    val head: GitRef = GitRef(),
    val base: GitRef = GitRef(),
    @SerializedName("created_at") val createdAt: String? = null
) {
    val isMerged get() = merged || mergedAt != null
}

data class Review(val id: Long = 0, val user: Owner = Owner(), val state: String = "", val body: String? = null)
data class Comment(
    val id: Long = 0,
    val user: Owner = Owner(),
    val body: String = "",
    @SerializedName("created_at") val createdAt: String? = null
)
data class Label(val name: String = "", val color: String = "888888")
data class Issue(
    val number: Int = 0,
    val title: String = "",
    val body: String? = null,
    val state: String = "open",
    val user: Owner = Owner(),
    val labels: List<Label> = emptyList(),
    val assignees: List<Owner> = emptyList(),
    val comments: Int = 0,
    @SerializedName("pull_request") val pullRequest: Any? = null
)
data class MergeResp(val merged: Boolean = false, val message: String? = null)

data class GitObj(val sha: String = "")
data class RefResp(val ref: String = "", @SerializedName("object") val obj: GitObj = GitObj())
data class ShaResp(val sha: String = "")
data class GitCommitResp(val sha: String = "", val tree: ShaResp = ShaResp())
data class TreeEntry(val path: String = "", val type: String = "", val sha: String = "")
data class TreeResp(val sha: String = "", val tree: List<TreeEntry> = emptyList(), val truncated: Boolean = false)

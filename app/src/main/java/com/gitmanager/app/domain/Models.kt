package com.gitmanager.app.domain

import com.gitmanager.app.data.remote.User

data class TestResult(val user: User, val scopes: List<String>?, val missing: List<String>)

/** تغيير في شجرة git: sha == null يعني حذف المسار. */
data class Change(val path: String, val sha: String?)

data class UploadFile(val uri: String, val repoPath: String, val name: String, val size: Long)

data class UploadJob(
    val id: String,
    val owner: String,
    val repo: String,
    val branch: String,
    val createFrom: String?,
    val message: String,
    val files: List<UploadFile>
)

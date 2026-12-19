package com.gitmanager.app.data.remote

import com.google.gson.JsonObject
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*

interface GitHubApi {
    // ---------- المستخدم ----------
    @GET("user")
    suspend fun user(@Header("Authorization") auth: String): Response<User>

    // ---------- المستودعات ----------
    @GET("user/repos")
    suspend fun repos(
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1,
        @Query("sort") sort: String = "updated"
    ): List<Repo>

    @POST("user/repos")
    suspend fun createRepo(@Body body: JsonObject): Repo

    @GET("repos/{owner}/{repo}")
    suspend fun repo(@Path("owner") o: String, @Path("repo") r: String): Repo

    @PATCH("repos/{owner}/{repo}")
    suspend fun updateRepo(@Path("owner") o: String, @Path("repo") r: String, @Body body: JsonObject): Repo

    @DELETE("repos/{owner}/{repo}")
    suspend fun deleteRepo(@Path("owner") o: String, @Path("repo") r: String)

    @GET("repos/{owner}/{repo}/languages")
    suspend fun languages(@Path("owner") o: String, @Path("repo") r: String): Map<String, Long>

    // ---------- الملفات (Contents API) ----------
    @GET("repos/{owner}/{repo}/contents")
    suspend fun root(@Path("owner") o: String, @Path("repo") r: String, @Query("ref") ref: String?): List<ContentItem>

    @GET("repos/{owner}/{repo}/contents/{path}")
    suspend fun dir(
        @Path("owner") o: String, @Path("repo") r: String,
        @Path("path", encoded = true) path: String, @Query("ref") ref: String?
    ): List<ContentItem>

    @GET("repos/{owner}/{repo}/contents/{path}")
    suspend fun file(
        @Path("owner") o: String, @Path("repo") r: String,
        @Path("path", encoded = true) path: String, @Query("ref") ref: String?
    ): ContentItem

    @Streaming
    @Headers("Accept: application/vnd.github.raw+json")
    @GET("repos/{owner}/{repo}/contents/{path}")
    suspend fun raw(
        @Path("owner") o: String, @Path("repo") r: String,
        @Path("path", encoded = true) path: String, @Query("ref") ref: String?
    ): ResponseBody

    @PUT("repos/{owner}/{repo}/contents/{path}")
    suspend fun putFile(
        @Path("owner") o: String, @Path("repo") r: String,
        @Path("path", encoded = true) path: String, @Body body: JsonObject
    ): PutFileResp

    // ---------- Git Data API ----------
    @GET("repos/{owner}/{repo}/git/ref/heads/{branch}")
    suspend fun branchRef(
        @Path("owner") o: String, @Path("repo") r: String,
        @Path("branch", encoded = true) branch: String
    ): RefResp

    @POST("repos/{owner}/{repo}/git/refs")
    suspend fun createRef(@Path("owner") o: String, @Path("repo") r: String, @Body body: JsonObject): RefResp

    @PATCH("repos/{owner}/{repo}/git/refs/heads/{branch}")
    suspend fun updateRef(
        @Path("owner") o: String, @Path("repo") r: String,
        @Path("branch", encoded = true) branch: String, @Body body: JsonObject
    ): RefResp

    @DELETE("repos/{owner}/{repo}/git/refs/heads/{branch}")
    suspend fun deleteRef(
        @Path("owner") o: String, @Path("repo") r: String,
        @Path("branch", encoded = true) branch: String
    )

    @POST("repos/{owner}/{repo}/git/blobs")
    suspend fun createBlob(@Path("owner") o: String, @Path("repo") r: String, @Body body: RequestBody): ShaResp

    @GET("repos/{owner}/{repo}/git/commits/{sha}")
    suspend fun gitCommit(@Path("owner") o: String, @Path("repo") r: String, @Path("sha") sha: String): GitCommitResp

    @GET("repos/{owner}/{repo}/git/trees/{sha}")
    suspend fun tree(
        @Path("owner") o: String, @Path("repo") r: String,
        @Path("sha") sha: String, @Query("recursive") recursive: Int?
    ): TreeResp

    @POST("repos/{owner}/{repo}/git/trees")
    suspend fun createTree(@Path("owner") o: String, @Path("repo") r: String, @Body body: JsonObject): ShaResp

    @POST("repos/{owner}/{repo}/git/commits")
    suspend fun createGitCommit(@Path("owner") o: String, @Path("repo") r: String, @Body body: JsonObject): ShaResp

    // ---------- الفروع والـ commits ----------
    @GET("repos/{owner}/{repo}/branches")
    suspend fun branches(
        @Path("owner") o: String, @Path("repo") r: String,
        @Query("per_page") perPage: Int = 100
    ): List<Branch>

    @GET("repos/{owner}/{repo}/compare/{basehead}")
    suspend fun compare(
        @Path("owner") o: String, @Path("repo") r: String,
        @Path("basehead", encoded = true) basehead: String
    ): CompareResp

    @GET("repos/{owner}/{repo}/commits")
    suspend fun commits(
        @Path("owner") o: String, @Path("repo") r: String,
        @Query("sha") sha: String?, @Query("path") path: String?,
        @Query("per_page") perPage: Int = 30, @Query("page") page: Int = 1
    ): List<CommitItem>

    @GET("repos/{owner}/{repo}/commits/{sha}")
    suspend fun commit(@Path("owner") o: String, @Path("repo") r: String, @Path("sha") sha: String): CommitDetail

    // ---------- Pull Requests ----------
    @GET("repos/{owner}/{repo}/pulls")
    suspend fun pulls(
        @Path("owner") o: String, @Path("repo") r: String,
        @Query("state") state: String, @Query("per_page") perPage: Int = 50
    ): List<Pull>

    @POST("repos/{owner}/{repo}/pulls")
    suspend fun createPull(@Path("owner") o: String, @Path("repo") r: String, @Body body: JsonObject): Pull

    @GET("repos/{owner}/{repo}/pulls/{number}")
    suspend fun pull(@Path("owner") o: String, @Path("repo") r: String, @Path("number") n: Int): Pull

    @PATCH("repos/{owner}/{repo}/pulls/{number}")
    suspend fun updatePull(
        @Path("owner") o: String, @Path("repo") r: String,
        @Path("number") n: Int, @Body body: JsonObject
    ): Pull

    @PUT("repos/{owner}/{repo}/pulls/{number}/merge")
    suspend fun mergePull(
        @Path("owner") o: String, @Path("repo") r: String,
        @Path("number") n: Int, @Body body: JsonObject
    ): MergeResp

    @GET("repos/{owner}/{repo}/pulls/{number}/files")
    suspend fun pullFiles(
        @Path("owner") o: String, @Path("repo") r: String,
        @Path("number") n: Int, @Query("per_page") perPage: Int = 100
    ): List<ChangedFile>

    @GET("repos/{owner}/{repo}/pulls/{number}/reviews")
    suspend fun reviews(@Path("owner") o: String, @Path("repo") r: String, @Path("number") n: Int): List<Review>

    @POST("repos/{owner}/{repo}/pulls/{number}/reviews")
    suspend fun createReview(
        @Path("owner") o: String, @Path("repo") r: String,
        @Path("number") n: Int, @Body body: JsonObject
    ): Review

    // ---------- Issues ----------
    @GET("repos/{owner}/{repo}/issues")
    suspend fun issues(
        @Path("owner") o: String, @Path("repo") r: String,
        @Query("state") state: String, @Query("per_page") perPage: Int = 100
    ): List<Issue>

    @POST("repos/{owner}/{repo}/issues")
    suspend fun createIssue(@Path("owner") o: String, @Path("repo") r: String, @Body body: JsonObject): Issue

    @GET("repos/{owner}/{repo}/issues/{number}")
    suspend fun issue(@Path("owner") o: String, @Path("repo") r: String, @Path("number") n: Int): Issue

    @PATCH("repos/{owner}/{repo}/issues/{number}")
    suspend fun updateIssue(
        @Path("owner") o: String, @Path("repo") r: String,
        @Path("number") n: Int, @Body body: JsonObject
    ): Issue

    @GET("repos/{owner}/{repo}/issues/{number}/comments")
    suspend fun comments(
        @Path("owner") o: String, @Path("repo") r: String,
        @Path("number") n: Int, @Query("per_page") perPage: Int = 100
    ): List<Comment>

    @POST("repos/{owner}/{repo}/issues/{number}/comments")
    suspend fun addComment(
        @Path("owner") o: String, @Path("repo") r: String,
        @Path("number") n: Int, @Body body: JsonObject
    ): Comment

    @GET("repos/{owner}/{repo}/labels")
    suspend fun labels(
        @Path("owner") o: String, @Path("repo") r: String,
        @Query("per_page") perPage: Int = 100
    ): List<Label>
}

package com.gitmanager.app.data.remote

import com.gitmanager.app.data.local.TokenStore
import okhttp3.Interceptor
import okhttp3.Response

class AuthInterceptor(private val store: TokenStore) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        val b = req.newBuilder()
        if (req.header("Authorization") == null) {
            store.currentToken?.let { b.header("Authorization", "Bearer $it") }
        }
        if (req.header("Accept") == null) b.header("Accept", "application/vnd.github+json")
        b.header("X-GitHub-Api-Version", "2022-11-28")
        return chain.proceed(b.build())
    }
}

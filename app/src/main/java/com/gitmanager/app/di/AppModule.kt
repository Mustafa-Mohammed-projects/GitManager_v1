package com.gitmanager.app.di

import com.gitmanager.app.data.local.TokenStore
import com.gitmanager.app.data.remote.AuthInterceptor
import com.gitmanager.app.data.remote.GitHubApi
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun gson(): Gson = GsonBuilder().serializeNulls().create()

    @Provides @Singleton
    fun okHttp(store: TokenStore): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(AuthInterceptor(store))
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(600, TimeUnit.SECONDS)
        .build()

    @Provides @Singleton
    fun retrofit(client: OkHttpClient, gson: Gson): Retrofit = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(client)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()

    @Provides @Singleton
    fun api(r: Retrofit): GitHubApi = r.create(GitHubApi::class.java)
}

package com.gitmanager.app.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.gson.Gson
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class Account(
    val login: String,
    val token: String,
    val name: String? = null,
    val avatarUrl: String? = null
)

/** تخزين آمن للتوكنات (EncryptedSharedPreferences + MasterKey) ويدعم حسابات متعددة. */
@Singleton
class TokenStore @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val gson: Gson
) {
    private companion object {
        const val FILE = "secure_accounts"
        const val ACCOUNTS = "accounts"
        const val ACTIVE = "active"
    }

    private val prefs: SharedPreferences = try {
        create()
    } catch (e: Exception) {
        ctx.deleteSharedPreferences(FILE)
        create()
    }

    private fun create(): SharedPreferences {
        val key = MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        return EncryptedSharedPreferences.create(
            ctx, FILE, key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private fun read(): List<Account> =
        prefs.getString(ACCOUNTS, null)?.let {
            runCatching { gson.fromJson(it, Array<Account>::class.java).toList() }.getOrNull()
        } ?: emptyList()

    private val _accounts = MutableStateFlow(read())
    val accounts: StateFlow<List<Account>> = _accounts.asStateFlow()

    private val _active = MutableStateFlow(prefs.getString(ACTIVE, null))
    val active: StateFlow<String?> = _active.asStateFlow()

    val currentAccount: Account?
        get() = _accounts.value.firstOrNull { it.login == _active.value } ?: _accounts.value.firstOrNull()

    val currentToken: String? get() = currentAccount?.token

    private fun persist() {
        prefs.edit()
            .putString(ACCOUNTS, gson.toJson(_accounts.value))
            .putString(ACTIVE, _active.value)
            .apply()
    }

    @Synchronized
    fun add(a: Account) {
        _accounts.value = _accounts.value.filter { it.login != a.login } + a
        _active.value = a.login
        persist()
    }

    @Synchronized
    fun setActive(login: String) {
        _active.value = login
        persist()
    }

    @Synchronized
    fun remove(login: String) {
        _accounts.value = _accounts.value.filter { it.login != login }
        if (_active.value == login) _active.value = _accounts.value.firstOrNull()?.login
        persist()
    }

    @Synchronized
    fun clearAll() {
        prefs.edit().clear().apply()
        _accounts.value = emptyList()
        _active.value = null
    }
}

package com.gitmanager.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitmanager.app.domain.toAppMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

abstract class BaseVm : ViewModel() {
    /** تحميل المحتوى الرئيسي للشاشة (يظهر الخطأ داخل الشاشة). */
    var loading by mutableStateOf(false)
        protected set
    var error by mutableStateOf<String?>(null)
        protected set
    /** عملية مستخدم (يظهر الخطأ كرسالة Snackbar). */
    var busy by mutableStateOf(false)
        protected set
    var toast by mutableStateOf<String?>(null)

    protected fun launch(block: suspend () -> Unit) {
        viewModelScope.launch {
            loading = true
            error = null
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.toAppMessage()
            } finally {
                loading = false
            }
        }
    }

    protected fun act(block: suspend () -> Unit) {
        viewModelScope.launch {
            busy = true
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast = e.toAppMessage()
            } finally {
                busy = false
            }
        }
    }
}

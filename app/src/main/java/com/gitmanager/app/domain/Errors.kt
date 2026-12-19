package com.gitmanager.app.domain

import com.google.gson.JsonParser
import retrofit2.HttpException
import java.io.IOException

fun Throwable.toAppMessage(): String = when (this) {
    is HttpException -> {
        val body = runCatching { response()?.errorBody()?.string() }.getOrNull()
        val api = runCatching { JsonParser.parseString(body).asJsonObject.get("message")?.asString }.getOrNull()
        when (code()) {
            401 -> "التوكن غير صالح أو منتهي - أعد إنشاءه"
            403 -> {
                val h = response()?.headers()
                if (h?.get("X-RateLimit-Remaining") == "0") "تم تجاوز حد الطلبات، حاول لاحقاً"
                else {
                    val sc = h?.get("X-Accepted-OAuth-Scopes")?.takeIf { it.isNotBlank() }
                    "التوكن لا يملك الصلاحية المطلوبة: ${sc ?: "غير محدد"}" + (api?.let { "\n($it)" } ?: "")
                }
            }
            404 -> "غير موجود، أو لا تملك صلاحية الوصول إليه"
            409 -> "تعارض (409): تغيّر المحتوى على الخادم" + (api?.let { "\n($it)" } ?: "")
            422 -> "بيانات غير صالحة" + (api?.let { ": $it" } ?: "")
            else -> "خطأ من GitHub (${code()})" + (api?.let { ": $it" } ?: "")
        }
    }
    is IOException -> "تعذر الاتصال بالشبكة، تحقق من الإنترنت"
    else -> message ?: "حدث خطأ غير متوقع"
}

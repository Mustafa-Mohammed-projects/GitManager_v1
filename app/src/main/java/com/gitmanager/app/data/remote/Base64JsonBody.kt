package com.gitmanager.app.data.remote

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Base64OutputStream
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.IOException

/**
 * جسم طلب يبثّ الملف (ثنائياً كان أو نصياً) كـ Base64 داخل JSON دون تحميله كله في الذاكرة.
 * يُستخدم لإنشاء blob عبر Git Data API (حتى 100MB).
 */
class Base64JsonBody(
    private val ctx: Context,
    private val uri: Uri,
    private val size: Long,
    private val onBytes: (Long) -> Unit
) : RequestBody() {

    private val prefix = "{\"encoding\":\"base64\",\"content\":\""
    private val suffix = "\"}"

    override fun contentType() = "application/json".toMediaType()

    override fun contentLength(): Long =
        if (size >= 0) prefix.length + ((size + 2) / 3) * 4 + suffix.length else -1L

    override fun writeTo(sink: BufferedSink) {
        sink.writeUtf8(prefix)
        val out = Base64OutputStream(sink.outputStream(), Base64.NO_WRAP or Base64.NO_CLOSE)
        val input = ctx.contentResolver.openInputStream(uri) ?: throw IOException("تعذر فتح الملف")
        input.use { ins ->
            val buf = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                total += n
                onBytes(total)
            }
        }
        out.close()
        sink.writeUtf8(suffix)
    }
}

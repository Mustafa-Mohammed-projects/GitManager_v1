package com.gitmanager.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitmanager.app.data.remote.ChangedFile

private val Green = Color(0xFF22863A)
private val Red = Color(0xFFD73A49)

/** عرض patch بألوان الإضافة/الحذف. */
@Composable
fun PatchView(patch: String?) {
    if (patch == null) {
        Text("(ملف ثنائي أو كبير جداً لعرض الفروقات)", Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxWidth()) {
            patch.lines().take(800).forEach { l ->
                val bg = when {
                    l.startsWith("+") -> Green.copy(alpha = 0.18f)
                    l.startsWith("-") -> Red.copy(alpha = 0.18f)
                    l.startsWith("@@") -> Color(0xFF0366D6).copy(alpha = 0.15f)
                    else -> Color.Transparent
                }
                Text(l, Modifier.fillMaxWidth().background(bg).padding(horizontal = 6.dp), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            }
        }
    }
}

fun LazyListScope.fileDiffs(files: List<ChangedFile>) {
    items(files) { f ->
        var open by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(f.filename, Modifier.weight(1f), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                Text("+${f.additions}", color = Green)
                Spacer(Modifier.width(6.dp))
                Text("-${f.deletions}", color = Red)
            }
            if (open) PatchView(f.patch)
            HorizontalDivider()
        }
    }
}

/** فرق بسيط بين نصّين على مستوى الأسطر (LCS). a = الخادم، b = نسختك. */
fun lineDiff(a: String, b: String): List<Pair<Char, String>>? {
    val x = a.lines()
    val y = b.lines()
    if (x.size > 1500 || y.size > 1500) return null
    val dp = Array(x.size + 1) { IntArray(y.size + 1) }
    for (i in x.size - 1 downTo 0) for (j in y.size - 1 downTo 0) {
        dp[i][j] = if (x[i] == y[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
    }
    val out = mutableListOf<Pair<Char, String>>()
    var i = 0
    var j = 0
    while (i < x.size && j < y.size) {
        when {
            x[i] == y[j] -> { out += ' ' to x[i]; i++; j++ }
            dp[i + 1][j] >= dp[i][j + 1] -> { out += '-' to x[i]; i++ }
            else -> { out += '+' to y[j]; j++ }
        }
    }
    while (i < x.size) { out += '-' to x[i]; i++ }
    while (j < y.size) { out += '+' to y[j]; j++ }
    return out
}

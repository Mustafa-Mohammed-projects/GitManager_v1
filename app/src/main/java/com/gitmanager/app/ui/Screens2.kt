@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.gitmanager.app.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.work.WorkInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf

// ============================================================ تبويب الملفات
@Composable
fun FilesTab(
    nav: NavHostController, owner: String, repo: String, branch: String, canWrite: Boolean,
    vm: FilesViewModel = hiltViewModel()
) {
    var dlg by remember { mutableStateOf("") }   // newfile | newfolder | delete | move
    var menu by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    ToastEffect(vm, snack)
    LaunchedEffect(branch) { if (branch.isNotEmpty()) vm.load(branch, "") }
    val pickTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.downloadSelected(uri)
    }
    fun join(name: String) = (if (vm.path.isEmpty()) "" else vm.path + "/") + name.trim('/')
    fun editor(path: String, new: Boolean) =
        nav.navigate("editor/$owner/$repo?path=${enc(path)}&branch=${enc(branch)}&new=$new")

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (vm.selected.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ vm.clearSel() }) { Icon(Icons.Default.Close, "إلغاء التحديد") }
                    Text("${vm.selected.size} محدد", Modifier.weight(1f))
                    IconButton({ pickTree.launch(null) }) { Icon(Icons.Default.Download, "تنزيل") }
                    if (canWrite) {
                        if (vm.selected.size == 1) IconButton({ dlg = "move" }) { Icon(Icons.Default.Edit, "إعادة تسمية / نقل") }
                        IconButton({ dlg = "delete" }) { Icon(Icons.Default.Delete, "حذف") }
                    }
                }
                HorizontalDivider()
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (vm.path.isNotEmpty()) IconButton({ vm.up() }) { Icon(Icons.Default.ArrowUpward, "للأعلى") }
                    Text("/" + vm.path, Modifier.weight(1f).padding(8.dp), maxLines = 1, fontFamily = FontFamily.Monospace)
                    IconButton({ vm.refresh() }) { Icon(Icons.Default.Refresh, "تحديث") }
                }
            }
            when {
                vm.loading && vm.items.isEmpty() -> Loading()
                vm.error != null -> ErrorBox(vm.error!!) { vm.refresh() }
                vm.items.isEmpty() -> Hint("المجلد فارغ")
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(vm.items, key = { it.path }) { item ->
                        val sel = item.path in vm.selected
                        ListItem(
                            headlineContent = { Text(item.name) },
                            supportingContent = { if (item.type != "dir") Text(fmtSize(item.size)) },
                            leadingContent = { Icon(if (item.type == "dir") Icons.Default.Folder else Icons.Default.Description, null) },
                            trailingContent = { if (sel) Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary) },
                            colors = ListItemDefaults.colors(
                                containerColor = if (sel) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier.combinedClickable(
                                onClick = {
                                    when {
                                        vm.selected.isNotEmpty() -> vm.toggle(item.path)
                                        item.type == "dir" -> vm.open(item)
                                        else -> editor(item.path, false)
                                    }
                                },
                                onLongClick = { vm.toggle(item.path) }
                            )
                        )
                    }
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
        if (canWrite) {
            Box(Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                FloatingActionButton({ menu = true }) { Icon(Icons.Default.Add, "إضافة") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("رفع ملفات / مجلد") }, leadingIcon = { Icon(Icons.Default.Upload, null) },
                        onClick = { menu = false; nav.navigate("upload/$owner/$repo?dir=${enc(vm.path)}&branch=${enc(branch)}") }
                    )
                    DropdownMenuItem(
                        text = { Text("ملف جديد") }, leadingIcon = { Icon(Icons.Default.NoteAdd, null) },
                        onClick = { menu = false; dlg = "newfile" }
                    )
                    DropdownMenuItem(
                        text = { Text("مجلد جديد") }, leadingIcon = { Icon(Icons.Default.CreateNewFolder, null) },
                        onClick = { menu = false; dlg = "newfolder" }
                    )
                }
            }
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
    }

    when (dlg) {
        "newfile" -> InputDialog("ملف جديد", "اسم الملف (مثال: src/Main.kt)", onConfirm = { dlg = ""; editor(join(it), true) }, onDismiss = { dlg = "" })
        "newfolder" -> InputDialog("مجلد جديد", "اسم المجلد", onConfirm = { dlg = ""; vm.newFolder(it) }, onDismiss = { dlg = "" })
        "move" -> InputDialog(
            "إعادة تسمية / نقل", "المسار الجديد الكامل",
            initial = vm.selected.firstOrNull() ?: "",
            onConfirm = { dlg = ""; vm.moveSelected(it) }, onDismiss = { dlg = "" }
        )
        "delete" -> ConfirmDialog(
            "حذف العناصر", "سيتم حذف ${vm.selected.size} عنصر (المجلدات بكل محتوياتها) في commit واحد.", "حذف",
            onConfirm = { dlg = ""; vm.deleteSelected() }, onDismiss = { dlg = "" }
        )
    }
}

// ============================================================ المحرر / العارض
@Composable
fun EditorScreen(nav: NavHostController, vm: EditorViewModel = hiltViewModel()) {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val snack = remember { SnackbarHostState() }
    ToastEffect(vm, snack)
    var showSave by remember { mutableStateOf(false) }
    var showDiscard by remember { mutableStateOf(false) }
    var tfv by remember { mutableStateOf(TextFieldValue(vm.text)) }
    LaunchedEffect(vm.text) { if (tfv.text != vm.text) tfv = TextFieldValue(vm.text) }
    LaunchedEffect(vm.text) {
        if (vm.dirty) { delay(1500); vm.autosave() }   // حفظ تلقائي للمسودة محلياً
    }
    BackHandler(enabled = vm.dirty) { showDiscard = true }
    val saveAs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) vm.download(uri)
    }

    fun insert(s: String, back: Int = 0) {
        val sel = tfv.selection
        val newText = tfv.text.replaceRange(sel.min, sel.max, s)
        tfv = TextFieldValue(newText, TextRange(sel.min + s.length - back))
        vm.text = newText
    }

    val vt = remember(vm.ext, dark) {
        object : VisualTransformation {
            override fun filter(text: AnnotatedString) =
                TransformedText(Highlighter.highlight(text.text, vm.ext, dark), OffsetMapping.Identity)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vm.fileName + if (vm.dirty) " •" else "", maxLines = 1) },
                navigationIcon = { IconButton({ if (vm.dirty) showDiscard = true else nav.popBackStack() }) { Icon(Icons.Default.Close, "إغلاق") } },
                actions = {
                    if (!vm.isNew) {
                        IconButton({ nav.navigate("history/${vm.owner}/${vm.repoName}?path=${enc(vm.path)}&branch=${enc(vm.branch)}") }) {
                            Icon(Icons.Default.History, "السجل")
                        }
                        IconButton({ saveAs.launch(vm.fileName) }) { Icon(Icons.Default.Download, "تنزيل") }
                    }
                    if (!vm.binary) {
                        IconButton({ vm.editing = !vm.editing }) { Icon(if (vm.editing) Icons.Default.Visibility else Icons.Default.Edit, "تحرير") }
                        IconButton({ showSave = true }, enabled = vm.dirty && !vm.saving) { Icon(Icons.Default.Save, "حفظ") }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            if (vm.editing && !vm.binary) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(onClick = { insert("    ") }, label = { Text("Tab") })
                    AssistChip(onClick = { insert("{}", 1) }, label = { Text("{ }") })
                    AssistChip(onClick = { insert("()", 1) }, label = { Text("( )") })
                    AssistChip(onClick = { insert("[]", 1) }, label = { Text("[ ]") })
                    AssistChip(onClick = { insert(";") }, label = { Text(";") })
                    AssistChip(onClick = { insert("\"\"", 1) }, label = { Text("\" \"") })
                    AssistChip(onClick = { insert("=") }, label = { Text("=") })
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                vm.loading -> Loading()
                vm.error != null -> ErrorBox(vm.error!!) { vm.load() }
                vm.binary -> Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val bmp = vm.image?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                    if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth())
                    else Text("ملف ثنائي أو كبير جداً للعرض/التحرير. يمكنك تنزيله من الأعلى.")
                }
                else -> CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp)) {
                        BasicTextField(
                            value = tfv,
                            onValueChange = { tfv = it; vm.text = it.text },
                            readOnly = !vm.editing,
                            visualTransformation = vt,
                            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 400.dp)
                        )
                    }
                }
            }
        }
    }

    if (showSave) InputDialog(
        "رسالة الـ commit", "Commit message",
        initial = (if (vm.isNew) "Create " else "Update ") + vm.fileName,
        confirm = "حفظ", onConfirm = { showSave = false; vm.save(it) }, onDismiss = { showSave = false }
    )
    if (showDiscard) ConfirmDialog(
        "تعديلات غير محفوظة", "المسودة محفوظة محلياً، لكن لم يتم عمل commit. هل تريد الخروج؟", "خروج",
        onConfirm = { showDiscard = false; nav.popBackStack() }, onDismiss = { showDiscard = false }
    )
    vm.conflict?.let { c ->
        AlertDialog(
            onDismissRequest = { vm.conflict = null },
            title = { Text("تعارض (409)") },
            text = {
                Column {
                    Text("تغيّر الملف على GitHub منذ فتحته. الفروقات (− نسخة الخادم / + نسختك):")
                    Spacer(Modifier.height(8.dp))
                    val d = c.diff
                    if (d == null) Text("الملف كبير لعرض الفروقات.")
                    else LazyColumn(Modifier.heightIn(max = 280.dp)) {
                        items(d.filter { it.first != ' ' }) { (k, line) ->
                            Text(
                                "$k $line", fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                                color = if (k == '+') MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton({ vm.save("Update ${vm.fileName}", force = true) }) { Text("استبدال بالقوة") } },
            dismissButton = {
                Row {
                    TextButton({ vm.reloadFromServer() }) { Text("إعادة التحميل") }
                    TextButton({ vm.conflict = null }) { Text("إلغاء") }
                }
            }
        )
    }
}

// ============================================================ رفع الملفات
@Composable
fun UploadScreen(nav: NavHostController, vm: UploadViewModel = hiltViewModel()) {
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.addFiles(it) }
    val pickDir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { if (it != null) vm.addFolder(it) }
    val info by remember(vm.workId) { vm.workFlow() }.collectAsState(initial = null)
    val running = vm.workId != null
    Scaffold(topBar = { TopAppBar(title = { Text("رفع إلى ${vm.repoName}") }, navigationIcon = { BackBtn(nav) }) }) { pad ->
        LazyColumn(Modifier.padding(pad).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                OutlinedTextField(vm.dir, { vm.dir = it }, label = { Text("المسار داخل المستودع (فارغ = الجذر)") }, singleLine = true, enabled = !running, modifier = Modifier.fillMaxWidth())
            }
            item {
                Dropdown(if (vm.createNew) "إنشاء الفرع الجديد من" else "الفرع الهدف", vm.branch, vm.branches.ifEmpty { listOf(vm.branch) }, { vm.branch = it })
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(vm.createNew, { vm.createNew = it }, enabled = !running)
                    Text("إنشاء فرع جديد عند الرفع")
                }
                if (vm.createNew) OutlinedTextField(vm.newBranchName, { vm.newBranchName = it }, label = { Text("اسم الفرع الجديد") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            item {
                OutlinedTextField(vm.message, { vm.message = it }, label = { Text("رسالة الـ commit (افتراضي: Upload …)") }, enabled = !running, modifier = Modifier.fillMaxWidth())
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ pickFiles.launch(arrayOf("*/*")) }, enabled = !running) { Icon(Icons.Default.NoteAdd, null); Spacer(Modifier.width(6.dp)); Text("ملفات") }
                    OutlinedButton({ pickDir.launch(null) }, enabled = !running) { Icon(Icons.Default.Folder, null); Spacer(Modifier.width(6.dp)); Text("مجلد كامل") }
                }
            }
            if (vm.files.isNotEmpty()) item { Text("الملفات المختارة (${vm.files.size})", fontWeight = FontWeight.Bold) }
            items(vm.files, key = { it.uri }) { f ->
                ListItem(
                    headlineContent = { Text(f.repoPath, maxLines = 1) },
                    supportingContent = { Text(if (f.size >= 0) fmtSize(f.size) else "") },
                    leadingContent = { Icon(Icons.Default.Description, null) },
                    trailingContent = { if (!running) IconButton({ vm.files.remove(f) }) { Icon(Icons.Default.Close, "إزالة") } }
                )
            }
            item {
                Button(
                    onClick = { vm.start() },
                    enabled = vm.files.isNotEmpty() && !running && (!vm.createNew || vm.newBranchName.isNotBlank()),
                    modifier = Modifier.fillMaxWidth()
                ) { Icon(Icons.Default.Upload, null); Spacer(Modifier.width(8.dp)); Text("ابدأ الرفع (في الخلفية)") }
            }
            item {
                info?.let { w ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            when (w.state) {
                                WorkInfo.State.SUCCEEDED -> Text("✓ تم الرفع بنجاح (commit واحد)", color = MaterialTheme.colorScheme.primary)
                                WorkInfo.State.FAILED -> Text("✗ فشل الرفع: " + (w.outputData.getString("error") ?: ""), color = MaterialTheme.colorScheme.error)
                                WorkInfo.State.ENQUEUED -> Text("بانتظار الشبكة / إعادة المحاولة تلقائياً…")
                                else -> {
                                    val done = w.progress.getInt("done", 0)
                                    val total = w.progress.getInt("total", vm.files.size)
                                    val pct = w.progress.getInt("pct", 0)
                                    Text("(${done + 1}/$total) ${w.progress.getString("file") ?: ""}")
                                    LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth())
                                    Text("$pct%")
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

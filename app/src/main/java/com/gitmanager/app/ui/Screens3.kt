@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitmanager.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.gitmanager.app.data.remote.Comment

private val STATE_LABELS = listOf("open" to "مفتوح", "closed" to "مغلق", "all" to "الكل")

// ============================================================ الفروع
@Composable
fun BranchesTab(nav: NavHostController, repoVm: RepoViewModel, canWrite: Boolean, vm: BranchesViewModel = hiltViewModel()) {
    var create by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    val snack = remember { SnackbarHostState() }
    ToastEffect(vm, snack)
    val default = repoVm.info?.defaultBranch ?: ""
    Box(Modifier.fillMaxSize()) {
        when {
            vm.loading && vm.items.isEmpty() -> Loading()
            vm.error != null -> ErrorBox(vm.error!!) { vm.load() }
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(vm.items, key = { it.name }) { b ->
                    var menu by remember { mutableStateOf(false) }
                    ListItem(
                        headlineContent = { Text(b.name) },
                        supportingContent = { Text(b.commit.sha.take(7), fontFamily = FontFamily.Monospace) },
                        leadingContent = { Icon(Icons.Default.AccountTree, null) },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (b.name == default) AssistChip(onClick = {}, label = { Text("افتراضي") })
                                Box {
                                    IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "خيارات") }
                                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                        if (b.name != default) DropdownMenuItem(text = { Text("مقارنة مع $default") }, onClick = {
                                            menu = false
                                            nav.navigate("compare/${vm.owner}/${vm.repoName}?base=${enc(default)}&head=${enc(b.name)}")
                                        })
                                        if (canWrite && b.name != default) {
                                            DropdownMenuItem(text = { Text("تعيين كافتراضي") }, onClick = {
                                                menu = false
                                                vm.setDefault(b.name) { repoVm.refresh() }
                                            })
                                            DropdownMenuItem(text = { Text("حذف الفرع") }, onClick = { menu = false; confirmDelete = b.name })
                                        }
                                    }
                                }
                            }
                        },
                        modifier = Modifier.clickable { repoVm.branch = b.name }
                    )
                    HorizontalDivider()
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
        if (canWrite) FloatingActionButton({ create = true }, Modifier.align(Alignment.BottomEnd).padding(16.dp)) { Icon(Icons.Default.Add, "فرع جديد") }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
    }
    if (create) {
        var name by remember { mutableStateOf("") }
        var from by remember { mutableStateOf(repoVm.branch.ifEmpty { default }) }
        AlertDialog(
            onDismissRequest = { create = false },
            title = { Text("فرع جديد") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("اسم الفرع") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Dropdown("من الفرع", from, vm.items.map { it.name }, { from = it })
                }
            },
            confirmButton = {
                TextButton({ create = false; vm.create(name, from) { repoVm.refresh() } }, enabled = name.isNotBlank()) { Text("إنشاء") }
            },
            dismissButton = { TextButton({ create = false }) { Text("إلغاء") } }
        )
    }
    confirmDelete?.let { n ->
        ConfirmDialog("حذف الفرع", "حذف الفرع «$n» نهائياً؟", "حذف",
            onConfirm = { confirmDelete = null; vm.delete(n) { repoVm.refresh() } }, onDismiss = { confirmDelete = null })
    }
}

// ============================================================ Commits
@Composable
fun CommitsList(nav: NavHostController, owner: String, repo: String, branch: String, path: String, vm: CommitsViewModel = hiltViewModel()) {
    LaunchedEffect(branch, path) { if (branch.isNotEmpty()) vm.load(branch, path) }
    when {
        vm.loading && vm.items.isEmpty() -> Loading()
        vm.error != null -> ErrorBox(vm.error!!) { vm.load(branch, path) }
        vm.items.isEmpty() -> Hint("لا توجد commits")
        else -> LazyColumn(Modifier.fillMaxSize()) {
            items(vm.items, key = { it.sha }) { c ->
                ListItem(
                    headlineContent = { Text(c.commit.message.lineSequence().first(), maxLines = 2) },
                    supportingContent = { Text("${c.commit.author?.name ?: c.author?.login ?: ""} • ${c.commit.author?.date.day()} • ${c.sha.take(7)}") },
                    modifier = Modifier.clickable { nav.navigate("commit/$owner/$repo/${c.sha}") }
                )
                HorizontalDivider()
            }
            if (vm.more) item { TextButton({ vm.loadMore() }, Modifier.fillMaxWidth()) { Text("تحميل المزيد") } }
        }
    }
}

@Composable
fun HistoryScreen(nav: NavHostController, owner: String, repo: String, branch: String, path: String) {
    Scaffold(topBar = { TopAppBar(title = { Text("سجل: ${path.ifEmpty { repo }}", maxLines = 1) }, navigationIcon = { BackBtn(nav) }) }) { pad ->
        Box(Modifier.padding(pad)) { CommitsList(nav, owner, repo, branch, path) }
    }
}

@Composable
fun CommitScreen(nav: NavHostController, vm: CommitViewModel = hiltViewModel()) {
    Scaffold(topBar = { TopAppBar(title = { Text("Commit") }, navigationIcon = { BackBtn(nav) }) }) { pad ->
        val d = vm.detail
        when {
            d == null && vm.loading -> Loading()
            d == null -> ErrorBox(vm.error ?: "تعذر التحميل")
            else -> LazyColumn(Modifier.padding(pad).padding(horizontal = 12.dp)) {
                item {
                    Text(d.commit.message, Modifier.padding(vertical = 8.dp), fontWeight = FontWeight.Bold)
                    Text("${d.commit.author?.name ?: ""} • ${d.commit.author?.date.day()} • ${d.sha.take(7)}")
                    Spacer(Modifier.height(8.dp))
                    Text("${d.files.size} ملف متغير", style = MaterialTheme.typography.labelLarge)
                    HorizontalDivider()
                }
                fileDiffs(d.files)
            }
        }
    }
}

@Composable
fun CompareScreen(nav: NavHostController, vm: CompareViewModel = hiltViewModel()) {
    Scaffold(topBar = { TopAppBar(title = { Text("${vm.base} ← ${vm.head}", maxLines = 1) }, navigationIcon = { BackBtn(nav) }) }) { pad ->
        val r = vm.res
        when {
            r == null && vm.loading -> Loading()
            r == null -> ErrorBox(vm.error ?: "تعذر التحميل")
            else -> LazyColumn(Modifier.padding(pad).padding(horizontal = 12.dp)) {
                item {
                    Text("متقدم بـ ${r.aheadBy} commit • متأخر بـ ${r.behindBy} • الحالة: ${r.status}", Modifier.padding(vertical = 8.dp), fontWeight = FontWeight.Bold)
                    Text("الـ commits الفارقة (${r.commits.size})", style = MaterialTheme.typography.titleSmall)
                }
                items(r.commits) { c ->
                    Text("• ${c.sha.take(7)}  ${c.commit.message.lineSequence().first()}", Modifier.padding(vertical = 2.dp), fontSize = 13.sp)
                }
                item { Spacer(Modifier.height(8.dp)); Text("الملفات (${r.files.size})", style = MaterialTheme.typography.titleSmall); HorizontalDivider() }
                fileDiffs(r.files)
            }
        }
    }
}

// ============================================================ Pull Requests
@Composable
private fun StateChips(state: String, onSelect: (String) -> Unit) {
    Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        STATE_LABELS.forEach { (k, v) -> FilterChip(selected = state == k, onClick = { onSelect(k) }, label = { Text(v) }) }
    }
}

@Composable
fun PullsTab(nav: NavHostController, owner: String, repo: String, canWrite: Boolean, vm: PullsViewModel = hiltViewModel()) {
    var create by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    ToastEffect(vm, snack)
    Box(Modifier.fillMaxSize()) {
        Column {
            StateChips(vm.state) { vm.load(it) }
            when {
                vm.loading && vm.items.isEmpty() -> Loading()
                vm.error != null -> ErrorBox(vm.error!!) { vm.load() }
                vm.items.isEmpty() -> Hint("لا توجد Pull Requests")
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(vm.items, key = { it.number }) { p ->
                        val st = if (p.isMerged) "مدموج" else if (p.state == "open") "مفتوح" else "مغلق"
                        ListItem(
                            headlineContent = { Text("#${p.number} ${p.title}", maxLines = 2) },
                            supportingContent = { Text("$st • ${p.head.ref} → ${p.base.ref} • ${p.user.login}") },
                            modifier = Modifier.clickable { nav.navigate("pull/$owner/$repo/${p.number}") }
                        )
                        HorizontalDivider()
                    }
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
        if (canWrite) FloatingActionButton({ create = true }, Modifier.align(Alignment.BottomEnd).padding(16.dp)) { Icon(Icons.Default.Add, "PR جديد") }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
    }
    if (create) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var head by remember { mutableStateOf(vm.branches.getOrNull(1) ?: vm.branches.firstOrNull() ?: "") }
        var base by remember { mutableStateOf(vm.branches.firstOrNull() ?: "") }
        AlertDialog(
            onDismissRequest = { create = false },
            title = { Text("Pull Request جديد") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("العنوان") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(body, { body = it }, label = { Text("الوصف") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                    Dropdown("من الفرع (head)", head, vm.branches, { head = it })
                    Dropdown("إلى الفرع (base)", base, vm.branches, { base = it })
                }
            },
            confirmButton = {
                TextButton({
                    create = false
                    vm.create(title, body, head, base) { n -> nav.navigate("pull/$owner/$repo/$n") }
                }, enabled = title.isNotBlank() && head.isNotBlank() && base.isNotBlank() && head != base) { Text("إنشاء") }
            },
            dismissButton = { TextButton({ create = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun CommentItem(c: Comment) {
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.padding(10.dp)) {
            Text("${c.user.login} • ${c.createdAt.day()}", style = MaterialTheme.typography.labelMedium)
            Text(c.body)
        }
    }
}

@Composable
fun PullScreen(nav: NavHostController, vm: PullViewModel = hiltViewModel()) {
    val snack = remember { SnackbarHostState() }
    ToastEffect(vm, snack)
    var edit by remember { mutableStateOf(false) }
    var comment by remember { mutableStateOf("") }
    var reviewBody by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("merge") }
    var confirmMerge by remember { mutableStateOf(false) }
    Scaffold(
        topBar = { TopAppBar(title = { Text("PR #${vm.number}") }, navigationIcon = { BackBtn(nav) }) },
        snackbarHost = { SnackbarHost(snack) }
    ) { pad ->
        val p = vm.pull
        when {
            p == null && vm.loading -> Loading()
            p == null -> ErrorBox(vm.error ?: "تعذر التحميل") { vm.reload() }
            else -> LazyColumn(Modifier.padding(pad).padding(horizontal = 12.dp)) {
                item {
                    if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(p.title, style = MaterialTheme.typography.titleLarge)
                    val st = if (p.isMerged) "مدموج" else if (p.state == "open") "مفتوح" else "مغلق"
                    Text("$st • ${p.head.ref} → ${p.base.ref} • ${p.user.login}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!p.body.isNullOrBlank()) Text(p.body, Modifier.padding(vertical = 8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ edit = true }) { Text("تعديل الوصف") }
                        if (!p.isMerged) {
                            if (p.state == "open") OutlinedButton({ vm.setState("closed") }) { Text("إغلاق") }
                            else OutlinedButton({ vm.setState("open") }) { Text("إعادة فتح") }
                        }
                    }
                    if (!p.isMerged && p.state == "open") {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Dropdown("طريقة الدمج", method, listOf("merge", "squash", "rebase"), { method = it }, Modifier.weight(1f))
                            Button({ confirmMerge = true }) { Text("دمج") }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("مراجعة", fontWeight = FontWeight.Bold)
                        OutlinedTextField(reviewBody, { reviewBody = it }, label = { Text("تعليق المراجعة") }, modifier = Modifier.fillMaxWidth())
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button({ vm.review("APPROVE", reviewBody); reviewBody = "" }) { Text("Approve") }
                            OutlinedButton({ vm.review("REQUEST_CHANGES", reviewBody); reviewBody = "" }, enabled = reviewBody.isNotBlank()) { Text("طلب تعديلات") }
                            OutlinedButton({ vm.review("COMMENT", reviewBody); reviewBody = "" }, enabled = reviewBody.isNotBlank()) { Text("تعليق") }
                        }
                    }
                    if (vm.reviews.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("المراجعات", fontWeight = FontWeight.Bold)
                        vm.reviews.forEach { r -> Text("• ${r.user.login}: ${r.state}${if (!r.body.isNullOrBlank()) " — ${r.body}" else ""}") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("التعليقات (${vm.comments.size})", fontWeight = FontWeight.Bold)
                }
                items(vm.comments, key = { it.id }) { CommentItem(it) }
                item {
                    OutlinedTextField(comment, { comment = it }, label = { Text("أضف تعليقاً") }, modifier = Modifier.fillMaxWidth())
                    Button({ vm.comment(comment); comment = "" }, enabled = comment.isNotBlank()) { Text("إرسال") }
                    Spacer(Modifier.height(12.dp))
                    Text("الملفات المتغيرة (${vm.files.size})", fontWeight = FontWeight.Bold)
                    HorizontalDivider()
                }
                fileDiffs(vm.files)
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
        if (edit) vm.pull?.let { p ->
            var t by remember { mutableStateOf(p.title) }
            var b by remember { mutableStateOf(p.body ?: "") }
            AlertDialog(
                onDismissRequest = { edit = false },
                title = { Text("تعديل الـ PR") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(t, { t = it }, label = { Text("العنوان") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(b, { b = it }, label = { Text("الوصف") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                    }
                },
                confirmButton = { TextButton({ edit = false; vm.edit(t, b) }, enabled = t.isNotBlank()) { Text("حفظ") } },
                dismissButton = { TextButton({ edit = false }) { Text("إلغاء") } }
            )
        }
        if (confirmMerge) ConfirmDialog("دمج الـ PR", "الدمج بطريقة «$method». متابعة؟", "دمج",
            onConfirm = { confirmMerge = false; vm.merge(method) }, onDismiss = { confirmMerge = false })
    }
}

// ============================================================ Issues
@Composable
fun IssuesTab(nav: NavHostController, owner: String, repo: String, canWrite: Boolean, vm: IssuesViewModel = hiltViewModel()) {
    var create by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    ToastEffect(vm, snack)
    Box(Modifier.fillMaxSize()) {
        Column {
            StateChips(vm.state) { vm.load(it) }
            when {
                vm.loading && vm.items.isEmpty() -> Loading()
                vm.error != null -> ErrorBox(vm.error!!) { vm.load() }
                vm.items.isEmpty() -> Hint("لا توجد Issues")
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(vm.items, key = { it.number }) { i ->
                        ListItem(
                            headlineContent = { Text("#${i.number} ${i.title}", maxLines = 2) },
                            supportingContent = {
                                Text((if (i.state == "open") "مفتوح" else "مغلق") + " • ${i.user.login} • ${i.comments} تعليق" +
                                    (if (i.labels.isNotEmpty()) " • " + i.labels.joinToString("، ") { it.name } else ""))
                            },
                            modifier = Modifier.clickable { nav.navigate("issue/$owner/$repo/${i.number}") }
                        )
                        HorizontalDivider()
                    }
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
        if (canWrite) FloatingActionButton({ create = true }, Modifier.align(Alignment.BottomEnd).padding(16.dp)) { Icon(Icons.Default.Add, "Issue جديد") }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
    }
    if (create) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var assignees by remember { mutableStateOf("") }
        val chosen = remember { mutableStateListOf<String>() }
        AlertDialog(
            onDismissRequest = { create = false },
            title = { Text("Issue جديد") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("العنوان") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(body, { body = it }, label = { Text("الوصف") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                    if (vm.labels.isNotEmpty()) {
                        Text("Labels")
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            vm.labels.forEach { l ->
                                FilterChip(selected = l.name in chosen, onClick = { if (l.name in chosen) chosen.remove(l.name) else chosen.add(l.name) }, label = { Text(l.name) })
                            }
                        }
                    }
                    OutlinedTextField(assignees, { assignees = it }, label = { Text("Assignees (مفصولة بفاصلة)") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton({
                    create = false
                    vm.create(title, body, chosen.toList(), assignees.split(",").map { it.trim() }.filter { it.isNotEmpty() })
                }, enabled = title.isNotBlank()) { Text("إنشاء") }
            },
            dismissButton = { TextButton({ create = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
fun IssueScreen(nav: NavHostController, vm: IssueViewModel = hiltViewModel()) {
    val snack = remember { SnackbarHostState() }
    ToastEffect(vm, snack)
    var comment by remember { mutableStateOf("") }
    var editLabels by remember { mutableStateOf(false) }
    var editAssignees by remember { mutableStateOf(false) }
    Scaffold(
        topBar = { TopAppBar(title = { Text("Issue #${vm.number}") }, navigationIcon = { BackBtn(nav) }) },
        snackbarHost = { SnackbarHost(snack) }
    ) { pad ->
        val i = vm.issue
        when {
            i == null && vm.loading -> Loading()
            i == null -> ErrorBox(vm.error ?: "تعذر التحميل")
            else -> LazyColumn(Modifier.padding(pad).padding(horizontal = 12.dp)) {
                item {
                    if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(i.title, style = MaterialTheme.typography.titleLarge)
                    Text((if (i.state == "open") "مفتوح" else "مغلق") + " • ${i.user.login}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!i.body.isNullOrBlank()) Text(i.body, Modifier.padding(vertical = 8.dp))
                    Text("Labels: " + (i.labels.joinToString("، ") { it.name }.ifEmpty { "—" }))
                    Text("Assignees: " + (i.assignees.joinToString("، ") { it.login }.ifEmpty { "—" }))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ editLabels = true }) { Text("Labels") }
                        OutlinedButton({ editAssignees = true }) { Text("Assignees") }
                        if (i.state == "open") Button({ vm.setState("closed") }) { Text("إغلاق") }
                        else OutlinedButton({ vm.setState("open") }) { Text("إعادة فتح") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("التعليقات (${vm.comments.size})", fontWeight = FontWeight.Bold)
                }
                items(vm.comments, key = { it.id }) { CommentItem(it) }
                item {
                    OutlinedTextField(comment, { comment = it }, label = { Text("أضف تعليقاً") }, modifier = Modifier.fillMaxWidth())
                    Button({ vm.comment(comment); comment = "" }, enabled = comment.isNotBlank()) { Text("إرسال") }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
        if (editLabels) {
            val chosen = remember { mutableStateListOf<String>().apply { addAll(vm.issue?.labels?.map { it.name } ?: emptyList()) } }
            AlertDialog(
                onDismissRequest = { editLabels = false },
                title = { Text("Labels") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        if (vm.allLabels.isEmpty()) Text("لا توجد Labels في هذا المستودع")
                        vm.allLabels.forEach { l ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(l.name in chosen, { if (it) chosen.add(l.name) else chosen.remove(l.name) })
                                Text(l.name)
                            }
                        }
                    }
                },
                confirmButton = { TextButton({ editLabels = false; vm.setLabels(chosen.toList()) }) { Text("حفظ") } },
                dismissButton = { TextButton({ editLabels = false }) { Text("إلغاء") } }
            )
        }
        if (editAssignees) InputDialog(
            "Assignees", "أسماء المستخدمين مفصولة بفاصلة",
            initial = vm.issue?.assignees?.joinToString(", ") { it.login } ?: "", multiline = true,
            onConfirm = { s -> editAssignees = false; vm.setAssignees(s.split(",").map { it.trim() }.filter { it.isNotEmpty() }) },
            onDismiss = { editAssignees = false }
        )
    }
}
